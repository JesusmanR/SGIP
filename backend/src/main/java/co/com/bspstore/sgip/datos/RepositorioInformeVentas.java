package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
import co.com.bspstore.sgip.api.dto.InformeVentas.Totales;
import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.function.Consumer;

/**
 * Las lecturas de las ventas netas (RF-59): los totales, una página de la tabla y el recorrido completo con
 * cursor para el Excel.
 *
 * ## Dos agregados unidos
 *
 * Las ventas se suman por {@code ventas.fecha} (sus líneas, {@code venta_items}) y las devoluciones por
 * {@code devoluciones.creado_en} (sus líneas, {@code devolucion_items}), las dos como el intervalo
 * semiabierto {@code [inicio, fin)} del período. Se unen con {@code UNION ALL}, cada rama con sus columnas y
 * ceros en las que no le tocan, y un agrupamiento externo suma por producto o por vendedor.
 *
 * <b>No se filtra por {@code ventas.estado}</b>: una venta devuelta por completo queda {@code ANULADA}, pero
 * su venta y su devolución siguen en el kárdex y las dos cuentan, y el neto cuadra con la plata. Una venta
 * contra entrega por cobrar también cuenta: ya salió del inventario.
 *
 * El vendedor de una venta es {@code ventas.usuario_id}; el de una devolución, el de la venta original (no
 * quien la registró), de modo que el neto de cada vendedor es lo suyo.
 *
 * Todo va con los impuestos incluidos: vendido = subtotal − descuentos + IVA + impuesto al consumo; neto =
 * vendido − devoluciones, que puede ser negativo. La rama de ventas separa el impuesto de cada línea por su
 * {@code clase_impuesto}: {@code iva} suma las líneas de IVA e {@code inc} las de INC (la cabecera guarda las dos
 * juntas en {@code ventas.iva}, por eso no se lee de ahí). Las devoluciones se guardan con su impuesto y
 * redondeadas a pesos, así que no se separarían exactas: restan su valor completo.
 *
 * Toda sentencia filtra {@code empresa_id} en cada tabla que toca, también dentro de cada rama de la unión y
 * en los cruces (RN-16): los consecutivos y los números de línea se repiten entre empresas.
 */
@Repository
public class RepositorioInformeVentas {

    /** Los totales y cuántas filas tiene la tabla completa. */
    public record Resumen(Totales totales, long filas) {
    }

    /**
     * La rama de las ventas y la de las devoluciones, con las mismas ocho columnas: {@code id} (producto o
     * vendedor), unidades vendidas y devueltas, subtotal, descuentos, IVA, INC y devoluciones. {@code %1$s} y
     * {@code %2$s} son el id de cada rama (un fragmento fijo según la agrupación, nunca texto recibido).
     */
    private static final String RAMAS = """
            SELECT %1$s AS id, i.cantidad AS vendidas, 0 AS devueltas, i.subtotal AS subtotal,
                   i.descuento AS descuentos,
                   CASE WHEN i.clase_impuesto = 'INC' THEN 0 ELSE i.valor_iva END AS iva,
                   CASE WHEN i.clase_impuesto = 'INC' THEN i.valor_iva ELSE 0 END AS inc, 0 AS devoluciones
              FROM venta_items i
              JOIN ventas v ON v.empresa_id = i.empresa_id AND v.venta_id = i.venta_id
             WHERE i.empresa_id = :empresa AND v.empresa_id = :empresa
               AND v.fecha >= :inicio AND v.fecha < :fin
            UNION ALL
            SELECT %2$s AS id, 0, di.cantidad, 0, 0, 0, 0, di.valor
              FROM devolucion_items di
              JOIN devoluciones d ON d.empresa_id = di.empresa_id AND d.devolucion_id = di.devolucion_id
              JOIN ventas v ON v.empresa_id = d.empresa_id AND v.venta_id = d.venta_id
             WHERE di.empresa_id = :empresa AND d.empresa_id = :empresa AND v.empresa_id = :empresa
               AND d.creado_en >= :inicio AND d.creado_en < :fin
            """;

    private static final String SUMAS = """
            COALESCE(SUM(t.vendidas), 0) AS vendidas,
            COALESCE(SUM(t.devueltas), 0) AS devueltas,
            COALESCE(SUM(t.subtotal), 0) AS subtotal,
            COALESCE(SUM(t.descuentos), 0) AS descuentos,
            COALESCE(SUM(t.iva), 0) AS iva,
            COALESCE(SUM(t.inc), 0) AS inc,
            COALESCE(SUM(t.subtotal) - SUM(t.descuentos) + SUM(t.iva) + SUM(t.inc), 0) AS vendido,
            COALESCE(SUM(t.devoluciones), 0) AS devoluciones,
            COALESCE(SUM(t.subtotal) - SUM(t.descuentos) + SUM(t.iva) + SUM(t.inc) - SUM(t.devoluciones), 0) AS neto
            """;

    /** De mayor a menor neto; a igual neto, el de menor id. */
    private static final String ORDEN = "ORDER BY neto DESC, t.id";

    /**
     * Las dos ramas con el id de cada agrupación: el producto de la línea o el vendedor de la venta. Cada
     * sentencia sale de constantes, una por agrupación, y no de un método que arme el texto: así
     * {@code database/verificar_sql_del_backend.py} la sabe reconstruir y pasar por {@code PREPARE}.
     */
    private static final String RAMAS_POR_PRODUCTO = RAMAS.formatted("i.producto_id", "di.producto_id");
    private static final String RAMAS_POR_VENDEDOR = RAMAS.formatted("v.usuario_id", "v.usuario_id");

    /** El nombre del producto o del vendedor (aunque esté inactivo), unido por el id de la agrupación. */
    private static final String NOMBRE_DE_PRODUCTO =
            "JOIN productos n ON n.empresa_id = :empresa AND n.producto_id = t.id";
    private static final String NOMBRE_DE_VENDEDOR =
            "JOIN usuarios n ON n.empresa_id = :empresa AND n.usuario_id = t.id";

    /** La tabla agrupada, con el nombre y en su orden. */
    private static final String TABLA = """
            SELECT t.id, n.nombre AS nombre, %s
              FROM (%s) t
              %s
             GROUP BY t.id, n.nombre
             %s
            """;
    private static final String TABLA_POR_PRODUCTO =
            TABLA.formatted(SUMAS, RAMAS_POR_PRODUCTO, NOMBRE_DE_PRODUCTO, ORDEN);
    private static final String TABLA_POR_VENDEDOR =
            TABLA.formatted(SUMAS, RAMAS_POR_VENDEDOR, NOMBRE_DE_VENDEDOR, ORDEN);

    /** Los totales de todo el período y cuántas filas tiene la tabla. */
    private static final String RESUMEN = """
            SELECT COUNT(DISTINCT t.id) AS filas, %s
              FROM (%s) t
            """;
    private static final String RESUMEN_POR_PRODUCTO = RESUMEN.formatted(SUMAS, RAMAS_POR_PRODUCTO);
    private static final String RESUMEN_POR_VENDEDOR = RESUMEN.formatted(SUMAS, RAMAS_POR_VENDEDOR);

    private final JdbcClient jdbc;

    public RepositorioInformeVentas(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Los totales y la página pedida: dos sentencias, siempre las mismas, sin importar cuántos productos o
     * vendedores haya. Quien llama decide el tamaño de la página y la transacción: para que los totales y la
     * tabla salgan de la misma lectura, esto debe correr dentro de una sola.
     */
    public InformeVentas pagina(Integer empresa, Periodo periodo, Agrupacion agrupar, int pagina, int tamano) {
        Resumen resumen = resumen(empresa, periodo, agrupar);
        var consulta = agrupar == Agrupacion.VENDEDOR
                ? jdbc.sql(TABLA_POR_VENDEDOR + " LIMIT :tamano OFFSET :desplazamiento")
                : jdbc.sql(TABLA_POR_PRODUCTO + " LIMIT :tamano OFFSET :desplazamiento");
        List<Fila> filas = consulta
                .param("empresa", empresa)
                .param("inicio", periodo.inicio())
                .param("fin", periodo.fin())
                .param("tamano", tamano)
                .param("desplazamiento", (long) pagina * tamano)
                .query((rs, n) -> fila(rs))
                .list();
        return new InformeVentas(periodo, agrupar.clave(), resumen.totales(), filas, resumen.filas());
    }

    /** Los totales de todo el período y cuántas filas tiene la tabla (para el Excel, que recorre la tabla aparte). */
    public Resumen resumen(Integer empresa, Periodo periodo, Agrupacion agrupar) {
        var consulta = agrupar == Agrupacion.VENDEDOR ? jdbc.sql(RESUMEN_POR_VENDEDOR) : jdbc.sql(RESUMEN_POR_PRODUCTO);
        return consulta
                .param("empresa", empresa)
                .param("inicio", periodo.inicio())
                .param("fin", periodo.fin())
                .query((rs, n) -> new Resumen(new Totales(rs.getLong("vendidas"), rs.getLong("devueltas"),
                        rs.getBigDecimal("subtotal"), rs.getBigDecimal("descuentos"), rs.getBigDecimal("iva"),
                        rs.getBigDecimal("inc"), rs.getBigDecimal("vendido"), rs.getBigDecimal("devoluciones"), rs.getBigDecimal("neto")),
                        rs.getLong("filas")))
                .single();
    }

    /**
     * Cada fila de la tabla completa, en el orden de la pantalla, con un cursor: el conector de MySQL con
     * {@code fetchSize = Integer.MIN_VALUE} entrega fila a fila y no junta el resultado en memoria, de modo
     * que lo que se retiene no crece con el número de filas. Mientras el cursor está abierto no se puede
     * lanzar otra sentencia por la misma conexión: {@code fila} solo debe escribir.
     */
    public void recorrer(Integer empresa, Periodo periodo, Agrupacion agrupar, Consumer<Fila> fila) {
        var consulta = agrupar == Agrupacion.VENDEDOR ? jdbc.sql(TABLA_POR_VENDEDOR) : jdbc.sql(TABLA_POR_PRODUCTO);
        consulta
                .withFetchSize(Integer.MIN_VALUE)
                .param("empresa", empresa)
                .param("inicio", periodo.inicio())
                .param("fin", periodo.fin())
                .query((RowCallbackHandler) rs -> fila.accept(fila(rs)));
    }

    // ------------------------------------------------------------------------------ por dentro

    /** Convierte una fila agrupada (por producto o por vendedor) en un {@code Fila} del informe. */
    private static Fila fila(ResultSet rs) throws SQLException {
        return new Fila(rs.getInt("id"), rs.getString("nombre"), rs.getLong("vendidas"), rs.getLong("devueltas"),
                rs.getBigDecimal("subtotal"), rs.getBigDecimal("descuentos"), rs.getBigDecimal("iva"),
                rs.getBigDecimal("inc"), rs.getBigDecimal("vendido"), rs.getBigDecimal("devoluciones"), rs.getBigDecimal("neto"));
    }
}

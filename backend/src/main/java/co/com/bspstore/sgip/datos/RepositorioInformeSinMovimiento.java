package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.api.dto.InformeSinMovimiento.Fila;
import co.com.bspstore.sgip.logica.informes.Periodo;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Las lecturas de «sin movimiento» (RF-58): los totales, una página de la tabla y el recorrido completo con
 * cursor para el Excel.
 *
 * ## Qué entra
 *
 * Los productos <b>activos</b> con existencia mayor que cero que no tienen ningún movimiento
 * {@code EGRESO} en el período, que se mira como un intervalo semiabierto {@code [inicio, fin)} (ver
 * {@link Periodo}). Hoy el único que escribe un {@code EGRESO} es la venta (§5.2 del diseño; la prueba
 * {@code soloLaVentaEscribeEgreso} la protege), así que «sin egreso» es «sin venta». Un ingreso, un ajuste o
 * una devolución no cuentan: un producto que se repuso pero no se vende sigue quieto.
 *
 * El capital inmovilizado de una referencia es {@code existencia × costo}, con el costo vigente del producto.
 *
 * ## La última venta
 *
 * Es el {@code MAX(fecha)} de los egresos del producto <i>sin límite de fecha</i>: puede ser anterior al
 * período (lo normal) o posterior si se pide un período pasado. Nula si el producto nunca se vendió.
 * La página la lee con una consulta agrupada limitada a los ids de la página; el Excel, que recorre todo, la
 * une con una sola subconsulta agrupada para no consultar producto por producto.
 *
 * Toda sentencia filtra {@code empresa_id} en cada tabla que toca (RN-16).
 */
@Repository
public class RepositorioInformeSinMovimiento {

    /** Las dos cifras de arriba de lo que pasa el filtro. */
    public record Totales(long referencias, BigDecimal capital) {
    }

    /**
     * Los que entran: activos, con existencia y sin egreso en {@code [:inicio, :fin)}. El {@code NOT EXISTS}
     * se resuelve producto por producto con los índices de {@code movimientos_inventario}.
     */
    private static final String ENTRAN = """
            p.empresa_id = :empresa
            AND p.activo = TRUE
            AND p.existencia > 0
            AND (:categoria IS NULL OR p.categoria_id = :categoria)
            AND NOT EXISTS (SELECT 1
                              FROM movimientos_inventario m
                             WHERE m.empresa_id = :empresa
                               AND m.producto_id = p.producto_id
                               AND m.tipo = 'EGRESO'
                               AND m.fecha >= :inicio AND m.fecha < :fin)
            """;

    private static final String CAPITAL = "p.existencia * p.costo";

    private static final String ORDEN = "ORDER BY " + CAPITAL + " DESC, p.producto_id";

    private final JdbcClient jdbc;

    public RepositorioInformeSinMovimiento(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Los totales y la página pedida: tres sentencias, siempre las mismas, sin importar cuántos productos
     * haya (totales; página; última venta de los ids de la página, que se omite si la página está vacía).
     *
     * Quien llama decide el tamaño de la página y la transacción: para que los totales y la tabla salgan de
     * la misma lectura, esto debe correr dentro de una sola.
     */
    public InformeSinMovimiento pagina(Integer empresa, Periodo periodo, Integer categoriaId, int pagina,
                                       int tamano) {
        Totales totales = totales(empresa, periodo, categoriaId);
        List<Fila> filas = leerPagina(empresa, periodo, categoriaId, pagina, tamano);
        return new InformeSinMovimiento(periodo, totales.referencias(), totales.capital(), filas,
                totales.referencias());
    }

    /** Solo los totales de lo que pasa el filtro (para el Excel, que recorre la tabla aparte). */
    public Totales totales(Integer empresa, Periodo periodo, Integer categoriaId) {
        return jdbc.sql("""
                        SELECT COUNT(*) AS referencias,
                               COALESCE(SUM(%s), 0) AS capital
                          FROM productos p
                         WHERE %s
                        """.formatted(CAPITAL, ENTRAN))
                .param("empresa", empresa)
                .param("categoria", categoriaId)
                .param("inicio", periodo.inicio())
                .param("fin", periodo.fin())
                .query((rs, n) -> new Totales(rs.getLong("referencias"), rs.getBigDecimal("capital")))
                .single();
    }

    /**
     * Cada fila de la tabla completa, en el orden de la pantalla, con un cursor: el conector de MySQL con
     * {@code fetchSize = Integer.MIN_VALUE} entrega fila a fila y no junta el resultado en memoria, de modo
     * que lo que se retiene no crece con el número de productos. Mientras el cursor está abierto no se puede
     * lanzar otra sentencia por la misma conexión: {@code fila} solo debe escribir.
     */
    public void recorrer(Integer empresa, Periodo periodo, Integer categoriaId, Consumer<Fila> fila) {
        jdbc.sql("""
                        SELECT p.producto_id, p.codigo, p.nombre, p.existencia, p.costo,
                               %s AS capital, u.ultima_venta
                          FROM productos p
                          LEFT JOIN (SELECT producto_id, MAX(fecha) AS ultima_venta
                                       FROM movimientos_inventario
                                      WHERE empresa_id = :empresa AND tipo = 'EGRESO'
                                      GROUP BY producto_id) u
                                 ON u.producto_id = p.producto_id
                         WHERE %s
                         %s
                        """.formatted(CAPITAL, ENTRAN, ORDEN))
                .withFetchSize(Integer.MIN_VALUE)
                .param("empresa", empresa)
                .param("categoria", categoriaId)
                .param("inicio", periodo.inicio())
                .param("fin", periodo.fin())
                .query((RowCallbackHandler) rs ->
                        fila.accept(fila(rs, rs.getObject("ultima_venta", LocalDateTime.class))));
    }

    /** El nombre de una categoría de la empresa; vacío si no existe o es de otra empresa. */
    public Optional<String> nombreDeCategoria(Integer empresa, Integer categoriaId) {
        return NombreDeCategoria.de(jdbc, empresa, categoriaId);
    }

    // ------------------------------------------------------------------------------ por dentro

    /** Lee una página de productos sin movimiento en dos consultas, cuyo costo no depende del total de productos. */
    private List<Fila> leerPagina(Integer empresa, Periodo periodo, Integer categoriaId, int pagina,
                                  int tamano) {
        // 1. La página de productos sin ventas en el período, con el capital inmovilizado, el orden y el
        //    desplazamiento.
        List<Fila> sinVenta = jdbc.sql("""
                        SELECT p.producto_id, p.codigo, p.nombre, p.existencia, p.costo, %s AS capital
                          FROM productos p
                         WHERE %s
                         %s
                         LIMIT :tamano OFFSET :desplazamiento
                        """.formatted(CAPITAL, ENTRAN, ORDEN))
                .param("empresa", empresa)
                .param("categoria", categoriaId)
                .param("inicio", periodo.inicio())
                .param("fin", periodo.fin())
                .param("tamano", tamano)
                .param("desplazamiento", (long) pagina * tamano)
                .query((rs, n) -> fila(rs, null))
                .list();
        if (sinVenta.isEmpty()) {
            return sinVenta;
        }

        // La última venta solo de los ids de la página: una consulta más, del tamaño de la página.
        // 2. La fecha de la última venta solo de los productos de esta página.
        List<Integer> ids = sinVenta.stream().map(Fila::productoId).toList();
        Map<Integer, LocalDateTime> ultimas = new HashMap<>();
        jdbc.sql("""
                        SELECT producto_id, MAX(fecha) AS ultima_venta
                          FROM movimientos_inventario
                         WHERE empresa_id = :empresa AND tipo = 'EGRESO' AND producto_id IN (:ids)
                         GROUP BY producto_id
                        """)
                .param("empresa", empresa)
                .param("ids", ids)
                .query((RowCallbackHandler) rs ->
                        ultimas.put(rs.getInt("producto_id"), rs.getObject("ultima_venta", LocalDateTime.class)));

        // 3. Unir cada fila con su última venta (nula si nunca se vendió).
        List<Fila> filas = new ArrayList<>(sinVenta.size());
        for (Fila f : sinVenta) {
            filas.add(new Fila(f.productoId(), f.codigo(), f.nombre(), f.existencia(), f.costo(), f.capital(),
                    ultimas.get(f.productoId())));
        }
        return filas;
    }

    /** Convierte una fila de la consulta en un {@code Fila} del informe, con la fecha de la última venta dada. */
    private static Fila fila(ResultSet rs, LocalDateTime ultimaVenta) throws SQLException {
        return new Fila(rs.getInt("producto_id"), rs.getString("codigo"), rs.getString("nombre"),
                rs.getInt("existencia"), rs.getBigDecimal("costo"), rs.getBigDecimal("capital"), ultimaVenta);
    }
}

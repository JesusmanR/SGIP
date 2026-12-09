package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformePendientes;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Los encargos (RF-42, RF-69): las líneas de venta con {@code cantidad_encargo > 0} que todavía no se
 * han entregado, y la marca de entrega a mano.
 *
 * <h2>El estado no se guarda</h2>
 *
 * Un encargo está «pendiente» mientras la existencia de su producto siga en negativo y «llegó» desde
 * que es cero o más. Se calcula al consultar: no hay trigger y {@code ventas.reposicion_pendiente} no
 * se actualiza (esa marca dice que la venta tuvo encargo, no cuál es su estado de hoy).
 *
 * Toda sentencia lleva {@code empresa_id} (ADR-0011), también las uniones. La lista es una sola
 * consulta con un tope y va por {@code ix_venitems_encargos}. El informe de pendientes de reposición (RF-69)
 * lee las mismas líneas por {@link #ENCARGOS_ABIERTOS}. Los datos personales (nombre y teléfono
 * del cliente) se devuelven a quien llama y no se escriben en ningún registro del servidor.
 */
@Repository
public class RepositorioEncargos {

    /**
     * Qué es un encargo abierto, para quien lo lista: la línea de una venta vigente (no anulada), con
     * {@code cantidad_encargo > 0}, sin entregar y que no se devolvió por completo (RF-68). Es el criterio de la
     * caja ({@link #listar}) y el del informe de pendientes de reposición (RF-69): uno solo, para que las dos
     * pantallas no puedan discrepar. Las consultas que la usan nombran la línea {@code i}
     * ({@code venta_items}), la venta {@code v} y el producto {@code p}; el producto se filtra aparte según el
     * estado. La subconsulta repite el filtro por empresa.
     */
    static final String ENCARGOS_ABIERTOS = """
            i.empresa_id = :empresa AND i.cantidad_encargo > 0
               AND i.encargo_entregado_en IS NULL AND v.estado <> 'ANULADA'
               AND i.cantidad > (SELECT COALESCE(SUM(di.cantidad), 0)
                       FROM devolucion_items di
                       JOIN devoluciones dv ON dv.empresa_id = di.empresa_id
                                           AND dv.devolucion_id = di.devolucion_id
                      WHERE dv.empresa_id = :empresa AND di.empresa_id = :empresa
                        AND dv.venta_id = i.venta_id AND di.producto_id = i.producto_id)""";

    private final JdbcClient jdbc;

    public RepositorioEncargos(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Una fila de la lista; el estado y la antigüedad los calcula quien llama. */
    public record FilaDeEncargo(Long itemId, Long ventaId, String consecutivo, LocalDateTime fecha, String cliente,
                                String telefono, Integer productoId, String codigo, String producto, int cantidad,
                                int cantidadEncargo, LocalDate entregaEstimada, int existencia) {}

    /**
     * Los encargos sin entregar de una venta vigente (no anulada) y de una línea que no se devolvió por
     * completo (RF-68; la subconsulta repite el filtro por empresa) cuyo producto ya llegó ({@code llego}) o todavía
     * no. Del que prometió la fecha más cercana al más lejano: es lo que hay que perseguir primero.
     */
    public List<FilaDeEncargo> listar(Integer empresaId, boolean llego, int tope) {
        return jdbc.sql("""
                        SELECT i.item_id, v.venta_id, v.consecutivo, v.fecha, c.razon_social AS cliente,
                               c.telefono, p.producto_id, p.codigo, p.nombre AS producto, i.cantidad,
                               i.cantidad_encargo, i.entrega_estimada, p.existencia
                          FROM venta_items i
                          JOIN ventas v ON v.empresa_id = i.empresa_id AND v.venta_id = i.venta_id
                          JOIN clientes c ON c.empresa_id = v.empresa_id AND c.cliente_id = v.cliente_id
                          JOIN productos p ON p.empresa_id = i.empresa_id AND p.producto_id = i.producto_id
                         WHERE %s

                           AND (p.existencia >= 0) = :llego
                         ORDER BY i.entrega_estimada, i.item_id
                         LIMIT :tope
                        """.formatted(ENCARGOS_ABIERTOS))
                .param("empresa", empresaId)
                .param("llego", llego)
                .param("tope", tope)
                .query(FilaDeEncargo.class)
                .list();
    }

    /**
     * Lo que dicen las tarjetas del informe de pendientes y cuántas filas tiene la tabla con el filtro.
     * {@code encargos} y {@code unidadesPorReponer} son siempre los de los encargos pendientes (la existencia
     * de su producto sigue en negativo) y no cambian con el filtro; {@code filas} sí. {@code unidadesBajoCero}
     * es la cifra del Panel: Σ −existencia de los productos <b>activos</b> en negativo, con encargo o sin él.
     */
    public record TotalesDePendientes(long encargos, long unidadesPorReponer, long unidadesBajoCero, long filas) {}

    /**
     * La tabla del informe: la línea con su venta, su cliente, su producto, quien vendió ({@code ventas.usuario_id})
     * y quien autorizó ({@code ventas.autorizada_por}, que puede faltar: por eso un {@code LEFT JOIN}). Cada
     * tabla lleva su {@code empresa_id}. De la venta más antigua a la más reciente y, en la misma venta, por línea.
     */
    private static final String TABLA_DEL_INFORME = """
            SELECT v.venta_id, v.consecutivo AS venta, v.fecha, c.razon_social AS cliente, p.codigo,
                   p.nombre AS producto, i.cantidad_encargo AS unidades, i.entrega_estimada,
                   u.nombre AS vendedor, a.nombre AS autorizo
              FROM venta_items i
              JOIN ventas v ON v.empresa_id = i.empresa_id AND v.venta_id = i.venta_id
              JOIN clientes c ON c.empresa_id = v.empresa_id AND c.cliente_id = v.cliente_id
              JOIN productos p ON p.empresa_id = i.empresa_id AND p.producto_id = i.producto_id
              JOIN usuarios u ON u.empresa_id = v.empresa_id AND u.usuario_id = v.usuario_id
              LEFT JOIN usuarios a ON a.empresa_id = v.empresa_id AND a.usuario_id = v.autorizada_por
                                  AND a.empresa_id = :empresa
             WHERE %s
               AND v.empresa_id = :empresa AND c.empresa_id = :empresa AND p.empresa_id = :empresa
               AND u.empresa_id = :empresa
               AND (p.existencia >= 0) = :llego
             ORDER BY v.fecha, i.item_id
            """.formatted(ENCARGOS_ABIERTOS);

    /**
     * Las tarjetas y el total de filas, en una sola sentencia sobre los mismos encargos abiertos de la tabla. Las
     * sumas condicionales separan los pendientes (las tarjetas) de los de la tabla ({@code :llego}); las
     * unidades bajo cero son una subconsulta aparte sobre {@code productos}: no pasan por la vista de precios,
     * que por cada producto calcula reglas que aquí no hacen falta.
     */
    public TotalesDePendientes totalesParaInforme(Integer empresaId, boolean llego) {
        return jdbc.sql("""
                        SELECT CAST(COALESCE(SUM(p.existencia < 0), 0) AS SIGNED) AS encargos,
                               CAST(COALESCE(SUM(CASE WHEN p.existencia < 0 THEN i.cantidad_encargo ELSE 0 END), 0)
                                    AS SIGNED) AS unidades_por_reponer,
                               CAST(COALESCE(SUM((p.existencia >= 0) = :llego), 0) AS SIGNED) AS filas,
                               (SELECT CAST(COALESCE(SUM(-b.existencia), 0) AS SIGNED)
                                  FROM productos b
                                 WHERE b.empresa_id = :empresa AND b.activo = 1 AND b.existencia < 0)
                                 AS unidades_bajo_cero
                          FROM venta_items i
                          JOIN ventas v ON v.empresa_id = i.empresa_id AND v.venta_id = i.venta_id
                          JOIN productos p ON p.empresa_id = i.empresa_id AND p.producto_id = i.producto_id
                         WHERE %s
                           AND v.empresa_id = :empresa AND p.empresa_id = :empresa
                        """.formatted(ENCARGOS_ABIERTOS))
                .param("empresa", empresaId)
                .param("llego", llego)
                .query((rs, n) -> new TotalesDePendientes(rs.getLong("encargos"), rs.getLong("unidades_por_reponer"),
                        rs.getLong("unidades_bajo_cero"), rs.getLong("filas")))
                .single();
    }

    /** Una página de la tabla del informe: {@code pagina} desde 0, {@code tamano} de 1 en adelante. */
    public List<InformePendientes.Fila> paginaParaInforme(Integer empresaId, boolean llego, int pagina, int tamano) {
        return jdbc.sql(TABLA_DEL_INFORME + " LIMIT :tamano OFFSET :desplazamiento")
                .param("empresa", empresaId)
                .param("llego", llego)
                .param("tamano", tamano)
                .param("desplazamiento", (long) pagina * tamano)
                .query((rs, n) -> fila(rs))
                .list();
    }

    /**
     * Cada fila de la tabla completa, en el orden de la pantalla, con un cursor: con
     * {@code fetchSize = Integer.MIN_VALUE} el conector de MySQL entrega fila a fila y no junta el resultado en
     * memoria. Mientras el cursor está abierto no se puede lanzar otra sentencia por la misma conexión:
     * {@code fila} solo debe escribir.
     */
    public void recorrerParaInforme(Integer empresaId, boolean llego, Consumer<InformePendientes.Fila> fila) {
        jdbc.sql(TABLA_DEL_INFORME)
                .withFetchSize(Integer.MIN_VALUE)
                .param("empresa", empresaId)
                .param("llego", llego)
                .query((RowCallbackHandler) rs -> fila.accept(fila(rs)));
    }

    /** Convierte una fila de la consulta de pendientes en el DTO del informe. */
    private static InformePendientes.Fila fila(ResultSet rs) throws SQLException {
        return new InformePendientes.Fila(rs.getLong("venta_id"), rs.getString("venta"),
                rs.getObject("fecha", LocalDateTime.class), rs.getString("cliente"), rs.getString("codigo"),
                rs.getString("producto"), rs.getInt("unidades"), rs.getObject("entrega_estimada", LocalDate.class),
                rs.getString("vendedor"), rs.getString("autorizo"));
    }

    /**
     * Toma la fila de la venta de la línea {@code FOR UPDATE} por clave primaria, hasta el fin de la
     * transacción, y dice si la línea es un encargo de la empresa. Es lo primero que hace la entrega
     * (véase {@link RepositorioDomicilios#bloquearVentaParaEntregar}). Una sola sentencia: la línea se lee
     * sin bloquear (el {@code venta_id} de una línea no cambia nunca) y solo la venta ({@code OF v}) se
     * bloquea; {@code STRAIGHT_JOIN} y {@code FORCE INDEX (PRIMARY)} fijan el camino, como en
     * {@link RepositorioDomicilios#bloquearVenta}.
     */
    public boolean bloquearVentaDelEncargo(Integer empresaId, Long itemId) {
        return jdbc.sql("""
                        SELECT v.venta_id
                          FROM venta_items i
                          STRAIGHT_JOIN ventas v FORCE INDEX (PRIMARY)
                            ON v.venta_id = i.venta_id AND v.empresa_id = i.empresa_id
                         WHERE i.empresa_id = :empresa AND i.item_id = :item AND i.cantidad_encargo > 0
                           FOR UPDATE OF v
                        """)
                .param("empresa", empresaId)
                .param("item", itemId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /**
     * Marca la línea de encargo como entregada, <b>solo si es un encargo y todavía no lo estaba</b>: la
     * condición {@code encargo_entregado_en IS NULL} va en la propia actualización y es lo que decide quién
     * llegó primero cuando dos entregas coinciden (véase {@link RepositorioDomicilios#marcarEntregado}).
     */
    public int marcarEntregado(Integer empresaId, Long itemId, LocalDateTime cuando, Integer quien) {
        return jdbc.sql("""
                        UPDATE venta_items SET encargo_entregado_en = :cuando, encargo_entregado_por = :quien
                         WHERE empresa_id = :empresa AND item_id = :item AND cantidad_encargo > 0
                           AND encargo_entregado_en IS NULL
                        """)
                .param("cuando", cuando)
                .param("quien", quien)
                .param("empresa", empresaId)
                .param("item", itemId)
                .update();
    }

    /** Cómo está una línea de encargo: si ya se entregó y si su venta sigue vigente. Vacío si no es un encargo de la empresa. */
    public record EstadoDelEncargo(boolean entregado, boolean ventaVigente, boolean devuelto) {}

    /**
     * El estado de una línea de encargo de la empresa (entregada, venta vigente, devuelta); vacío si no es un encargo
     * suyo.
     */
    public Optional<EstadoDelEncargo> estadoDelEncargo(Integer empresaId, Long itemId) {
        return jdbc.sql("""
                        SELECT i.encargo_entregado_en IS NOT NULL AS entregado, v.estado <> 'ANULADA' AS venta_vigente,
                               i.cantidad <= (SELECT COALESCE(SUM(di.cantidad), 0)
                                   FROM devolucion_items di
                                   JOIN devoluciones dv ON dv.empresa_id = di.empresa_id
                                                       AND dv.devolucion_id = di.devolucion_id
                                  WHERE dv.empresa_id = :empresa AND di.empresa_id = :empresa
                                    AND dv.venta_id = i.venta_id AND di.producto_id = i.producto_id)
 AS devuelto
                          FROM venta_items i
                          JOIN ventas v ON v.empresa_id = i.empresa_id AND v.venta_id = i.venta_id
                         WHERE i.empresa_id = :empresa AND i.item_id = :item AND i.cantidad_encargo > 0
                        """)
                .param("empresa", empresaId)
                .param("item", itemId)
                .query(EstadoDelEncargo.class)
                .optional();
    }
}

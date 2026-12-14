package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CategoriaDeVitrina;
import co.com.bspstore.sgip.api.dto.ProductoDeVitrina;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.PuertaDeCatalogo;
import co.com.bspstore.sgip.util.Comodines;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Todas las lecturas del catálogo público, las de la puerta y las de lo que hay detrás. Quien tiene la clave
 * no tiene sesión, así que aquí la empresa nunca sale de la sesión: la entrega la puerta ({@link #puertaDe}) y
 * cada consulta de después la recibe como parámetro y la lleva en su {@code WHERE}.
 *
 * Es aparte de {@link RepositorioCatalogoPublico}, que es el lado del administrador, y de {@link ConsultaCatalogo},
 * porque aquel filtra también por código y SKU y entrega el costo y la existencia. Las columnas que salen de
 * aquí son las de las listas blancas de los DTO y ninguna más; la existencia se lee solo para decidir si hay
 * y nunca viaja.
 */
@Repository
public class ConsultaVitrina {

    private final JdbcClient jdbc;

    public ConsultaVitrina(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * La puerta: de la clave a la empresa, con todo lo que hace falta para decidir si el catálogo está
     * disponible, en una sola consulta. Vacío si la clave no existe. La comparación es binaria (la columna es
     * {@code ascii_bin}) y usa el índice único de la clave.
     *
     * El nombre es el comercial y, si el administrador no lo escribió, la razón social: la misma regla del
     * recibo y de las cotizaciones.
     */
    public Optional<PuertaDeCatalogo> puertaDe(String clave) {
        return jdbc.sql("""
                        SELECT e.empresa_id,
                               COALESCE(NULLIF(TRIM(e.nombre_comercial), ''), e.razon_social) AS negocio,
                               e.logo_ruta, e.catalogo_activo, e.estado, s.fin_prueba, s.plan
                          FROM empresas e
                          JOIN suscripciones s ON s.empresa_id = e.empresa_id
                         WHERE e.catalogo_clave = :clave
                        """)
                .param("clave", clave)
                .query((rs, fila) -> new PuertaDeCatalogo(rs.getInt("empresa_id"), rs.getString("negocio"),
                        rs.getString("logo_ruta"), rs.getBoolean("catalogo_activo"),
                        EstadoEmpresa.valueOf(rs.getString("estado")),
                        rs.getObject("fin_prueba", LocalDate.class), rs.getString("plan")))
                .optional();
    }

    /** Las categorías de la empresa que tienen al menos un producto activo, por nombre. */
    public List<CategoriaDeVitrina> categorias(Integer empresaId) {
        return jdbc.sql("""
                        SELECT c.categoria_id, c.nombre
                          FROM categorias c
                         WHERE c.empresa_id = :empresa
                           AND EXISTS (SELECT 1 FROM productos p
                                        WHERE p.empresa_id = c.empresa_id
                                          AND p.categoria_id = c.categoria_id
                                          AND p.activo = 1)
                         ORDER BY c.nombre, c.categoria_id
                        """)
                .param("empresa", empresaId)
                .query((rs, fila) -> new CategoriaDeVitrina(rs.getInt("categoria_id"), rs.getString("nombre")))
                .list();
    }

    /**
     * Los filtros de la lista, los mismos para el total y para la página para que cuenten siempre lo mismo.
     * La búsqueda mira solo el nombre: el SKU y el código no se pueden confirmar tanteando. Cada filtro se
     * anula a sí mismo cuando llega nulo, de modo que hay una sola sentencia y no una por combinación.
     */
    private static final String FILTROS = """
            WHERE p.empresa_id = :empresa
              AND p.activo = 1
              AND (:patron IS NULL OR p.nombre LIKE :patron)
              AND (:categoria IS NULL OR p.categoria_id = :categoria)
            """;

    private static final String SQL_CONTAR = """
            SELECT COUNT(*) FROM productos p
            %s""".formatted(FILTROS);

    /**
     * La página, a la vista de las pruebas y del analizador de SQL del CI (que solo reconstruye constantes):
     * ordena y corta primero sobre `productos`, por el índice de la V54, y solo después se une a la vista de
     * precios para esas filas, como la página del catálogo del administrador. {@code tieneImagen} pide lo mismo
     * que la ruta de la imagen: la principal con la miniatura guardada.
     */
    static final String SQL_PAGINA = """
            SELECT v.producto_id, v.nombre, v.presentacion, v.categoria, v.total_contado,
                   v.tributacion_sin_configurar, v.existencia,
                   EXISTS (SELECT 1 FROM producto_imagenes i
                            WHERE i.empresa_id = v.empresa_id
                              AND i.producto_id = v.producto_id
                              AND i.principal = TRUE
                              AND i.miniatura_ruta IS NOT NULL) AS tiene_imagen
              FROM (SELECT p.producto_id AS id_de_la_pagina FROM productos p
                    %s ORDER BY p.nombre, p.producto_id
                     LIMIT :tamano OFFSET :desde) AS pagina
              JOIN v_precios_producto v ON v.producto_id = pagina.id_de_la_pagina
               AND v.empresa_id = :empresa
             ORDER BY v.nombre, v.producto_id
            """.formatted(FILTROS);

    /** Cuántos productos activos de la empresa cumplen los filtros, sin importar la página. */
    public long contarProductos(Integer empresaId, String busqueda, Integer categoriaId) {
        return jdbc.sql(SQL_CONTAR)
                .param("empresa", empresaId)
                .param("patron", patronDe(busqueda))
                .param("categoria", categoriaId)
                .query(Long.class)
                .single();
    }

    /** Una página: {@code desde} filas saltadas y a lo sumo {@code tamano} devueltas, por nombre y luego por identificador. */
    public List<ProductoDeVitrina> productos(Integer empresaId, String busqueda, Integer categoriaId,
                                             long desde, int tamano) {
        return jdbc.sql(SQL_PAGINA)
                .param("empresa", empresaId)
                .param("patron", patronDe(busqueda))
                .param("categoria", categoriaId)
                .param("desde", desde)
                .param("tamano", tamano)
                .query((rs, fila) -> {
                    BigDecimal total = rs.getBigDecimal("total_contado");
                    boolean sinConfigurar = rs.getInt("tributacion_sin_configurar") == 1;
                    return new ProductoDeVitrina(rs.getInt("producto_id"), rs.getString("nombre"),
                            rs.getString("presentacion"), rs.getString("categoria"),
                            // Sin regla de margen no hay total, y con la tributación sin configurar el total puede
                            // no traer el IVA: en los dos casos no se muestra precio.
                            sinConfigurar ? null : total,
                            rs.getInt("existencia") > 0, rs.getBoolean("tiene_imagen"));
                })
                .list();
    }

    /**
     * La ruta de la miniatura guardada de la imagen principal de un producto que sea activo y de esta empresa.
     * Vacío si el producto no existe, es de otra empresa, está inactivo, no tiene imagen principal o su imagen
     * no tiene miniatura guardada: no se genera una al vuelo en una ruta anónima.
     */
    public Optional<String> miniaturaDe(Integer empresaId, Integer productoId) {
        return jdbc.sql("""
                        SELECT i.miniatura_ruta
                          FROM producto_imagenes i
                          JOIN productos p ON p.empresa_id = i.empresa_id AND p.producto_id = i.producto_id
                         WHERE i.empresa_id = :empresa
                           AND i.producto_id = :producto
                           AND i.principal = TRUE
                           AND i.miniatura_ruta IS NOT NULL
                           AND p.activo = 1
                        """)
                .param("empresa", empresaId)
                .param("producto", productoId)
                .query(String.class)
                .optional();
    }

    /**
     * El comodín se arma aquí y se pasa como parámetro, nunca concatenado en la sentencia, y lo que el comprador
     * teclea se escapa ({@link Comodines}): un «%» o un «_» buscan ese carácter y no «cualquier cosa». Sin texto
     * no hay filtro.
     */
    static String patronDe(String busqueda) {
        return busqueda == null || busqueda.isBlank() ? null : "%" + Comodines.escapar(busqueda.strip()) + "%";
    }
}

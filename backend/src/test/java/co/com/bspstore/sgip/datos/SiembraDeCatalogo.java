package co.com.bspstore.sgip.datos;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Empresas de prueba con catálogo para las pruebas con base del catálogo paginado (RF-16).
 *
 * Cada producto cuesta lo que un producto real: reglas de margen generales, de categoría, de proveedor y propias, e
 * impuesto general, por categoría y por producto (la misma forma que {@code PreciosPorEmpresaConBaseTest}), porque
 * la página ordena sobre la vista de precios y no sobre la tabla.
 *
 * Los nombres se repiten en bloques de {@code tamanoDeGrupo} («Producto 000001» para los primeros, «Producto 000002»
 * para los siguientes…) para que el desempate del orden se note. Un producto de cada tres queda en estado CRITICO y
 * el resto en ACTIVO: la existencia mínima nace en 5, así que 2 es crítico y 100 es activo.
 */
final class SiembraDeCatalogo {

    /** Lo que una prueba necesita saber de una empresa sembrada. */
    record Empresa(Integer id, Integer categoriaA, Integer categoriaB, Integer proveedorA, Integer proveedorB) {}

    private final RepositorioPlataforma plataforma;
    private final JdbcClient jdbc;
    private final List<Integer> empresas = new ArrayList<>();

    SiembraDeCatalogo(RepositorioPlataforma plataforma, JdbcClient jdbc) {
        this.plataforma = plataforma;
        this.jdbc = jdbc;
    }

    /** Una empresa con {@code n} productos; las categorías y los proveedores se reparten pares e impares. */
    Empresa sembrar(int n, int tamanoDeGrupo) {
        String marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        Integer e = plataforma.insertarEmpresa("E" + marca, "Prueba de catálogo " + marca, null, null, null);
        empresas.add(e);
        jdbc.sql("""
                INSERT INTO empresa_config (empresa_id, responsable_iva, aplica_exclusion_umbral)
                VALUES (:e, TRUE, TRUE)
                ON DUPLICATE KEY UPDATE responsable_iva = TRUE, aplica_exclusion_umbral = TRUE
                """).param("e", e).update();
        Integer catA = insertarCategoria(e, "Catálogo A");
        Integer catB = insertarCategoria(e, "Catálogo B");
        Integer provA = insertarProveedor(e, "Proveedor A", "A" + marca);
        Integer provB = insertarProveedor(e, "Proveedor B", "B" + marca);

        jdbc.sql("""
                INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku, codigo_barras,
                                       nombre, costo, existencia)
                WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < :n)
                SELECT /*+ SET_VAR(cte_max_recursion_depth = 100000) */
                       :e, IF(i % 2 = 0, :catA, :catB), IF(i % 3 = 0, :provA, :provB),
                       CONCAT('VOL-', i), CONCAT('VOL-', i), CONCAT('770', LPAD(i, 9, '0')),
                       CONCAT('Producto ', LPAD((i - 1) DIV :grupo + 1, 6, '0')),
                       1000 + (i % 500) * 7, IF(i % 3 = 0, 2, 100)
                  FROM n
                """)
                .param("n", n).param("e", e).param("grupo", tamanoDeGrupo)
                .param("catA", catA).param("catB", catB)
                .param("provA", provA).param("provB", provB)
                .update();

        jdbc.sql("""
                INSERT INTO reglas_margen (empresa_id, categoria_id, proveedor_id, forma_pago,
                                           forma_calculo, factor, vigente_desde, vigente_hasta)
                VALUES (:e, NULL,  NULL,   'CONTADO', 'SOBRE_COSTO',  1.2000, CURDATE() - INTERVAL 10 MONTH, NULL),
                       (:e, NULL,  NULL,   'CREDITO', 'SOBRE_COSTO',  1.2500, CURDATE() - INTERVAL 10 MONTH, NULL),
                       (:e, :catA, NULL,   'CONTADO', 'SOBRE_PRECIO', 1.3000, CURDATE() - INTERVAL 10 MONTH, NULL),
                       (:e, NULL,  :provA, 'CREDITO', 'SOBRE_COSTO',  1.3500, CURDATE() - INTERVAL 9 MONTH,  NULL),
                       (:e, :catB, :provB, 'CONTADO', 'SOBRE_COSTO',  1.4000, CURDATE() - INTERVAL 8 MONTH,  NULL)
                """)
                .param("e", e)
                .param("catA", catA).param("catB", catB)
                .param("provA", provA).param("provB", provB)
                .update();
        jdbc.sql("""
                INSERT INTO reglas_margen (empresa_id, producto_id, forma_pago, forma_calculo,
                                           factor, precio_fijo, vigente_desde)
                SELECT p.empresa_id, p.producto_id, f.forma, 'SOBRE_COSTO',
                       IF(p.producto_id % 2 = 0, 1.1500, NULL),
                       IF(p.producto_id % 2 = 0, NULL, 5000 + p.producto_id % 300),
                       CURDATE() - INTERVAL 10 MONTH
                  FROM productos p
                  JOIN (SELECT 'CONTADO' AS forma UNION ALL SELECT 'CREDITO') f
                 WHERE p.empresa_id = :e
                """).param("e", e).update();

        jdbc.sql("""
                INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id,
                                        vigente_desde)
                SELECT :e, NULL, NULL, t.tipo_impuesto_id, CURDATE() - INTERVAL 10 MONTH
                  FROM tipos_impuesto t WHERE t.codigo = 'IVA_19'
                UNION ALL
                SELECT :e, :catA, NULL, t.tipo_impuesto_id, CURDATE() - INTERVAL 10 MONTH
                  FROM tipos_impuesto t WHERE t.codigo = 'IVA_5'
                """)
                .param("e", e).param("catA", catA)
                .update();
        jdbc.sql("""
                INSERT INTO reglas_iva (empresa_id, producto_id, tipo_impuesto_id, vigente_desde)
                SELECT p.empresa_id, p.producto_id, t.tipo_impuesto_id, CURDATE() - INTERVAL 10 MONTH
                  FROM productos p
                  JOIN tipos_impuesto t ON t.codigo = 'EXCLUIDO'
                 WHERE p.empresa_id = :e AND p.producto_id % 10 = 0
                """).param("e", e).update();

        return new Empresa(e, catA, catB, provA, provB);
    }

    /** El motor recalcula sus estadísticas: sin esto el plan depende de cuándo lo hizo por última vez. */
    void analizar() {
        jdbc.sql("ANALYZE TABLE productos, reglas_margen, reglas_iva").query().listOfRows();
    }

    /** Borra todo lo sembrado, también si la prueba falló. */
    void borrar() {
        for (Integer empresa : empresas) {
            for (String tabla : List.of("reglas_iva", "reglas_margen", "productos", "proveedores",
                    "categorias", "empresa_config", "empresas")) {
                jdbc.sql("DELETE FROM " + tabla + " WHERE empresa_id = :empresa")
                        .param("empresa", empresa)
                        .update();
            }
        }
        empresas.clear();
    }

    private Integer insertarCategoria(Integer empresa, String nombre) {
        KeyHolder llave = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO categorias (empresa_id, nombre) VALUES (:e, :n)")
                .param("e", empresa).param("n", nombre).update(llave);
        return llave.getKeyAs(Number.class).intValue();
    }

    private Integer insertarProveedor(Integer empresa, String nombre, String nit) {
        KeyHolder llave = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO proveedores (empresa_id, razon_social, nit) VALUES (:e, :n, :nit)")
                .param("e", empresa).param("n", nombre).param("nit", nit).update(llave);
        return llave.getKeyAs(Number.class).intValue();
    }
}

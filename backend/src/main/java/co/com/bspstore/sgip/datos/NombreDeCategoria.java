package co.com.bspstore.sgip.datos;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Optional;

/**
 * La lectura del nombre de una categoría que comparten los informes con filtro de categoría (inventario
 * valorizado y sin movimiento): un solo texto de SQL para los dos.
 */
final class NombreDeCategoria {

    private NombreDeCategoria() {
        // Clase de utilidad: no se instancia
    }

    /** El nombre de una categoría de la empresa; vacío si no existe o es de otra empresa. */
    static Optional<String> de(JdbcClient jdbc, Integer empresa, Integer categoriaId) {
        return jdbc.sql("""
                        SELECT nombre FROM categorias
                         WHERE empresa_id = :empresa AND categoria_id = :categoria
                        """)
                .param("empresa", empresa)
                .param("categoria", categoriaId)
                .query(String.class)
                .optional();
    }
}

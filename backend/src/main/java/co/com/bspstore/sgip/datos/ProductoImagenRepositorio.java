package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.ProductoImagen;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Imágenes de producto ({@code producto_imagenes}). Todas las consultas llevan la empresa en la firma, para que la
 * capa de lógica no pueda olvidarla. Spring Data genera el SQL de los métodos {@code findBy...} y {@code countBy...} a
 * partir de su nombre; {@code mayorOrden} lleva su propia consulta.
 */
public interface ProductoImagenRepositorio extends JpaRepository<ProductoImagen, Integer> {

    /** La galería de un producto, en el orden en que se subieron. */
    List<ProductoImagen> findByEmpresaIdAndProductoIdOrderByOrden(Integer empresaId, Integer productoId);

    /** Cuántas imágenes tiene un producto (sirve para aplicar el tope por producto). */
    int countByEmpresaIdAndProductoId(Integer empresaId, Integer productoId);

    /** Una imagen por id, solo si es de la empresa; vacío si no existe o es de otra. */
    Optional<ProductoImagen> findByEmpresaIdAndId(Integer empresaId, Integer id);

    /** La imagen marcada como principal de un producto, si la tiene. */
    Optional<ProductoImagen> findByEmpresaIdAndProductoIdAndPrincipalTrue(
            Integer empresaId, Integer productoId);

    /**
     * El mayor orden usado, no cuántas hay. Borrar una imagen intermedia
     * deja huecos, y numerar la siguiente por el conteo chocaría contra
     * uq_producto_imagenes_orden.
     */
    @Query("SELECT COALESCE(MAX(i.orden), 0) FROM ProductoImagen i "
            + "WHERE i.empresaId = :empresaId AND i.productoId = :productoId")
    short mayorOrden(@Param("empresaId") Integer empresaId,
                     @Param("productoId") Integer productoId);
}

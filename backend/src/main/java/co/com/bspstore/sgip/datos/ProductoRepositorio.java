package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.Producto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Lado de escritura. La lectura del catálogo con precios no pasa por
 * aquí: va contra v_precios_producto a través de ConsultaCatalogo
 * (ADR-0003).
 *
 * Como en categorías, ninguna consulta prescinde de la empresa.
 */
public interface ProductoRepositorio extends JpaRepository<Producto, Integer> {

    /** Un producto por id, solo si es de la empresa. */
    Optional<Producto> findByEmpresaIdAndId(Integer empresaId, Integer id);

    /** Si ya hay un producto de la empresa con ese código (para rechazar el alta repetida). */
    boolean existsByEmpresaIdAndCodigo(Integer empresaId, String codigo);

    /** Si ya hay un producto de la empresa con ese SKU. */
    boolean existsByEmpresaIdAndSku(Integer empresaId, String sku);

    /**
     * Las dos de abajo excluyen al propio producto. Al editar, el codigo
     * que ya tiene no puede contar como repetido consigo mismo: sin el
     * «AndIdNot», guardar sin cambiar el codigo fallaria con que el
     * codigo ya existe.
     */
    boolean existsByEmpresaIdAndCodigoAndIdNot(Integer empresaId, String codigo, Integer id);

    /** Si otro producto (no este) de la empresa ya usa ese SKU. */
    boolean existsByEmpresaIdAndSkuAndIdNot(Integer empresaId, String sku, Integer id);

    /**
     * El codigo de barras es unico por empresa desde la V33. Un codigo
     * nulo no se consulta: la clave deja pasar tantos NULL como haga
     * falta, y los productos sin etiqueta son lo normal.
     */
    boolean existsByEmpresaIdAndCodigoBarras(Integer empresaId, String codigoBarras);

    /** Si otro producto (no este) de la empresa ya usa ese código de barras. */
    boolean existsByEmpresaIdAndCodigoBarrasAndIdNot(Integer empresaId, String codigoBarras, Integer id);

    /** Si el código de barras pertenece a un producto desactivado de la empresa (para avisar que está «oculto»). */
    boolean existsByEmpresaIdAndCodigoBarrasAndActivoFalse(Integer empresaId, String codigoBarras);

    /** Lo mismo que la anterior, pero excluyendo al producto que se está editando. */
    boolean existsByEmpresaIdAndCodigoBarrasAndIdNotAndActivoFalse(Integer empresaId, String codigoBarras, Integer id);

    /**
     * Para negarse a desactivar una categoria que todavia sostiene
     * productos. Cuenta solo los activos: los ya desactivados no
     * necesitan una categoria viva.
     */
    long countByEmpresaIdAndCategoriaIdAndActivoTrue(Integer empresaId, Integer categoriaId);

    /** Los productos activos de la empresa: lo que cuenta contra el tope del plan. */
    long countByEmpresaIdAndActivoTrue(Integer empresaId);
}

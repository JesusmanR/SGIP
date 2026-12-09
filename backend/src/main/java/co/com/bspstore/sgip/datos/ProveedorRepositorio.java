package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.Proveedor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Como en el resto del catálogo, ninguna consulta prescinde de la empresa. */
public interface ProveedorRepositorio extends JpaRepository<Proveedor, Integer> {

    /** Los proveedores activos de la empresa, ordenados por razón social. */
    List<Proveedor> findByEmpresaIdAndActivoTrueOrderByRazonSocial(Integer empresaId);

    /** Un proveedor por id, solo si es de la empresa. */
    Optional<Proveedor> findByEmpresaIdAndId(Integer empresaId, Integer id);

    /** Si la empresa ya tiene un proveedor con ese NIT (ya normalizado). */
    boolean existsByEmpresaIdAndNit(Integer empresaId, String nit);
}

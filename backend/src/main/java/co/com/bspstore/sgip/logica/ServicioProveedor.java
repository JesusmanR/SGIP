package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.SolicitudProveedor;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.ProveedorRepositorio;
import co.com.bspstore.sgip.modelo.Proveedor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Casos de uso de los proveedores de la empresa: listar, buscar y crear. La empresa sale siempre del contexto
 * de seguridad, nunca de la petición, así que un proveedor ajeno no se puede ver ni crear a nombre de otra.
 */
@Service
public class ServicioProveedor {

    private final ProveedorRepositorio proveedores;

    public ServicioProveedor(ProveedorRepositorio proveedores) {
        this.proveedores = proveedores;
    }

    /** Los proveedores activos de la empresa de la sesión, por razón social. */
    @Transactional(readOnly = true)
    public List<Proveedor> listar() {
        return proveedores.findByEmpresaIdAndActivoTrueOrderByRazonSocial(
                ContextoEmpresa.empresaActual());
    }

    /** Un proveedor de la empresa de la sesión; vacío si no existe o es de otra empresa. */
    @Transactional(readOnly = true)
    public Optional<Proveedor> buscar(Integer proveedorId) {
        return proveedores.findByEmpresaIdAndId(ContextoEmpresa.empresaActual(), proveedorId);
    }

    /** Crea un proveedor; el NIT (normalizado) no puede repetirse dentro de la empresa. */
    @Transactional
    public Proveedor crear(SolicitudProveedor s) {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 1. El NIT se normaliza para que «900.123-4» y «9001234» cuenten como el mismo.
        String nit = Proveedor.normalizarNit(s.nit());

        // 2. Se rechaza un NIT ya registrado en la empresa.
        if (proveedores.existsByEmpresaIdAndNit(empresa, nit)) {
            throw new NombreRepetidoException(
                    "Ya existe un proveedor con el NIT " + nit + " en esta empresa.");
        }

        // 3. Se crea con sus datos de contacto y su plazo de pago (cero si no se indicó) y se guarda.
        Proveedor p = new Proveedor(empresa, s.razonSocial(), nit);
        p.contactar(s.contacto(), s.correo(), s.telefono());
        p.fijarPlazo(s.plazoDias() == null ? 0 : s.plazoDias());
        return proveedores.save(p);
    }
}

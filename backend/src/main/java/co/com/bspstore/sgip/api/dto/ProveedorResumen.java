package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Proveedor;

/**
 * Un proveedor tal como lo devuelve la API de proveedores (pantalla P-06): datos de contacto y plazo en días. Se arma
 * desde la entidad {@code Proveedor} con {@link #de}.
 */
public record ProveedorResumen(
        Integer id,
        String razonSocial,
        String nit,
        String contacto,
        String correo,
        String telefono,
        int plazoDias
) {
    /** Copia al DTO los datos de un proveedor de la base. */
    public static ProveedorResumen de(Proveedor p) {
        return new ProveedorResumen(p.getId(), p.getRazonSocial(), p.getNit(),
                p.getContacto(), p.getCorreo(), p.getTelefono(), p.getPlazoDias());
    }
}

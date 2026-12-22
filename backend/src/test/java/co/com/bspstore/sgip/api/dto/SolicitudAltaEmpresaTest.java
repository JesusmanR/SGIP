package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SolicitudAltaEmpresaTest {

    @Test
    void laSolicitudNoImprimeLaContrasenaDelAdministrador() {
        String texto = new SolicitudAltaEmpresa(TipoDocumentoEmpresa.NIT, "900123456", "Tienda Ana S.A.S.", null, null,
                null, null, "Ana Pérez", "ana@tienda.co", "Clave2026secreta").toString();

        assertFalse(texto.contains("Clave2026secreta"));
    }
}

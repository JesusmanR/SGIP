package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Empresa;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** El plan contratado viaja en el resumen solo cuando quien lo arma lo pasa; si no, queda en null. */
class EmpresaResumenTest {

    private static Empresa empresa() {
        Empresa e = mock(Empresa.class);
        when(e.getId()).thenReturn(4);
        when(e.getNit()).thenReturn("900123456");
        when(e.getRazonSocial()).thenReturn("Black Steel Parts S.A.S.");
        when(e.getTipoDocumento()).thenReturn(TipoDocumentoEmpresa.NIT);
        return e;
    }

    @Test
    void conPlanLoLleva() {
        EmpresaResumen r = EmpresaResumen.de(empresa(), "Crece");

        assertEquals("Crece", r.plan());
        assertEquals(4, r.id());
        assertEquals("900123456", r.nit());
    }

    @Test
    void sinPasarElPlanQuedaEnNull() {
        assertNull(EmpresaResumen.de(empresa()).plan());
    }

    @Test
    void unPlanNullEsValido() {
        assertNull(EmpresaResumen.de(empresa(), null).plan());
    }
}

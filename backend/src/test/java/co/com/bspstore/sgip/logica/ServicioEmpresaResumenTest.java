package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.EmpresaRepositorio;
import co.com.bspstore.sgip.modelo.Empresa;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Los datos de la empresa de la sesión que usan los documentos, como los de «Mi empresa». */
class ServicioEmpresaResumenTest {

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void autenticarEnLaEmpresa(int empresa) {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "VENDEDOR", empresa);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR"))));
        SecurityContextHolder.setContext(c);
    }

    @Test
    void devuelveLaEmpresaDeLaSesion() {
        EmpresaRepositorio repositorio = mock(EmpresaRepositorio.class);
        Empresa e = mock(Empresa.class);
        when(e.getId()).thenReturn(4);
        when(e.getNit()).thenReturn("900123456");
        when(e.getRazonSocial()).thenReturn("Black Steel Parts S.A.S.");
        when(e.getTipoDocumento()).thenReturn(TipoDocumentoEmpresa.NIT);
        when(e.getNombreComercial()).thenReturn("Black Steel Parts");
        when(repositorio.findById(4)).thenReturn(Optional.of(e));
        autenticarEnLaEmpresa(4);

        EmpresaResumen resumen = new ServicioEmpresa(repositorio).resumen();

        assertEquals(4, resumen.id());
        assertEquals("900123456", resumen.nit());
        assertEquals("Black Steel Parts", resumen.nombreComercial());
        assertEquals(TipoDocumentoEmpresa.NIT, resumen.tipoDocumento());
        // El resumen de los documentos no consulta el plan: solo GET /empresa lo informa.
        assertNull(resumen.plan());
    }

    @Test
    void siLaEmpresaDeLaSesionNoExisteEsUnError() {
        EmpresaRepositorio repositorio = mock(EmpresaRepositorio.class);
        when(repositorio.findById(4)).thenReturn(Optional.empty());
        autenticarEnLaEmpresa(4);

        assertThrows(RecursoNoEncontradoException.class, () -> new ServicioEmpresa(repositorio).resumen());
    }
}

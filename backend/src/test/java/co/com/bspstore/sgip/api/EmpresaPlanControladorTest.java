package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.ProductoImagenRepositorio;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.AlmacenArchivos;
import co.com.bspstore.sgip.logica.ServicioImagenes;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.Empresa;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/v1/empresa informa el plan contratado de la empresa de la sesión, o null si no tiene suscripción.
 * El plan sale de {@code RepositorioPlataforma.planDe} y se pide por la empresa de la sesión.
 */
@WebMvcTest(controllers = ImagenControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class EmpresaPlanControladorTest {

    @Autowired MockMvc mvc;

    @MockitoBean ServicioImagenes imagenes;
    @MockitoBean ProductoImagenRepositorio repositorioImagenes;
    @MockitoBean AlmacenArchivos almacen;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
        Empresa e = mock(Empresa.class);
        when(e.getId()).thenReturn(4);
        when(e.getNit()).thenReturn("900123456");
        when(e.getRazonSocial()).thenReturn("Black Steel Parts S.A.S.");
        when(e.getTipoDocumento()).thenReturn(TipoDocumentoEmpresa.NIT);
        when(imagenes.empresaActual()).thenReturn(e);
    }

    private static RequestPostProcessor vendedor() {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "VENDEDOR", 4);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR"))));
    }

    @Test
    void laEmpresaConSuscripcionInformaSuPlan() throws Exception {
        when(plataforma.planDe(4)).thenReturn(Optional.of("OPERADOR"));

        mvc.perform(get("/api/v1/empresa").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.plan").value("OPERADOR"));
    }

    @Test
    void laEmpresaSinSuscripcionInformaPlanNull() throws Exception {
        when(plataforma.planDe(4)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/empresa").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.plan").value((Object) null));
    }
}

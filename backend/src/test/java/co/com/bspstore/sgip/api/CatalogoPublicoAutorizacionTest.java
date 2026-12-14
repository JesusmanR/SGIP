package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.PlanNoIncluyeException;
import co.com.bspstore.sgip.logica.ServicioCatalogoPublico;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.EstadoCatalogo;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasKey;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Quién enciende, apaga y cambia el enlace del catálogo QR: solo el administrador de la empresa.
 *
 * Pasa por la cadena de seguridad real, con la empresa ACTIVA, de modo que un 403 solo puede venir de
 * {@code @PreAuthorize}. Cada denegación comprueba que el servicio ni se enteró.
 */
@WebMvcTest(controllers = CatalogoPublicoControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class CatalogoPublicoAutorizacionTest {

    private static final String RUTA = "/api/v1/empresa/catalogo-publico";
    private static final String CLAVE = "a".repeat(32);

    @Autowired MockMvc mvc;

    @MockitoBean ServicioCatalogoPublico servicio;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
    }

    private static RequestPostProcessor como(String rol) {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", rol, 4);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + rol))));
    }

    @Test
    void sinSesionLasTresRutasDan401() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(put(RUTA).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA + "/clave")).andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @ValueSource(strings = {"VENDEDOR", "CLIENTE", "CONTADOR"})
    void conOtroRolLasTresRutasDan403(String rol) throws Exception {
        mvc.perform(get(RUTA).with(como(rol))).andExpect(status().isForbidden());
        mvc.perform(put(RUTA).with(como(rol)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(RUTA + "/clave").with(como(rol))).andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    void elAdministradorLeeElEstadoConLaClaveNulaEscrita() throws Exception {
        when(servicio.estado()).thenReturn(new EstadoCatalogo(false, null));

        mvc.perform(get(RUTA).with(como("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$", hasKey("clave")))
                .andExpect(jsonPath("$.clave").value((Object) null));
    }

    @Test
    void elAdministradorEnciendeYApaga() throws Exception {
        when(servicio.cambiarActivo(true)).thenReturn(new EstadoCatalogo(true, CLAVE));
        when(servicio.cambiarActivo(false)).thenReturn(new EstadoCatalogo(false, CLAVE));

        mvc.perform(put(RUTA).with(como("ADMINISTRADOR")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.clave").value(CLAVE));
        mvc.perform(put(RUTA).with(como("ADMINISTRADOR")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.clave").value(CLAVE));
    }

    @Test
    void elAdministradorCambiaLaClave() throws Exception {
        when(servicio.cambiarClave()).thenReturn(new EstadoCatalogo(true, CLAVE));

        mvc.perform(post(RUTA + "/clave").with(como("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clave").value(CLAVE));
        verify(servicio).cambiarClave();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"activo\":null}", "{\"activo\":\"quizá\"}", ""})
    void unPutSinActivoOMalEscritoDa400(String cuerpo) throws Exception {
        mvc.perform(put(RUTA).with(como("ADMINISTRADOR")).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    void siElPlanNoLaIncluyeEsUn403ConSuCodigo() throws Exception {
        when(servicio.cambiarClave()).thenThrow(new PlanNoIncluyeException(Plan.CRECE, Funcion.CATALOGO_QR));

        mvc.perform(post(RUTA + "/clave").with(como("ADMINISTRADOR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PLAN_NO_INCLUYE"));
    }
}

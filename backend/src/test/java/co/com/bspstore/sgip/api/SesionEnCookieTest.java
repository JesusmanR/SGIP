package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import co.com.bspstore.sgip.logica.google.VerificadorGoogle;
import co.com.bspstore.sgip.logica.registro.ServicioRegistro;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Sesion;
import co.com.bspstore.sgip.modelo.Usuario;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La sesión del navegador viaja en la cookie {@code sgip_sesion} (HttpOnly) más la cabecera {@code X-SGIP-Usuario};
 * {@code Bearer} sigue valiendo para quien no es un navegador.
 *
 * Pasa por la cadena de seguridad real, con la lógica de sesiones simulada: lo que se prueba es qué cookie se
 * emite, cuándo se acepta una y qué sesión cierra cada petición.
 */
@WebMvcTest(controllers = AutenticacionControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class SesionEnCookieTest {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String LOGOUT = "/api/v1/auth/logout";
    private static final String CLAVE = "/api/v1/auth/clave";
    private static final String CUERPO_LOGIN = "{\"correo\":\"ana@tienda.co\",\"clave\":\"Clave2026xyz\"}";
    private static final String CUERPO_CLAVE = "{\"claveActual\":\"Inicial2026\",\"claveNueva\":\"Nueva2026xyz\"}";
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 12, 10, 0);

    @Autowired MockMvc mvc;

    @MockitoBean ServicioAutenticacion autenticacion;
    @MockitoBean ServicioRecuperacion recuperacion;
    @MockitoBean ServicioRegistro registro;
    @MockitoBean VerificadorGoogle google;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    private Usuario ana;

    @BeforeEach
    void preparar() {
        ana = usuario(7);
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
    }

    private static Usuario usuario(int id) {
        var u = new Usuario(new Rol("VENDEDOR", "Vendedor"), "Ana", "ana" + id + "@tienda.co", "hash");
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    /** Hace que el token valga y pertenezca a {@code dueno}. */
    private void sesionVigente(String token, Usuario dueno) {
        when(sesiones.validar(token)).thenReturn(Optional.of(
                new Sesion(dueno, "hash", AHORA, AHORA.plusMinutes(30), "origen", "dispositivo")));
    }

    private static String setCookie(MvcResult resultado) {
        List<String> cabeceras = resultado.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertEquals(1, cabeceras.size(), "debe haber exactamente un Set-Cookie");
        return cabeceras.get(0);
    }

    private static void esElBorradoDeLaCookie(String cookie) {
        assertTrue(cookie.startsWith("sgip_sesion=;"), cookie);
        assertTrue(cookie.contains("Max-Age=0"), cookie);
        assertTrue(cookie.contains("Path=/api"), cookie);
        assertTrue(cookie.contains("HttpOnly"), cookie);
        assertTrue(cookie.contains("SameSite=Strict"), cookie);
    }

    // ------------------------------------------------------------- el ingreso

    private void elIngresoDa(String token) {
        when(autenticacion.ingresar("ana@tienda.co", "Clave2026xyz", "127.0.0.1", null))
                .thenReturn(new ServicioAutenticacion.Ingreso(ana, token));
    }

    @Test
    void elIngresoEmiteLaCookieHttpOnlyStrictConRutaApiSinMaxAgeNiSecureYDevuelveElTokenEnElCuerpo()
            throws Exception {
        elIngresoDa("token-nuevo");

        MvcResult resultado = mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(CUERPO_LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-nuevo"))
                .andReturn();

        String cookie = setCookie(resultado);
        assertTrue(cookie.startsWith("sgip_sesion=token-nuevo;"), cookie);
        assertTrue(cookie.contains("HttpOnly"), cookie);
        assertTrue(cookie.contains("SameSite=Strict"), cookie);
        assertTrue(cookie.contains("Path=/api"), cookie);
        assertFalse(cookie.contains("Secure"), cookie);
        assertFalse(cookie.contains("Max-Age"), cookie);
        assertFalse(cookie.contains("Expires"), cookie);
    }

    @Test
    void ingresarConLaCookieDeOtroUsuarioVivaDaLoMismoQueSinCookie() throws Exception {
        elIngresoDa("token-nuevo");
        sesionVigente("token-de-bruno", usuario(9));

        MvcResult sinCookie = mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(CUERPO_LOGIN))
                .andReturn();
        MvcResult conCookie = mvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(CUERPO_LOGIN)
                        .cookie(new Cookie("sgip_sesion", "token-de-bruno")))
                .andReturn();

        assertEquals(200, conCookie.getResponse().getStatus());
        assertEquals(sinCookie.getResponse().getContentAsString(), conCookie.getResponse().getContentAsString());
        // El ingreso reemplaza la cookie ajena por la propia, y nada se pregunta por la sesión de la cookie vieja.
        assertTrue(setCookie(conCookie).startsWith("sgip_sesion=token-nuevo;"));
        verify(sesiones, never()).validar("token-de-bruno");
    }

    // ------------------------------------------------------------- la salida

    @Test
    void salirEsPublicoSinCredencialesResponde204YBorraLaCookie() throws Exception {
        MvcResult resultado = mvc.perform(post(LOGOUT)).andExpect(status().isNoContent()).andReturn();

        esElBorradoDeLaCookie(setCookie(resultado));
        verify(sesiones, never()).cerrar(anyString());
    }

    @Test
    void salirConElBearerCierraEsaSesionYBorraLaCookie() throws Exception {
        sesionVigente("token-bearer", ana);

        MvcResult resultado = mvc.perform(post(LOGOUT).header("Authorization", "Bearer token-bearer"))
                .andExpect(status().isNoContent()).andReturn();

        verify(sesiones).cerrar("token-bearer");
        esElBorradoDeLaCookie(setCookie(resultado));
    }

    @Test
    void salirConLaCookieYLaCabeceraDeSuDuenoCierraLaSesionYBorraLaCookie() throws Exception {
        sesionVigente("token-cookie", ana);

        MvcResult resultado = mvc.perform(post(LOGOUT).cookie(new Cookie("sgip_sesion", "token-cookie"))
                        .header("X-SGIP-Usuario", "7"))
                .andExpect(status().isNoContent()).andReturn();

        verify(sesiones).cerrar("token-cookie");
        esElBorradoDeLaCookie(setCookie(resultado));
    }

    @Test
    void salirConLaCookieSinLaCabeceraResponde204BorraLaCookieYNoCierraLaSesionAjena() throws Exception {
        sesionVigente("token-cookie", ana);

        MvcResult resultado = mvc.perform(post(LOGOUT).cookie(new Cookie("sgip_sesion", "token-cookie")))
                .andExpect(status().isNoContent()).andReturn();

        esElBorradoDeLaCookie(setCookie(resultado));
        verify(sesiones, never()).cerrar(anyString());
    }

    @Test
    void salirConLaCookieDeOtroUsuarioResponde204BorraLaCookieYNoCierraSuSesion() throws Exception {
        sesionVigente("token-de-bruno", usuario(9));

        MvcResult resultado = mvc.perform(post(LOGOUT).cookie(new Cookie("sgip_sesion", "token-de-bruno"))
                        .header("X-SGIP-Usuario", "7"))
                .andExpect(status().isNoContent()).andReturn();

        esElBorradoDeLaCookie(setCookie(resultado));
        verify(sesiones, never()).cerrar(anyString());
    }

    @Test
    void salirConUnBearerCaducadoYUnaCookieValidaNoCierraLaDeLaCookie() throws Exception {
        sesionVigente("token-cookie", ana);

        MvcResult resultado = mvc.perform(post(LOGOUT).header("Authorization", "Bearer token-caducado")
                        .cookie(new Cookie("sgip_sesion", "token-cookie")).header("X-SGIP-Usuario", "7"))
                .andExpect(status().isNoContent()).andReturn();

        esElBorradoDeLaCookie(setCookie(resultado));
        verify(sesiones, never()).cerrar(anyString());
    }

    // ------------------------------------------ lo que rechaza la cadena
    // Lo que acepta se prueba con cambiar la clave, más abajo: es una ruta protegida de este corte del contexto.

    @Test
    void unaRutaProtegidaConLaCookieSinLaCabeceraDa401() throws Exception {
        sesionVigente("token-cookie", ana);

        mvc.perform(get("/api/v1/inexistente").cookie(new Cookie("sgip_sesion", "token-cookie")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unaRutaProtegidaConLaCookieYLaCabeceraDeOtroUsuarioDa401() throws Exception {
        sesionVigente("token-cookie", ana);

        mvc.perform(get("/api/v1/inexistente").cookie(new Cookie("sgip_sesion", "token-cookie"))
                        .header("X-SGIP-Usuario", "9"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unBearerCaducadoDa401AunqueLaCookieSeaValidaYTraigaLaCabecera() throws Exception {
        sesionVigente("token-cookie", ana);

        mvc.perform(get("/api/v1/inexistente").header("Authorization", "Bearer token-caducado")
                        .cookie(new Cookie("sgip_sesion", "token-cookie")).header("X-SGIP-Usuario", "7"))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------- cambiar la clave

    @Test
    void cambiarLaClaveConLaCookieConservaEsaSesion() throws Exception {
        sesionVigente("token-cookie", ana);

        mvc.perform(post(CLAVE).contentType(MediaType.APPLICATION_JSON).content(CUERPO_CLAVE)
                        .cookie(new Cookie("sgip_sesion", "token-cookie")).header("X-SGIP-Usuario", "7"))
                .andExpect(status().isNoContent());

        verify(autenticacion).cambiarClave(7, "Inicial2026", "Nueva2026xyz", "127.0.0.1", "token-cookie");
    }

    @Test
    void cambiarLaClaveConElBearerConservaEsaSesion() throws Exception {
        sesionVigente("token-bearer", ana);

        mvc.perform(post(CLAVE).contentType(MediaType.APPLICATION_JSON).content(CUERPO_CLAVE)
                        .header("Authorization", "Bearer token-bearer"))
                .andExpect(status().isNoContent());

        verify(autenticacion).cambiarClave(7, "Inicial2026", "Nueva2026xyz", "127.0.0.1", "token-bearer");
    }

    @Test
    void cambiarLaClaveConLaCookieSinLaCabeceraDa401YNoLlegaAlServicio() throws Exception {
        sesionVigente("token-cookie", ana);

        mvc.perform(post(CLAVE).contentType(MediaType.APPLICATION_JSON).content(CUERPO_CLAVE)
                        .cookie(new Cookie("sgip_sesion", "token-cookie")))
                .andExpect(status().isUnauthorized());

        verify(autenticacion, never()).cambiarClave(any(), anyString(), anyString(), anyString(), any());
    }

    /** Con la propiedad en true (el servidor con HTTPS) la cookie del ingreso y la del borrado llevan Secure. */
    @Nested
    @TestPropertySource(properties = "sgip.sesion.cookie-segura=true")
    class ConLaPropiedadSegura {

        @Autowired MockMvc mvcSeguro;

        @Test
        void laCookieDelIngresoLlevaSecure() throws Exception {
            elIngresoDa("token-nuevo");

            MvcResult resultado = mvcSeguro.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                    .content(CUERPO_LOGIN)).andReturn();

            assertTrue(setCookie(resultado).contains("Secure"), setCookie(resultado));
        }

        @Test
        void laCookieDeBorradoDeSalirLlevaSecure() throws Exception {
            MvcResult resultado = mvcSeguro.perform(post(LOGOUT)).andReturn();

            assertTrue(setCookie(resultado).contains("Secure"), setCookie(resultado));
        }
    }
}

package co.com.bspstore.sgip.config;

import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Sesion;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Seguridad;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Qué cuentas conservan su sesión abierta (ADR-0028).
 *
 * El bloqueo por intentos fallidos solo impide entrar de nuevo: quien ya
 * entró sigue dentro. Si lo expulsara, cualquiera que conozca un correo
 * podría sacar a su dueño de la sesión equivocándose cinco veces. Desactivar
 * la cuenta sí la corta, porque es una decisión de la empresa y no un efecto
 * de los errores de quien teclea.
 */
@ExtendWith(MockitoExtension.class)
class FiltroSesionTest {

    private static final String TOKEN = "token-de-prueba";
    private static final int ID_USUARIO = 7;
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 5, 15, 0);

    @Mock ServicioSesion sesiones;
    @Mock FilterChain cadena;

    private Usuario usuario;

    @BeforeEach
    void preparar() {
        usuario = new Usuario(new Rol("ADMINISTRADOR", "Administrador"), "Ana",
                "ana@tienda.co", Seguridad.derivar("SgipDev2026"));
        ReflectionTestUtils.setField(usuario, "id", ID_USUARIO);
        // Indulgente: varias pruebas de la cookie dejan ese token sin consultar a propósito.
        lenient().when(sesiones.validar(TOKEN)).thenAnswer(i -> Optional.of(
                new Sesion(usuario, "hash", AHORA, AHORA.plusMinutes(30), "origen", "dispositivo")));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private void pasarPeticionConToken() throws Exception {
        var peticion = new MockHttpServletRequest("GET", "/api/v1/productos");
        peticion.addHeader("Authorization", "Bearer " + TOKEN);
        var respuesta = new MockHttpServletResponse();
        new FiltroSesion(sesiones).doFilter(peticion, respuesta, cadena);
        verify(cadena).doFilter(peticion, respuesta);
    }

    @Test
    void unaCuentaActivaQuedaAutenticada() throws Exception {
        pasarPeticionConToken();

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void unaCuentaBloqueadaConLaSesionAbiertaSigueDentro() throws Exception {
        usuario.registrarIntentoFallido(1, AHORA);

        pasarPeticionConToken();

        assertNotNull(SecurityContextHolder.getContext().getAuthentication(),
                "el bloqueo solo impide entrar de nuevo; no expulsa a quien ya entró");
    }

    @Test
    void unaCuentaDesactivadaPierdeLaSesion() throws Exception {
        usuario.desactivar();

        pasarPeticionConToken();

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    // ------------------------------------------------- la cookie de sesión

    private MockHttpServletRequest peticionPorCookie(String token, String usuarioHeader) {
        var peticion = new MockHttpServletRequest("GET", "/api/v1/productos");
        peticion.setCookies(new Cookie("sgip_sesion", token));
        if (usuarioHeader != null) {
            peticion.addHeader("X-SGIP-Usuario", usuarioHeader);
        }
        return peticion;
    }

    private void pasar(MockHttpServletRequest peticion) throws Exception {
        var respuesta = new MockHttpServletResponse();
        new FiltroSesion(sesiones).doFilter(peticion, respuesta, cadena);
        verify(cadena).doFilter(peticion, respuesta);
    }

    @Test
    void laCookieConLaCabeceraDeSuDuenoAutenticaYDejaElTokenEnLaPeticion() throws Exception {
        var peticion = peticionPorCookie(TOKEN, "7");

        pasar(peticion);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(TOKEN, peticion.getAttribute("sgip.token"));
    }

    @Test
    void laCookieSinLaCabeceraDelUsuarioNoAutenticaNiConsultaLaBase() throws Exception {
        var peticion = peticionPorCookie(TOKEN, null);

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(peticion.getAttribute("sgip.token"));
        // Sin la cabecera ni se toca la base: una petición ajena no alarga la sesión de nadie.
        verifyNoInteractions(sesiones);
    }

    @Test
    void laCookieConLaCabeceraDeOtroUsuarioNoAutentica() throws Exception {
        var peticion = peticionPorCookie(TOKEN, "8");

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(peticion.getAttribute("sgip.token"));
    }

    @Test
    void unaCabeceraDeUsuarioQueNoEsUnNumeroNoAutentica() throws Exception {
        for (String basura : new String[] {"abc", "", " ", "7.0", "7,8", "+7", "-7"}) {
            SecurityContextHolder.clearContext();
            var peticion = peticionPorCookie(TOKEN, basura);

            var respuesta = new MockHttpServletResponse();
            new FiltroSesion(sesiones).doFilter(peticion, respuesta, cadena);

            assertNull(SecurityContextHolder.getContext().getAuthentication(), "cabecera: '" + basura + "'");
        }
    }

    @Test
    void laCookieVaciaNoAutentica() throws Exception {
        var peticion = peticionPorCookie("", "7");

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(sesiones);
    }

    @Test
    void elBearerValidoAutenticaSinLaCabeceraDelUsuarioYDejaElTokenEnLaPeticion() throws Exception {
        var peticion = new MockHttpServletRequest("GET", "/api/v1/productos");
        peticion.addHeader("Authorization", "Bearer " + TOKEN);

        pasar(peticion);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(TOKEN, peticion.getAttribute("sgip.token"));
    }

    @Test
    void unBearerCaducadoNoCaeALaCookieAunqueEsteSeaValidaYTraigaLaCabecera() throws Exception {
        var peticion = peticionPorCookie(TOKEN, "7");
        peticion.addHeader("Authorization", "Bearer token-caducado");

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(peticion.getAttribute("sgip.token"));
        verify(sesiones, never()).validar(TOKEN);
    }

    @Test
    void unBearerVacioTampocoCaeALaCookie() throws Exception {
        var peticion = peticionPorCookie(TOKEN, "7");
        peticion.addHeader("Authorization", "Bearer ");

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(sesiones, never()).validar(TOKEN);
    }

    @Test
    void unaAutorizacionQueNoEsBearerNoImpideUsarLaCookie() throws Exception {
        var peticion = peticionPorCookie(TOKEN, "7");
        peticion.addHeader("Authorization", "Basic YTpi");

        pasar(peticion);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void unaCuentaDesactivadaPierdeLaSesionTambienPorCookieYNoQuedaElToken() throws Exception {
        usuario.desactivar();
        var peticion = peticionPorCookie(TOKEN, "7");

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(peticion.getAttribute("sgip.token"));
    }

    @Test
    void unBearerSinCredencialTampocoCaeALaCookieConOSinElEspacioFinal() throws Exception {
        // Los contenedores recortan el espacio final de una cabecera: «Bearer » llega como «Bearer».
        for (String cabecera : new String[] {"Bearer", "Bearer ", "bearer", "BEARER   "}) {
            SecurityContextHolder.clearContext();
            var peticion = peticionPorCookie(TOKEN, "7");
            peticion.addHeader("Authorization", cabecera);

            var respuesta = new MockHttpServletResponse();
            new FiltroSesion(sesiones).doFilter(peticion, respuesta, cadena);

            assertNull(SecurityContextHolder.getContext().getAuthentication(), "cabecera: '" + cabecera + "'");
        }
        verify(sesiones, never()).validar(TOKEN);
    }

    @Test
    void elEsquemaBearerSeReconoceSinImportarLasMayusculasYUnoCaducadoNoCaeALaCookie() throws Exception {
        var peticion = peticionPorCookie(TOKEN, "7");
        peticion.addHeader("Authorization", "bearer token-caducado");

        pasar(peticion);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(sesiones, never()).validar(TOKEN);
    }

    @Test
    void elEsquemaBearerEnMinusculasConUnTokenValidoAutentica() throws Exception {
        var peticion = new MockHttpServletRequest("GET", "/api/v1/productos");
        peticion.addHeader("Authorization", "bearer " + TOKEN);

        pasar(peticion);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(TOKEN, peticion.getAttribute("sgip.token"));
    }
}

package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.RespuestaLogin;
import co.com.bspstore.sgip.api.dto.SolicitudCambioClave;
import co.com.bspstore.sgip.api.dto.SolicitudLogin;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.ClaveActualIncorrectaException;
import co.com.bspstore.sgip.logica.CredencialesInvalidasException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import co.com.bspstore.sgip.logica.google.VerificadorGoogle;
import co.com.bspstore.sgip.logica.registro.ServicioRegistro;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AutenticacionControladorTest {

    @Mock ServicioAutenticacion servicio;
    @Mock ServicioSesion sesiones;
    @Mock ServicioRecuperacion recuperacion;
    @Mock ServicioRegistro registro;
    @Mock VerificadorGoogle google;

    AutenticacionControlador controlador;
    MockHttpServletRequest peticion = new MockHttpServletRequest();
    MockHttpServletResponse respuestaHttp = new MockHttpServletResponse();

    @BeforeEach
    void preparar() {
        controlador = new AutenticacionControlador(servicio, sesiones, recuperacion, registro, google, false);
        peticion.setRemoteAddr("10.0.0.5");
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "VENDEDOR", 4, true);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void cambiaLaClaveDeQuienPideEnUnaSolaLlamadaDelServicioConElTokenDeLaSesionActual() {
        // El filtro deja aquí el token que resolvió, venga de la cookie o del Bearer.
        peticion.setAttribute("sgip.token", "token-actual");

        var respuesta = controlador.cambiarClave(
                new SolicitudCambioClave("Inicial2026", "Nueva2026xyz"), peticion);

        assertEquals(204, respuesta.getStatusCode().value());
        // El identificador sale de la sesión autenticada, no de la solicitud. El cierre de las
        // demás sesiones lo hace el servicio, en la misma transacción: el controlador no lo toca.
        verify(servicio).cambiarClave(7, "Inicial2026", "Nueva2026xyz", "10.0.0.5", "token-actual");
        verifyNoInteractions(sesiones);
    }

    @Test
    void sinElAtributoDelTokenFallaEnVezDeCambiarLaClaveSinConservarSesionYNoSeLeenCabeceraNiCookie() {
        peticion.addHeader("Authorization", "Bearer otro-token");
        peticion.setCookies(new jakarta.servlet.http.Cookie("sgip_sesion", "token-de-cookie"));

        assertThrows(IllegalStateException.class, () -> controlador.cambiarClave(
                new SolicitudCambioClave("Inicial2026", "Nueva2026xyz"), peticion));

        verifyNoInteractions(servicio);
    }

    @Test
    void siLaClaveActualEstaMalElErrorSubeSinTocarLasSesiones() {
        peticion.setAttribute("sgip.token", "token-actual");
        doThrow(new ClaveActualIncorrectaException()).when(servicio)
                .cambiarClave(7, "mala", "Nueva2026xyz", "10.0.0.5", "token-actual");

        assertThrows(ClaveActualIncorrectaException.class, () -> controlador.cambiarClave(
                new SolicitudCambioClave("mala", "Nueva2026xyz"), peticion));

        verifyNoInteractions(sesiones);
    }

    @Test
    void laSolicitudNoImprimeLasContrasenas() {
        String texto = new SolicitudCambioClave("Inicial2026", "Nueva2026xyz").toString();

        assertFalse(texto.contains("Inicial2026"));
        assertFalse(texto.contains("Nueva2026xyz"));
    }

    // ------------------------------------------------------------ el ingreso

    @Test
    void elIngresoEsUnaSolaLlamadaAlServicioConElOrigenYElDispositivoYNoAbreLaSesionAparte() {
        Usuario ana = new Usuario(new Rol("VENDEDOR", "Vendedor"), "Ana", "ana@tienda.co", "hash");
        peticion.addHeader("User-Agent", "Firefox/130");
        when(servicio.ingresar("ana@tienda.co", "Clave2026xyz", "10.0.0.5", "Firefox/130"))
                .thenReturn(new ServicioAutenticacion.Ingreso(ana, "token-nuevo"));

        RespuestaLogin respuesta = controlador.ingresar(new SolicitudLogin("ana@tienda.co", "Clave2026xyz"), peticion, respuestaHttp);

        assertEquals("token-nuevo", respuesta.token());
        assertEquals("ana@tienda.co", respuesta.correo());
        assertEquals("VENDEDOR", respuesta.rol());
        // Abrir la sesión en otra transacción es justo la carrera que esto cierra.
        verifyNoInteractions(sesiones);
    }

    @Test
    void siElIngresoFallaElErrorSubeSinTocarLasSesiones() {
        when(servicio.ingresar("ana@tienda.co", "mala", "10.0.0.5", null))
                .thenThrow(new CredencialesInvalidasException(15));

        assertThrows(CredencialesInvalidasException.class, () ->
                controlador.ingresar(new SolicitudLogin("ana@tienda.co", "mala"), peticion, respuestaHttp));

        verifyNoInteractions(sesiones);
    }

    @Test
    void elIngresoPoneLaCookieDeSesionYSigueDevolviendoElTokenEnElCuerpo() {
        Usuario ana = new Usuario(new Rol("VENDEDOR", "Vendedor"), "Ana", "ana@tienda.co", "hash");
        when(servicio.ingresar("ana@tienda.co", "Clave2026xyz", "10.0.0.5", null))
                .thenReturn(new ServicioAutenticacion.Ingreso(ana, "token-nuevo"));

        RespuestaLogin respuesta = controlador.ingresar(
                new SolicitudLogin("ana@tienda.co", "Clave2026xyz"), peticion, respuestaHttp);

        assertEquals("token-nuevo", respuesta.token());
        String cookie = respuestaHttp.getHeader("Set-Cookie");
        assertTrue(cookie.startsWith("sgip_sesion=token-nuevo;"), cookie);
    }

    @Test
    void siElIngresoFallaNoSePoneNingunaCookie() {
        when(servicio.ingresar("ana@tienda.co", "mala", "10.0.0.5", null))
                .thenThrow(new CredencialesInvalidasException(15));

        assertThrows(CredencialesInvalidasException.class, () ->
                controlador.ingresar(new SolicitudLogin("ana@tienda.co", "mala"), peticion, respuestaHttp));

        assertNull(respuestaHttp.getHeader("Set-Cookie"));
    }

    @Test
    void conLaPropiedadSeguraLaCookieDelIngresoLlevaSecure() {
        var seguro = new AutenticacionControlador(servicio, sesiones, recuperacion, registro, google, true);
        Usuario ana = new Usuario(new Rol("VENDEDOR", "Vendedor"), "Ana", "ana@tienda.co", "hash");
        when(servicio.ingresar("ana@tienda.co", "Clave2026xyz", "10.0.0.5", null))
                .thenReturn(new ServicioAutenticacion.Ingreso(ana, "token-nuevo"));

        seguro.ingresar(new SolicitudLogin("ana@tienda.co", "Clave2026xyz"), peticion, respuestaHttp);

        assertTrue(respuestaHttp.getHeader("Set-Cookie").contains("Secure"));
    }

    @Test
    void conLaPropiedadSeguraLaCookieDeLaEntradaConGoogleLlevaSecure() {
        var seguro = new AutenticacionControlador(servicio, sesiones, recuperacion, registro, google, true);
        Usuario ana = new Usuario(new Rol("ADMINISTRADOR", "Operación"), "Ana", "ana@gmail.com", "hash");
        var identidad = new co.com.bspstore.sgip.logica.google.IdentidadGoogle("ana@gmail.com", "Ana", "sub");
        when(google.verificar("cred")).thenReturn(identidad);
        when(servicio.ingresarConGoogle(identidad, "10.0.0.5", null))
                .thenReturn(new ServicioAutenticacion.Ingreso(ana, "token-nuevo"));

        seguro.ingresarConGoogle(new co.com.bspstore.sgip.api.dto.SolicitudIngresoGoogle("cred"), peticion,
                respuestaHttp);

        assertTrue(respuestaHttp.getHeader("Set-Cookie").contains("Secure"));
    }

    // ------------------------------------------------------------- la salida

    @Test
    void salirCierraLaSesionDelAtributoYBorraLaCookie() {
        peticion.setAttribute("sgip.token", "token-actual");

        var respuesta = controlador.salir(peticion, respuestaHttp);

        assertEquals(204, respuesta.getStatusCode().value());
        verify(sesiones).cerrar("token-actual");
        String cookie = respuestaHttp.getHeader("Set-Cookie");
        assertTrue(cookie.contains("Max-Age=0"), cookie);
    }

    @Test
    void salirSinAtributoNoCierraNadaPeroBorraLaCookieYResponde204() {
        peticion.addHeader("Authorization", "Bearer token-que-no-se-lee");
        peticion.setCookies(new jakarta.servlet.http.Cookie("sgip_sesion", "cookie-que-no-se-lee"));

        var respuesta = controlador.salir(peticion, respuestaHttp);

        assertEquals(204, respuesta.getStatusCode().value());
        verifyNoInteractions(sesiones);
        assertTrue(respuestaHttp.getHeader("Set-Cookie").contains("Max-Age=0"));
    }
}

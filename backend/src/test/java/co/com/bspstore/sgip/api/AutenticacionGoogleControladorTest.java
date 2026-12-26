package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.SolicitudIngresoGoogle;
import co.com.bspstore.sgip.api.dto.SolicitudRegistroGoogle;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.google.CorreoSinAutoridadGoogleException;
import co.com.bspstore.sgip.logica.google.CredencialGoogleInvalidaException;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.CuentaNoUsableGoogleException;
import co.com.bspstore.sgip.logica.google.IdentidadGoogle;
import co.com.bspstore.sgip.logica.google.SinCuentaGoogleException;
import co.com.bspstore.sgip.logica.google.VerificadorGoogle;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import co.com.bspstore.sgip.logica.registro.ServicioRegistro;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Sesion;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La entrada y el registro con Google vistos desde fuera, a través de la cadena de seguridad real: las tres rutas son
 * públicas, la credencial se verifica antes de llamar a la lógica, y cada rechazo llega con su {@code codigo} y sin
 * cookie. El verificador y la lógica van simulados: ninguna prueba llama a Google.
 */
@WebMvcTest(controllers = AutenticacionControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class AutenticacionGoogleControladorTest {

    private static final String CONFIGURACION = "/api/v1/auth/google";
    private static final String INGRESO = "/api/v1/auth/google/ingreso";
    private static final String REGISTRO = "/api/v1/auth/registro/google";
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 24, 10, 0);
    private static final IdentidadGoogle ANA = new IdentidadGoogle("ana@gmail.com", "Ana en Google", "sub-ana");

    private static final String TEXTO_CREDENCIAL = "No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.";
    private static final String TEXTO_NO_USABLE = "No pudimos iniciar sesión con esa cuenta de Google.";
    private static final String TEXTO_SIN_AUTORIDAD = "Usa una cuenta de Gmail o de Google Workspace.";
    private static final String TEXTO_CON_CLAVE =
            "Ese correo ya tiene una cuenta con contraseña. Entra con tu correo y tu contraseña.";
    private static final String TEXTO_SIN_CUENTA = "Aún no tienes un negocio creado con esta cuenta de Google.";

    @Autowired MockMvc mvc;

    @MockitoBean VerificadorGoogle google;
    @MockitoBean ServicioRegistro registro;
    @MockitoBean ServicioAutenticacion autenticacion;
    @MockitoBean ServicioRecuperacion recuperacion;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    private static Usuario admin(int id, String nombre, String correo) {
        var u = new Usuario(new Rol("ADMINISTRADOR", "Operación del negocio"), nombre, correo, "hash");
        u.asignarEmpresa(4);
        u.cambiarClave("hash");
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static ServicioAutenticacion.Ingreso ingresoDeAna() {
        return new ServicioAutenticacion.Ingreso(admin(7, "Ana Pérez", "ana@gmail.com"), "token-nuevo");
    }

    private static MockHttpServletRequestBuilder ingresar(String credencial) {
        return post(INGRESO).contentType(MediaType.APPLICATION_JSON)
                .content(credencial == null ? "{}" : "{\"credencial\":\"" + credencial + "\"}");
    }

    private static Map<String, String> datos() {
        Map<String, String> datos = new LinkedHashMap<>();
        datos.put("credencial", "cred-ana");
        datos.put("razonSocial", "Tienda Ana S.A.S.");
        datos.put("tipoDocumento", "NIT");
        datos.put("nit", "900.123.456");
        datos.put("ciudad", "Bucaramanga");
        datos.put("telefono", "3001234567");
        datos.put("nombre", "Ana Pérez");
        datos.put("terminosVersion", "2026-12-21");
        return datos;
    }

    private static MockHttpServletRequestBuilder registrar(Map<String, String> datos) {
        String json = datos.entrySet().stream()
                .map(e -> "\"" + e.getKey() + "\":" + (e.getValue() == null ? "null" : "\"" + e.getValue() + "\""))
                .collect(Collectors.joining(",", "{", "}"));
        return post(REGISTRO).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    // ---------------------------------------------------------------- la configuración pública

    @Test
    void sinIdDeClienteLaConfiguracionDiceNuloSinSesion() throws Exception {
        when(google.clienteId()).thenReturn(Optional.empty());

        mvc.perform(get(CONFIGURACION))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"clienteId\":null}", org.springframework.test.json.JsonCompareMode.STRICT))
                .andExpect(content().string("{\"clienteId\":null}"));
    }

    @Test
    void conIdDeClienteLaConfiguracionLoPublica() throws Exception {
        when(google.clienteId()).thenReturn(Optional.of("123-abc.apps.googleusercontent.com"));

        mvc.perform(get(CONFIGURACION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteId").value("123-abc.apps.googleusercontent.com"));
    }

    // ---------------------------------------------------------------- entrar con Google

    @Test
    void entrarConGoogleDevuelveLaSesionYLaCookie() throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(autenticacion.ingresarConGoogle(ANA, "203.0.113.7", "Chrome")).thenReturn(ingresoDeAna());

        String cookie = mvc.perform(ingresar("cred-ana").header(HttpHeaders.USER_AGENT, "Chrome")
                        .with(p -> {
                            p.setRemoteAddr("203.0.113.7");
                            return p;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("token-nuevo"))
                .andExpect(jsonPath("$.usuarioId").value(7))
                .andExpect(jsonPath("$.correo").value("ana@gmail.com"))
                .andExpect(jsonPath("$.rol").value("ADMINISTRADOR"))
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertTrue(cookie.startsWith("sgip_sesion=token-nuevo;"), cookie);
        assertTrue(cookie.contains("HttpOnly"), cookie);
    }

    static Stream<Arguments> rechazosDelVerificador() {
        return Stream.of(
                arguments(new CredencialGoogleInvalidaException(), "CREDENCIAL_GOOGLE", TEXTO_CREDENCIAL),
                arguments(new CorreoSinAutoridadGoogleException(), "SIN_AUTORIDAD_GOOGLE", TEXTO_SIN_AUTORIDAD));
    }

    /** Credencial adulterada, ajena o vencida: 401, sin llegar a la lógica y sin cookie. */
    @ParameterizedTest(name = "{1}")
    @MethodSource("rechazosDelVerificador")
    void siElVerificadorRechazaEs401SinLlamarALaLogicaYSinCookie(RuntimeException causa, String codigo,
                                                                 String texto) throws Exception {
        when(google.verificar("cred-mala")).thenThrow(causa);

        List<String> cookies = mvc.perform(ingresar("cred-mala"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.detail").value(texto))
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE);

        assertEquals(List.of(), cookies);
        verifyNoInteractions(autenticacion, registro);
    }

    @ParameterizedTest(name = "{1}")
    @MethodSource("rechazosDelVerificador")
    void siElVerificadorRechazaElRegistroEs401SinLlamarALaLogica(RuntimeException causa, String codigo,
                                                                String texto) throws Exception {
        when(google.verificar("cred-ana")).thenThrow(causa);

        List<String> cookies = mvc.perform(registrar(datos()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value(codigo))
                .andExpect(jsonPath("$.detail").value(texto))
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE);

        assertEquals(List.of(), cookies);
        verifyNoInteractions(autenticacion, registro);
    }

    @Test
    void unaCuentaVinculadaQueNoSePuedeUsarEs401SinCookie() throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(autenticacion.ingresarConGoogle(eq(ANA), any(), any())).thenThrow(new CuentaNoUsableGoogleException());

        List<String> cookies = mvc.perform(ingresar("cred-ana"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("CUENTA_NO_USABLE"))
                .andExpect(jsonPath("$.detail").value(TEXTO_NO_USABLE))
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE);

        assertEquals(List.of(), cookies);
    }

    @Test
    void sinCuentaEs404ConElCorreoYElNombre() throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(autenticacion.ingresarConGoogle(eq(ANA), any(), any()))
                .thenThrow(new SinCuentaGoogleException("ana@gmail.com", "Ana en Google"));

        mvc.perform(ingresar("cred-ana"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.codigo").value("SIN_CUENTA"))
                .andExpect(jsonPath("$.correo").value("ana@gmail.com"))
                .andExpect(jsonPath("$.nombre").value("Ana en Google"))
                .andExpect(jsonPath("$.detail").value(TEXTO_SIN_CUENTA));
    }

    /** Toma anticipada: hay una cuenta con clave para ese correo y llega Google con otro sub. */
    @Test
    void unCorreoConCuentaDeClaveEs409YNoAbreSesion() throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(autenticacion.ingresarConGoogle(eq(ANA), any(), any())).thenThrow(new CuentaConClaveException());

        List<String> cookies = mvc.perform(ingresar("cred-ana"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CUENTA_CON_CLAVE"))
                .andExpect(jsonPath("$.detail").value(TEXTO_CON_CLAVE))
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE);

        assertEquals(List.of(), cookies);
    }

    @Test
    void unaCredencialEnBlancoODemasiadoLargaEs400SinVerificar() throws Exception {
        mvc.perform(ingresar(null)).andExpect(status().isBadRequest());
        mvc.perform(ingresar("  ")).andExpect(status().isBadRequest());
        mvc.perform(ingresar("a".repeat(4097))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(startsWith("credencial: ")));

        verifyNoInteractions(google, autenticacion);
    }

    // ---------------------------------------------------------------- registrarse con Google

    @Test
    void registrarseConGoogleDevuelve201ConLaSesionYLaCookie() throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(registro.registrarConGoogle(any(), eq(ANA), eq("203.0.113.7"), eq("Chrome")))
                .thenReturn(ingresoDeAna());

        String cookie = mvc.perform(registrar(datos()).header(HttpHeaders.USER_AGENT, "Chrome")
                        .with(p -> {
                            p.setRemoteAddr("203.0.113.7");
                            return p;
                        }))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("token-nuevo"))
                .andExpect(jsonPath("$.debeCambiarClave").value(false))
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertTrue(cookie.startsWith("sgip_sesion=token-nuevo;"), cookie);
        verify(registro).registrarConGoogle(new SolicitudRegistroGoogle("cred-ana", "Tienda Ana S.A.S.",
                TipoDocumentoEmpresa.NIT, "900.123.456", "Bucaramanga", "3001234567", "Ana Pérez", "2026-12-21"),
                ANA, "203.0.113.7", "Chrome");
    }

    @Test
    void registrarseConGoogleSinRazonSocialEs400SinVerificar() throws Exception {
        Map<String, String> datos = datos();
        datos.remove("razonSocial");

        mvc.perform(registrar(datos))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(startsWith("razonSocial: ")));

        verifyNoInteractions(google, registro);
    }

    @Test
    void registrarseConGoogleSinCredencialEs400() throws Exception {
        Map<String, String> datos = datos();
        datos.remove("credencial");

        mvc.perform(registrar(datos)).andExpect(status().isBadRequest());

        verifyNoInteractions(google, registro);
    }

    /** El correo y la clave no son del cuerpo: si llegan se ignoran, el correo sale del token. */
    @Test
    void registrarseConGoogleIgnoraElCorreoYLaClaveDelCuerpo() throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(registro.registrarConGoogle(any(), eq(ANA), any(), any())).thenReturn(ingresoDeAna());
        Map<String, String> datos = datos();
        datos.put("correo", "otra@persona.co");
        datos.put("clave", "Clave2026xyz");

        mvc.perform(registrar(datos)).andExpect(status().isCreated());

        verify(registro).registrarConGoogle(any(), eq(ANA), any(), any());
    }

    static Stream<Arguments> rechazosDelRegistro() {
        return Stream.of(
                arguments(new CuentaConClaveException(), 409, "CUENTA_CON_CLAVE"),
                arguments(new NitRepetidoException("Ya hay un negocio."), 409, null),
                arguments(new LimiteDeRegistroException(), 429, null));
    }

    @ParameterizedTest(name = "{1} {2}")
    @MethodSource("rechazosDelRegistro")
    void cadaRechazoDelRegistroConGoogleLlegaSinCookie(RuntimeException causa, int estado, String codigo)
            throws Exception {
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(registro.registrarConGoogle(any(), eq(ANA), any(), any())).thenThrow(causa);

        var resultado = mvc.perform(registrar(datos())).andExpect(status().is(estado));
        if (codigo != null) {
            resultado.andExpect(jsonPath("$.codigo").value(codigo));
        }

        assertEquals(List.of(), resultado.andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE));
    }

    // ---------------------------------------------------------------- las rutas

    @Test
    void lasRutasPublicasSonExactas() throws Exception {
        mvc.perform(post(CONFIGURACION)).andExpect(status().isUnauthorized());
        mvc.perform(get(INGRESO)).andExpect(status().isUnauthorized());
        mvc.perform(get(REGISTRO)).andExpect(status().isUnauthorized());
        for (String otra : List.of(INGRESO + "/", REGISTRO + "/", CONFIGURACION + "/otra")) {
            mvc.perform(post(otra).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(google, autenticacion, registro);
    }

    /** Bruno dejó su sesión, con el cambio de clave pendiente, en este navegador: no impide nada de Google. */
    @Test
    void laSesionDeAlguienConElCambioDeClavePendienteNoBloqueaLasTresRutas() throws Exception {
        var bruno = new Usuario(new Rol("ADMINISTRADOR", "Operación del negocio"), "Bruno", "bruno@otra.co", "hash");
        bruno.asignarEmpresa(4);
        ReflectionTestUtils.setField(bruno, "id", 9);
        assertTrue(bruno.isCambioClaveRequerido());
        when(sesiones.validar("token-de-bruno")).thenReturn(Optional.of(
                new Sesion(bruno, "hash", AHORA, AHORA.plusMinutes(30), "origen", "dispositivo")));
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
        when(google.clienteId()).thenReturn(Optional.empty());
        when(google.verificar("cred-ana")).thenReturn(ANA);
        when(autenticacion.ingresarConGoogle(eq(ANA), any(), any())).thenReturn(ingresoDeAna());
        when(registro.registrarConGoogle(any(), eq(ANA), any(), any())).thenReturn(ingresoDeAna());
        Cookie cookie = new Cookie("sgip_sesion", "token-de-bruno");

        mvc.perform(get(CONFIGURACION).cookie(cookie).header("X-SGIP-Usuario", "9")).andExpect(status().isOk());
        mvc.perform(ingresar("cred-ana").cookie(cookie).header("X-SGIP-Usuario", "9")).andExpect(status().isOk());
        mvc.perform(registrar(datos()).cookie(cookie).header("X-SGIP-Usuario", "9"))
                .andExpect(status().isCreated());
    }

    @Test
    void laSolicitudDeIngresoNoImprimeLaCredencial() {
        assertFalse(new SolicitudIngresoGoogle("credencial-secreta").toString().contains("credencial-secreta"));
    }
}

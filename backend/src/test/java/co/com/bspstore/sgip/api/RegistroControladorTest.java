package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.DocumentoEmpresaInvalidoException;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.TerminosDesactualizadosException;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import co.com.bspstore.sgip.logica.google.VerificadorGoogle;
import co.com.bspstore.sgip.logica.registro.ServicioRegistro;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Sesion;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * El registro propio visto desde fuera (§5.1 y §5.4 del diseño), a través de la cadena de seguridad real: qué se
 * acepta, qué error da cada rechazo y que una sesión vieja en el navegador no lo impide. La lógica va simulada.
 */
@WebMvcTest(controllers = AutenticacionControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class RegistroControladorTest {

    private static final String RUTA = "/api/v1/auth/registro";
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Autowired MockMvc mvc;

    @MockitoBean ServicioRegistro registro;
    @MockitoBean VerificadorGoogle google;
    @MockitoBean ServicioAutenticacion autenticacion;
    @MockitoBean ServicioRecuperacion recuperacion;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    @BeforeEach
    void elRegistroAbreLaSesionDeAna() {
        Usuario ana = usuario(7, "Ana Pérez", "ana@tienda.co");
        ana.cambiarClave("hash");
        when(registro.registrar(any(), any(), any()))
                .thenReturn(new ServicioAutenticacion.Ingreso(ana, "token-nuevo"));
    }

    private static Usuario usuario(int id, String nombre, String correo) {
        var u = new Usuario(new Rol("ADMINISTRADOR", "Operación del negocio"), nombre, correo, "hash");
        u.asignarEmpresa(4);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static Map<String, String> datos() {
        Map<String, String> datos = new LinkedHashMap<>();
        datos.put("razonSocial", "Tienda Ana S.A.S.");
        datos.put("tipoDocumento", "NIT");
        datos.put("nit", "900.123.456");
        datos.put("ciudad", "Bucaramanga");
        datos.put("telefono", "3001234567");
        datos.put("nombre", "Ana Pérez");
        datos.put("correo", "ana@tienda.co");
        datos.put("clave", "Clave2026xyz");
        datos.put("terminosVersion", "2026-12-21");
        return datos;
    }

    private static String json(Map<String, String> datos) {
        return datos.entrySet().stream()
                .map(e -> "\"" + e.getKey() + "\":"
                        + (e.getValue() == null ? "null" : "\"" + e.getValue() + "\""))
                .collect(Collectors.joining(",", "{", "}"));
    }

    private static MockHttpServletRequestBuilder registrar(Map<String, String> datos) {
        return post(RUTA).contentType(MediaType.APPLICATION_JSON).content(json(datos));
    }

    private static MockHttpServletRequestBuilder registrarCon(String campo, String valor) {
        Map<String, String> datos = datos();
        datos.put(campo, valor);
        return registrar(datos);
    }

    // ---------------------------------------------------------------- lo que se acepta

    @Test
    void registrarDevuelve201ConLaSesionAbiertaYSinPedirCambioDeClave() throws Exception {
        String cookie = mvc.perform(registrar(datos()).header(HttpHeaders.USER_AGENT, "Chrome")
                        .with(p -> {
                            p.setRemoteAddr("203.0.113.7");
                            return p;
                        }))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("token-nuevo"))
                .andExpect(jsonPath("$.usuarioId").value(7))
                .andExpect(jsonPath("$.nombre").value("Ana Pérez"))
                .andExpect(jsonPath("$.correo").value("ana@tienda.co"))
                .andExpect(jsonPath("$.rol").value("ADMINISTRADOR"))
                .andExpect(jsonPath("$.debeCambiarClave").value(false))
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertTrue(cookie.startsWith("sgip_sesion=token-nuevo;"), cookie);
        assertTrue(cookie.contains("HttpOnly"), cookie);
        assertTrue(cookie.contains("SameSite=Strict"), cookie);
        verify(registro).registrar(new SolicitudRegistro("Tienda Ana S.A.S.", TipoDocumentoEmpresa.NIT,
                "900.123.456", "Bucaramanga", "3001234567", "Ana Pérez", "ana@tienda.co", "Clave2026xyz",
                "2026-12-21"), "203.0.113.7", "Chrome");
    }

    @Test
    void unCorreoConEspaciosAlrededorYMayusculasSeAcepta() throws Exception {
        mvc.perform(registrarCon("correo", " Ana@Tienda.CO ")).andExpect(status().isCreated());
    }

    @Test
    void laCiudadYElTelefonoSonOpcionales() throws Exception {
        Map<String, String> datos = datos();
        datos.remove("ciudad");
        datos.put("telefono", "");

        mvc.perform(registrar(datos)).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 100})
    void losLargosLimiteDeLaClaveSeAceptan(int largo) throws Exception {
        mvc.perform(registrarCon("clave", "a".repeat(largo))).andExpect(status().isCreated());
    }

    /** Quien se registra no elige con qué plan, estado ni rol nace: esos campos no existen y se ignoran. */
    @Test
    void elPlanElEstadoYElRolQueLleguenSeIgnoran() throws Exception {
        Map<String, String> datos = datos();
        datos.put("plan", "PRO");
        datos.put("estado", "ACTIVA");
        datos.put("rol", "SUPER_ADMIN");

        mvc.perform(registrar(datos)).andExpect(status().isCreated());

        ArgumentCaptor<SolicitudRegistro> recibida = ArgumentCaptor.forClass(SolicitudRegistro.class);
        verify(registro).registrar(recibida.capture(), eq("127.0.0.1"), any());
        assertEquals(new SolicitudRegistro("Tienda Ana S.A.S.", TipoDocumentoEmpresa.NIT, "900.123.456",
                "Bucaramanga", "3001234567", "Ana Pérez", "ana@tienda.co", "Clave2026xyz", "2026-12-21"),
                recibida.getValue());
    }

    // ---------------------------------------------------------------- los datos mal escritos

    static Stream<Arguments> datosInvalidos() {
        return Stream.of(
                arguments("razonSocial", null), arguments("razonSocial", "   "),
                arguments("razonSocial", "a".repeat(161)),
                arguments("tipoDocumento", null),
                arguments("nit", null), arguments("nit", " "), arguments("nit", "9".repeat(41)),
                arguments("ciudad", "a".repeat(81)),
                arguments("telefono", "3".repeat(21)),
                arguments("nombre", null), arguments("nombre", "  "), arguments("nombre", "a".repeat(121)),
                arguments("correo", null), arguments("correo", ""), arguments("correo", "juan"),
                // Sin dominio completo: los rechazaría el CHECK de la base, y aquí se dicen antes.
                arguments("correo", "juan@gmail"), arguments("correo", "juan@gmail.c"),
                arguments("correo", "juan@gmail."), arguments("correo", "@gmail.com"),
                arguments("correo", "juan perez@gmail.com"),
                // Los que el ingreso no aceptaría: la cuenta nacería sin forma de volver a entrar.
                arguments("correo", "juan..perez@gmail.com"), arguments("correo", "juan.@gmail.com"),
                // Espacios duros y caracteres que no se ven, en cada parte del correo: nadie podría volver a escribirlo.
                arguments("correo", "\u00A0ana@tienda.co"), arguments("correo", "\uFEFFana@tienda.co"),
                arguments("correo", "an\u200Ba@tienda.co"), arguments("correo", "an\u202Ea@tienda.co"),
                arguments("correo", "ana@tien\u200Bda.co"), arguments("correo", "ana@tien\u00A0da.co"),
                arguments("correo", "ana@tienda.co\u00A0"), arguments("correo", "ana@tienda.co\u200B"),
                arguments("correo", "ana@tienda.co\u202E"), arguments("correo", "ana@tienda.co\uFEFF"),
                arguments("correo", "a".repeat(60) + "@" + "b".repeat(57) + ".com"),
                arguments("clave", null), arguments("clave", " ".repeat(10)),
                arguments("clave", "a".repeat(7)), arguments("clave", "a".repeat(101)),
                arguments("terminosVersion", null), arguments("terminosVersion", ""));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("datosInvalidos")
    void unDatoInvalidoDa400ConElNombreDelCampoYNoLlegaAlServicio(String campo, String valor) throws Exception {
        mvc.perform(registrarCon(campo, valor))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Datos inválidos"))
                .andExpect(jsonPath("$.detail").value(startsWith(campo + ": ")));

        verifyNoInteractions(registro);
    }

    /** Letras y marcas que Unicode no cuenta como invisibles, pero que en pantalla no se ven. */
    static Stream<String> correosConUnaLetraQueNoSeVe() {
        return Stream.of("\u034F", "\u115F", "\u1160", "\u3164", "\uFFA0", "\uFE00", "\uFE0F")
                .flatMap(x -> Stream.of("an" + x + "a@tienda.co", "ana@tien" + x + "da.co", "ana@tienda.co" + x));
    }

    @ParameterizedTest
    @MethodSource("correosConUnaLetraQueNoSeVe")
    void unCorreoConUnaLetraQueNoSeVeDa400EnCualquierParte(String correo) throws Exception {
        mvc.perform(registrarCon("correo", correo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(startsWith("correo: ")));

        verifyNoInteractions(registro);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void unCorreoEnBlancoDaSoloElMensajeDeObligatorio(String correo) throws Exception {
        mvc.perform(registrarCon("correo", correo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("correo: El correo es obligatorio"));
    }

    @Test
    void sinLaVersionDeLosTerminosDa400() throws Exception {
        Map<String, String> datos = datos();
        datos.remove("terminosVersion");

        mvc.perform(registrar(datos)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("terminosVersion: ")));
    }

    @Test
    void unTipoDeDocumentoQueNoExisteDa400() throws Exception {
        mvc.perform(registrarCon("tipoDocumento", "PASAPORTE")).andExpect(status().isBadRequest());

        verifyNoInteractions(registro);
    }

    // ---------------------------------------------------------------- lo que rechaza la lógica

    static Stream<Arguments> rechazos() {
        return Stream.of(
                arguments(new DocumentoEmpresaInvalidoException(), 400, "urn:sgip:empresa:documento-invalido",
                        "Documento de la empresa inválido", DocumentoEmpresaInvalidoException.MENSAJE),
                arguments(new TerminosDesactualizadosException(), 400, "urn:sgip:registro:terminos",
                        "Términos desactualizados", "Los términos cambiaron. Recarga la página y léelos de nuevo."),
                arguments(new CorreoRepetidoException("Ese correo ya tiene una cuenta."), 409,
                        "urn:sgip:correo-repetido", "Dato ya registrado", "Ese correo ya tiene una cuenta."),
                arguments(new NitRepetidoException("Ya hay un negocio."), 409, "urn:sgip:nit-repetido",
                        "Dato ya registrado", "Ya hay un negocio."),
                arguments(new LimiteDeRegistroException(), 429, "urn:sgip:registro:limite", "Demasiados intentos",
                        "Hiciste muchos intentos de registro. Espera una hora y vuelve a intentarlo."));
    }

    @ParameterizedTest(name = "{2}")
    @MethodSource("rechazos")
    void cadaRechazoLlegaConSuTipoYSuTextoYSinCookie(RuntimeException causa, int estado, String tipo,
                                                       String titulo, String detalle) throws Exception {
        when(registro.registrar(any(), any(), any())).thenThrow(causa);

        List<String> cookies = mvc.perform(registrar(datos()))
                .andExpect(status().is(estado))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(tipo))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.detail").value(detalle))
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE);

        assertEquals(List.of(), cookies);
    }

    // ---------------------------------------------------------------- la ruta

    @Test
    void soloEsPublicoElPostALaRutaExacta() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        for (String otra : List.of(RUTA + "/", RUTA + "/otra", RUTA + "s")) {
            mvc.perform(post(otra).contentType(MediaType.APPLICATION_JSON).content(json(datos())))
                    .andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(registro);
    }

    // ---------------------------------------------------------------- con la sesión de otra persona

    /** Bruno dejó su sesión en este navegador; un cliente manda su cookie y la cabecera con que se autentica. */
    private MockHttpServletRequestBuilder registrarConLaSesionDe(Usuario bruno) {
        when(sesiones.validar("token-de-bruno")).thenReturn(Optional.of(
                new Sesion(bruno, "hash", AHORA, AHORA.plusMinutes(30), "origen", "dispositivo")));
        return registrar(datos()).cookie(new Cookie("sgip_sesion", "token-de-bruno"))
                .header("X-SGIP-Usuario", "9");
    }

    private static Usuario brunoConSuClave() {
        Usuario bruno = usuario(9, "Bruno", "bruno@otra.co");
        bruno.cambiarClave("hash");
        return bruno;
    }

    @Test
    void laSesionDeUnaEmpresaVencidaNoImpideRegistrarse() throws Exception {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.PRUEBA));
        when(plataforma.finDePruebaDe(4)).thenReturn(Optional.of(LocalDate.of(2020, 1, 1)));

        String cookie = mvc.perform(registrarConLaSesionDe(brunoConSuClave())).andExpect(status().isCreated())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertTrue(cookie.startsWith("sgip_sesion=token-nuevo;"), "la cookie nueva reemplaza la ajena: " + cookie);
    }

    @Test
    void laSesionDeUnaEmpresaDesactivadaNoImpideRegistrarse() throws Exception {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.DESACTIVADA));

        mvc.perform(registrarConLaSesionDe(brunoConSuClave())).andExpect(status().isCreated());
    }

    @Test
    void laSesionDeAlguienConElCambioDeClavePendienteNoImpideRegistrarse() throws Exception {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));

        mvc.perform(registrarConLaSesionDe(usuario(9, "Bruno", "bruno@otra.co"))).andExpect(status().isCreated());
    }
}

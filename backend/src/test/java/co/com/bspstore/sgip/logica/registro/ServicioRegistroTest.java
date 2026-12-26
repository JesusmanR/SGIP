package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.api.dto.SolicitudRegistroGoogle;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.DocumentoEmpresaInvalidoException;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.TerminosDesactualizadosException;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.IdentidadGoogle;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * El orden de una petición de registro (§5.3 del diseño): los datos, el tope, los repetidos y solo entonces el alta.
 * La transacción del alta la prueba {@link AltaConSesionTest}.
 */
@ExtendWith(MockitoExtension.class)
class ServicioRegistroTest {

    private static final String DIRECCION = "2001:db8:1:2:aaaa::1";
    private static final String ORIGEN = "2001:db8:1:2::/64";
    private static final String DISPOSITIVO = "Chrome";
    private static final String CLAVE = "Clave2026xyz";

    @Mock UsuarioRepositorio usuarios;
    @Mock RepositorioPlataforma plataforma;
    @Mock TopeDeRegistro tope;
    @Mock AltaConSesion alta;

    private ServicioRegistro servicio;
    private final ServicioAutenticacion.Ingreso ingreso = new ServicioAutenticacion.Ingreso(
            new Usuario(new Rol("ADMINISTRADOR", "Operación"), "Ana", "ana@tienda.co", "hash"), "token");

    @BeforeEach
    void preparar() {
        servicio = new ServicioRegistro(usuarios, plataforma, tope, alta);
        lenient().when(alta.crear(any(), any(), any(), any())).thenReturn(ingreso);
    }

    private static SolicitudRegistro solicitud(String nit, String correo, String ciudad, String telefono,
                                               String terminos) {
        return new SolicitudRegistro("Tienda Ana S.A.S.", TipoDocumentoEmpresa.NIT, nit, ciudad, telefono,
                "Ana Pérez", correo, CLAVE, terminos);
    }

    private static SolicitudRegistro valida() {
        return solicitud("900.123.456", " Ana@Tienda.CO ", "Bucaramanga", "3001234567", "2026-12-21");
    }

    private SolicitudRegistro loQueLlegaAlAlta() {
        ArgumentCaptor<SolicitudRegistro> enviada = ArgumentCaptor.forClass(SolicitudRegistro.class);
        verify(alta).crear(enviada.capture(), eq(DIRECCION), eq(DISPOSITIVO), isNull());
        return enviada.getValue();
    }

    @Test
    void unRegistroValidoDevuelveLaSesionAbierta() {
        assertSame(ingreso, servicio.registrar(valida(), DIRECCION, DISPOSITIVO));
    }

    @Test
    void primeroElTopeDespuesLosRepetidosYAlFinalElAlta() {
        servicio.registrar(valida(), DIRECCION, DISPOSITIVO);

        InOrder orden = inOrder(tope, usuarios, plataforma, alta);
        orden.verify(tope).exigir("ana@tienda.co", ORIGEN);
        orden.verify(usuarios).existsByCorreo("ana@tienda.co");
        orden.verify(plataforma).existeNit("900123456");
        orden.verify(alta).crear(any(), eq(DIRECCION), eq(DISPOSITIVO), isNull());
    }

    /**
     * El bloque /64 es solo para contar intentos (§5.3). La sesión y el ingreso guardan la dirección completa, como
     * en cualquier otro ingreso: es la que sirve para saber desde dónde se entró.
     */
    @Test
    void elTopeCuentaPorElBloqueYLaSesionGuardaLaDireccionCompleta() {
        servicio.registrar(valida(), DIRECCION, DISPOSITIVO);

        verify(tope).exigir("ana@tienda.co", ORIGEN);
        verify(alta).crear(any(), eq(DIRECCION), eq(DISPOSITIVO), isNull());
    }

    @Test
    void unDocumentoMalEscritoNoGastaIntento() {
        assertThrows(DocumentoEmpresaInvalidoException.class, () -> servicio.registrar(
                solicitud("900123456-1", "ana@tienda.co", null, null, "2026-12-21"), DIRECCION, DISPOSITIVO));

        verifyNoInteractions(tope);
    }

    @Test
    void unosTerminosViejosNoGastanIntento() {
        TerminosDesactualizadosException e = assertThrows(TerminosDesactualizadosException.class,
                () -> servicio.registrar(solicitud("900123456", "ana@tienda.co", null, null, "2026-01-01"),
                        DIRECCION, DISPOSITIVO));

        assertEquals("Los términos cambiaron. Recarga la página y léelos de nuevo.", e.getMessage());
        verifyNoInteractions(tope);
    }

    @Test
    void superadoElTopeNoConsultaNiEscribeNada() {
        doThrow(new LimiteDeRegistroException()).when(tope).exigir(any(), any());

        assertThrows(LimiteDeRegistroException.class,
                () -> servicio.registrar(valida(), DIRECCION, DISPOSITIVO));

        verifyNoInteractions(usuarios, plataforma, alta);
    }

    /** Quien reintenta tras perder la conexión ya tiene cuenta: debe leer «Inicia sesión», no que le usaron el NIT. */
    @Test
    void compruebaElCorreoAntesQueElDocumento() {
        when(usuarios.existsByCorreo("ana@tienda.co")).thenReturn(true);
        lenient().when(plataforma.existeNit("900123456")).thenReturn(true);

        CorreoRepetidoException e = assertThrows(CorreoRepetidoException.class,
                () -> servicio.registrar(valida(), DIRECCION, DISPOSITIVO));

        assertEquals("Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.", e.getMessage());
        verifyNoInteractions(alta);
    }

    @Test
    void documentoRepetido() {
        when(plataforma.existeNit("900123456")).thenReturn(true);

        NitRepetidoException e = assertThrows(NitRepetidoException.class,
                () -> servicio.registrar(valida(), DIRECCION, DISPOSITIVO));

        assertEquals("Ya hay un negocio registrado con ese número de documento.", e.getMessage());
        verifyNoInteractions(alta);
    }

    @Test
    void elCorreoLlegaEnMinusculasYSinEspacios() {
        servicio.registrar(valida(), DIRECCION, DISPOSITIVO);

        assertEquals("ana@tienda.co", loQueLlegaAlAlta().correo());
    }

    @Test
    void ciudadYTelefonoEnBlancoSonNulos() {
        servicio.registrar(solicitud("900123456", "ana@tienda.co", "   ", "", "2026-12-21"), DIRECCION, DISPOSITIVO);

        SolicitudRegistro enviada = loQueLlegaAlAlta();
        assertNull(enviada.ciudad());
        assertNull(enviada.telefono());
    }

    /** Si lo fuera, el tope no confirmaría su fila antes de contar y un repetido la desharía. */
    @Test
    void noEsTransaccional() throws NoSuchMethodException {
        assertNull(ServicioRegistro.class.getAnnotation(Transactional.class));
        assertNull(ServicioRegistro.class
                .getMethod("registrar", SolicitudRegistro.class, String.class, String.class)
                .getAnnotation(Transactional.class));
    }

    @Test
    void laSolicitudNoImprimeLaContrasena() {
        assertFalse(valida().toString().contains(CLAVE));
    }

    // ---------------------------------------------------------------- con Google

    private static final String SUB = "110169484474386276334";
    private static final IdentidadGoogle GOOGLE = new IdentidadGoogle("ana@gmail.com", "Ana en Google", SUB);

    private static SolicitudRegistroGoogle conGoogle(String nit, String terminos) {
        return new SolicitudRegistroGoogle("cred", " Tienda Ana S.A.S. ", TipoDocumentoEmpresa.NIT, nit, " ", "",
                " Ana Pérez ", terminos);
    }

    private static SolicitudRegistroGoogle conGoogle() {
        return conGoogle("900.123.456", "2026-12-21");
    }

    private SolicitudRegistro loQueLlegaAlAltaConGoogle() {
        ArgumentCaptor<SolicitudRegistro> enviada = ArgumentCaptor.forClass(SolicitudRegistro.class);
        verify(alta).crear(enviada.capture(), eq(DIRECCION), eq(DISPOSITIVO), eq(SUB));
        return enviada.getValue();
    }

    @Test
    void conGoogleElAltaRecibeElCorreoDelTokenLosDatosDelNegocioYElSub() {
        assertSame(ingreso, servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO));

        SolicitudRegistro enviada = loQueLlegaAlAltaConGoogle();
        assertEquals("ana@gmail.com", enviada.correo());
        assertEquals("Tienda Ana S.A.S.", enviada.razonSocial());
        assertEquals("900123456", enviada.nit());
        assertEquals("Ana Pérez", enviada.nombre());
        assertNull(enviada.ciudad());
        assertNull(enviada.telefono());
        assertEquals("2026-12-21", enviada.terminosVersion());
    }

    /** 32 bytes de SecureRandom en Base64 URL sin relleno: 43 caracteres, dentro del 8 a 100 de la clave. */
    @Test
    void conGoogleLaClaveEsAleatoriaYCambiaEnCadaRegistro() {
        servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO);
        servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO);

        ArgumentCaptor<SolicitudRegistro> enviadas = ArgumentCaptor.forClass(SolicitudRegistro.class);
        verify(alta, org.mockito.Mockito.times(2)).crear(enviadas.capture(), any(), any(), eq(SUB));
        String primera = enviadas.getAllValues().get(0).clave();
        String segunda = enviadas.getAllValues().get(1).clave();
        assertEquals(43, primera.length());
        assertTrue(primera.matches("[A-Za-z0-9_-]{43}"), primera);
        assertNotEquals(primera, segunda);
    }

    @Test
    void conGoogleElOrdenEsElMismo() {
        servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO);

        InOrder orden = inOrder(tope, usuarios, plataforma, alta);
        orden.verify(tope).exigir("ana@gmail.com", ORIGEN);
        orden.verify(usuarios).existsByCorreo("ana@gmail.com");
        orden.verify(plataforma).existeNit("900123456");
        orden.verify(alta).crear(any(), eq(DIRECCION), eq(DISPOSITIVO), eq(SUB));
    }

    @Test
    void conGoogleUnosTerminosViejosNoGastanIntento() {
        assertThrows(TerminosDesactualizadosException.class, () -> servicio.registrarConGoogle(
                conGoogle("900123456", "2026-01-01"), GOOGLE, DIRECCION, DISPOSITIVO));

        verifyNoInteractions(tope);
    }

    @Test
    void conGoogleSuperadoElTopeNoConsultaNada() {
        doThrow(new LimiteDeRegistroException()).when(tope).exigir(any(), any());

        assertThrows(LimiteDeRegistroException.class,
                () -> servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO));

        verifyNoInteractions(usuarios, plataforma, alta);
    }

    /** Toma anticipada: el correo de Google ya tiene una cuenta con clave y no se vincula. */
    @Test
    void conGoogleUnCorreoQueYaTieneCuentaEsCuentaConClave() {
        when(usuarios.existsByCorreo("ana@gmail.com")).thenReturn(true);
        lenient().when(plataforma.existeNit("900123456")).thenReturn(true);

        assertThrows(CuentaConClaveException.class,
                () -> servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO));

        verifyNoInteractions(alta);
    }

    /** Dos registros a la vez pasaron la comprobación: el núcleo del alta lo ve y la respuesta es la misma. */
    @Test
    void conGoogleElCorreoRepetidoQueVeElAltaTambienEsCuentaConClave() {
        when(alta.crear(any(), any(), any(), eq(SUB))).thenThrow(new CorreoRepetidoException("repetido"));

        assertThrows(CuentaConClaveException.class,
                () -> servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO));
    }

    @Test
    void conGoogleUnDocumentoRepetidoSigueSiendoDocumentoRepetido() {
        when(plataforma.existeNit("900123456")).thenReturn(true);

        assertThrows(NitRepetidoException.class,
                () -> servicio.registrarConGoogle(conGoogle(), GOOGLE, DIRECCION, DISPOSITIVO));
    }

    @Test
    void conGoogleTampocoEsTransaccional() throws NoSuchMethodException {
        assertNull(ServicioRegistro.class.getMethod("registrarConGoogle", SolicitudRegistroGoogle.class,
                IdentidadGoogle.class, String.class, String.class).getAnnotation(Transactional.class));
    }

    @Test
    void laSolicitudConGoogleNoImprimeLaCredencial() {
        assertFalse(new SolicitudRegistroGoogle("credencial-secreta", "T", TipoDocumentoEmpresa.NIT, "1", null,
                null, "Ana", "2026-12-21").toString().contains("credencial-secreta"));
    }
}

package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.DocumentoEmpresaInvalidoException;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.TerminosDesactualizadosException;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
        lenient().when(alta.crear(any(), any(), any())).thenReturn(ingreso);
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
        verify(alta).crear(enviada.capture(), eq(DIRECCION), eq(DISPOSITIVO));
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
        orden.verify(alta).crear(any(), eq(DIRECCION), eq(DISPOSITIVO));
    }

    /**
     * El bloque /64 es solo para contar intentos (§5.3). La sesión y el ingreso guardan la dirección completa, como
     * en cualquier otro ingreso: es la que sirve para saber desde dónde se entró.
     */
    @Test
    void elTopeCuentaPorElBloqueYLaSesionGuardaLaDireccionCompleta() {
        servicio.registrar(valida(), DIRECCION, DISPOSITIVO);

        verify(tope).exigir("ana@tienda.co", ORIGEN);
        verify(alta).crear(any(), eq(DIRECCION), eq(DISPOSITIVO));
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
}

package co.com.bspstore.sgip.logica.recuperacion;

import co.com.bspstore.sgip.api.dto.MensajeRecuperacion;
import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion;
import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion.CodigoVigente;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.ClaveNuevaInvalidaException;
import co.com.bspstore.sgip.logica.CodigoDeRecuperacionInvalidoException;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.correo.EnviadorDeCorreo;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Seguridad;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * La confirmación del código (§5.4 de la spec) sin base: el orden de los pasos, que toda rama gaste
 * exactamente un {@code Seguridad.verificar} (contra {@code HASH_FICTICIO} cuando no hay código que
 * comprobar) y los atributos de la transacción.
 *
 * El comportamiento contra la base real (el 400 que no revierte, las sesiones, la concurrencia) lo
 * fijan {@code ConfirmacionConBaseTest} y {@code ConfirmacionConcurrenteConBaseTest}.
 */
class ConfirmarServicioTest {

    private static final String CORREO = "ana@tienda.com";
    private static final String CODIGO = "483920";
    private static final String NUEVA = "ClaveNueva2026";
    private static final String ORIGEN = "10.0.0.5";
    private static final Integer USUARIO_ID = 7;
    private static final long CODIGO_ID = 31L;
    private static final Instant INSTANTE = Instant.parse("2026-11-26T15:00:00Z");

    private TareaDeRecuperacion tarea;
    private UsuarioRepositorio usuarios;
    private AuditoriaAccesoRepositorio auditoria;
    private RepositorioCodigosRecuperacion codigos;
    private ServicioSesion sesiones;
    private EnviadorDeCorreo enviador;
    private Usuario usuario;
    private ServicioRecuperacion servicio;
    private String hashDelCodigo;

    @BeforeEach
    void preparar() {
        tarea = mock(TareaDeRecuperacion.class);
        usuarios = mock(UsuarioRepositorio.class);
        auditoria = mock(AuditoriaAccesoRepositorio.class);
        codigos = mock(RepositorioCodigosRecuperacion.class);
        sesiones = mock(ServicioSesion.class);
        enviador = mock(EnviadorDeCorreo.class);
        usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(USUARIO_ID);
        when(usuario.getCorreo()).thenReturn(CORREO);
        when(usuario.isActivo()).thenReturn(true);
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        hashDelCodigo = Seguridad.derivar(CODIGO);
        when(codigos.bloquearVigente(eq(USUARIO_ID), any())).thenReturn(
                Optional.of(new CodigoVigente(CODIGO_ID, hashDelCodigo, 0)));
        when(codigos.contarFallosDeRecuperacion(eq(USUARIO_ID), any())).thenReturn(0);
        servicio = new ServicioRecuperacion(tarea, usuarios, auditoria, codigos, sesiones, enviador,
                Clock.fixed(INSTANTE, ZoneOffset.UTC));
    }

    private MockedStatic<Seguridad> espiarSeguridad() {
        return Mockito.mockStatic(Seguridad.class, Mockito.CALLS_REAL_METHODS);
    }

    private AuditoriaAcceso ultimaAuditoria() {
        ArgumentCaptor<AuditoriaAcceso> captor = ArgumentCaptor.forClass(AuditoriaAcceso.class);
        verify(auditoria, times(1)).save(captor.capture());
        return captor.getValue();
    }

    private void verificarRechazoSinEfectos() {
        verify(codigos, never()).sumarIntento(Mockito.anyLong());
        verify(codigos, never()).marcarUsado(Mockito.anyLong(), any());
        verify(usuario, never()).cambiarClave(any());
        verify(usuario, never()).desbloquear();
        verifyNoInteractions(sesiones, enviador);
        AuditoriaAcceso fila = ultimaAuditoria();
        assertThat(fila.getMotivo()).isEqualTo("RECUPERACION_CODIGO_INVALIDO");
        assertThat(fila.isExitoso()).isFalse();
        assertThat(fila.getCorreo()).isEqualTo(CORREO);
        assertThat(fila.getOrigen()).isEqualTo(ORIGEN);
    }

    // ------------------------------------------------------- una sola derivación

    @Test
    void sinUsuarioGastaUnaSolaVerificacionContraElHashFicticio() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.empty());

        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            seg.verify(() -> Seguridad.verificar(CODIGO, Seguridad.HASH_FICTICIO), times(1));
            seg.verify(() -> Seguridad.derivar(any()), never());
        }
        verify(codigos, never()).bloquearVigente(any(), any());
        verificarRechazoSinEfectos();
        assertThat(ultimaAuditoria().getOrigen()).isEqualTo(ORIGEN);
    }

    @Test
    void inactivoGastaUnaSolaVerificacionContraElHashFicticio() {
        when(usuario.isActivo()).thenReturn(false);

        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            seg.verify(() -> Seguridad.verificar(CODIGO, Seguridad.HASH_FICTICIO), times(1));
        }
        verificarRechazoSinEfectos();
    }

    @Test
    void sinCodigoVigenteGastaUnaSolaVerificacionContraElHashFicticio() {
        when(codigos.bloquearVigente(eq(USUARIO_ID), any())).thenReturn(Optional.empty());

        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            seg.verify(() -> Seguridad.verificar(CODIGO, Seguridad.HASH_FICTICIO), times(1));
        }
        verificarRechazoSinEfectos();
    }

    @Test
    void conCincoIntentosGastaUnaSolaVerificacionContraElHashFicticioYNoSumaOtro() {
        when(codigos.bloquearVigente(eq(USUARIO_ID), any())).thenReturn(
                Optional.of(new CodigoVigente(CODIGO_ID, hashDelCodigo, 5)));

        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            // Aunque el código sea el correcto: un código agotado no se compara con el suyo.
            seg.verify(() -> Seguridad.verificar(CODIGO, Seguridad.HASH_FICTICIO), times(1));
        }
        verificarRechazoSinEfectos();
    }

    @Test
    void conCuatroIntentosTodaviaSeComprueba() {
        when(codigos.bloquearVigente(eq(USUARIO_ID), any())).thenReturn(
                Optional.of(new CodigoVigente(CODIGO_ID, hashDelCodigo, 4)));

        servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN);

        verify(codigos).marcarUsado(eq(CODIGO_ID), any());
    }

    @Test
    void conDiezFallosGastaUnaSolaVerificacionContraElHashFicticio() {
        when(codigos.contarFallosDeRecuperacion(eq(USUARIO_ID), any())).thenReturn(10);

        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            seg.verify(() -> Seguridad.verificar(CODIGO, Seguridad.HASH_FICTICIO), times(1));
        }
        verificarRechazoSinEfectos();
    }

    @Test
    void conNueveFallosTodaviaSeComprueba() {
        when(codigos.contarFallosDeRecuperacion(eq(USUARIO_ID), any())).thenReturn(9);

        servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN);

        verify(codigos).marcarUsado(eq(CODIGO_ID), any());
    }

    @Test
    void unCodigoErradoGastaUnaSolaVerificacionContraElHashDelCodigoYSumaUnIntento() {
        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, "000000", NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            seg.verify(() -> Seguridad.verificar("000000", hashDelCodigo), times(1));
            seg.verify(() -> Seguridad.derivar(any()), never());
        }
        verify(codigos).sumarIntento(CODIGO_ID);
        verify(codigos, never()).marcarUsado(Mockito.anyLong(), any());
        verify(usuario, never()).cambiarClave(any());
        verifyNoInteractions(sesiones, enviador);
        AuditoriaAcceso fila = ultimaAuditoria();
        assertThat(fila.getMotivo()).isEqualTo("RECUPERACION_CODIGO_INVALIDO");
        assertThat(fila.isExitoso()).isFalse();
    }

    @Test
    void elCodigoCorrectoGastaUnaSolaVerificacionContraElHashDelCodigo() {
        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN);

            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
            seg.verify(() -> Seguridad.verificar(CODIGO, hashDelCodigo), times(1));
            // La contraseña nueva se deriva una sola vez: es el único otro cálculo caro.
            seg.verify(() -> Seguridad.derivar(NUEVA), times(1));
        }
    }

    @Test
    void unCodigoNuloSeTrataComoUnoErradoYTambienGastaUnaVerificacion() {
        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, null, NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            // Con un nulo, verificar devolvería sin calcular nada: se le pasa un texto vacío.
            seg.verify(() -> Seguridad.verificar(eq(""), anyString()), times(1));
            seg.verify(() -> Seguridad.verificar(any(), any()), times(1));
        }
    }

    // ------------------------------------------------------------ el camino feliz

    @Test
    void correctoMarcaUsadoCambiaDesbloqueaCierraYAvisa() {
        MensajeRecuperacion respuesta = servicio.confirmar(" Ana@Tienda.COM ", CODIGO, NUEVA, ORIGEN);

        assertThat(respuesta.mensaje()).isEqualTo("Listo. Ya puedes entrar con tu contraseña nueva.");
        verify(codigos).marcarUsado(eq(CODIGO_ID), eq(LocalDateTime.of(2026, 11, 26, 10, 0, 0)));
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(usuario).cambiarClave(hash.capture());
        assertThat(Seguridad.verificar(NUEVA, hash.getValue())).isTrue();
        verify(usuario).desbloquear();
        verify(sesiones).cerrarLasDe(USUARIO_ID);
        verify(codigos, never()).sumarIntento(Mockito.anyLong());
        AuditoriaAcceso fila = ultimaAuditoria();
        assertThat(fila.getMotivo()).isEqualTo("RECUPERACION_EXITOSA");
        assertThat(fila.isExitoso()).isTrue();
        assertThat(fila.getCorreo()).isEqualTo(CORREO);
        assertThat(fila.getOrigen()).isEqualTo(ORIGEN);
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(enviador).enviar(eq(CORREO), anyString(), texto.capture());
        assertThat(texto.getValue()).isEqualTo("Tu contraseña de SGIP se cambió el 26/11/2026 10:00. "
                + "Si no fuiste tú, avisa de inmediato al administrador de tu empresa.");
    }

    @Test
    void unFalloDelEnvioDelAvisoNoSePropaga() {
        Mockito.doThrow(new IllegalStateException("fallo con " + CORREO + " " + CODIGO))
                .when(enviador).enviar(anyString(), anyString(), anyString());

        MensajeRecuperacion respuesta = servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN);

        assertThat(respuesta.mensaje()).startsWith("Listo.");
    }

    // ------------------------------------------------------------ el orden y la clave

    @Test
    void laClaveCortaSeRechazaAntesDeBuscarNada() {
        for (String corta : new String[]{null, "", "1234567"}) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, corta, ORIGEN))
                    .isInstanceOf(ClaveNuevaInvalidaException.class)
                    .hasMessage("La contraseña nueva debe tener al menos 8 caracteres.");
        }
        verifyNoInteractions(usuarios, codigos, auditoria, sesiones, enviador);
    }

    @Test
    void unaClaveDeOchoCaracteresSirve() {
        servicio.confirmar(CORREO, CODIGO, "12345678", ORIGEN);

        verify(codigos).marcarUsado(eq(CODIGO_ID), any());
    }

    @Test
    void primeroSeLeeElUsuarioConSuFilaTomadaYDespuesSeTomaLaDelCodigo() {
        servicio.confirmar(CORREO, CODIGO, NUEVA, ORIGEN);

        // Una sola lectura del usuario, y es la que toma la fila: leerlo antes sin bloqueo dejaría
        // la foto vieja (cuenta recién desactivada, bloqueo recién puesto) para decidir.
        InOrder orden = inOrder(usuarios, codigos);
        orden.verify(usuarios).bloquearPorCorreo(CORREO);
        orden.verify(codigos).bloquearVigente(eq(USUARIO_ID), any());
        verify(usuarios, times(1)).bloquearPorCorreo(anyString());
    }

    @Test
    void laClaveDeMasDe128CaracteresSeRechazaAntesDeBuscarNada() {
        assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, "a".repeat(129), ORIGEN))
                .isInstanceOf(ClaveNuevaInvalidaException.class)
                .hasMessage("La contraseña nueva no puede pasar de 128 caracteres.");
        verifyNoInteractions(usuarios, codigos, auditoria, sesiones, enviador);
    }

    @Test
    void unaClaveDe128CaracteresSirve() {
        servicio.confirmar(CORREO, CODIGO, "a".repeat(128), ORIGEN);

        verify(codigos).marcarUsado(eq(CODIGO_ID), any());
    }

    @Test
    void unCodigoDeMasDeSeisCaracteresCuentaComoErradoSinOtraExcepcion() {
        try (MockedStatic<Seguridad> seg = espiarSeguridad()) {
            assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO + "1", NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);
            assertThatThrownBy(() -> servicio.confirmar(CORREO, "9".repeat(100_000), NUEVA, ORIGEN))
                    .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

            // Cada uno gasta una sola verificación contra el hash del código y suma un intento.
            seg.verify(() -> Seguridad.verificar(any(), eq(hashDelCodigo)), times(2));
            seg.verify(() -> Seguridad.verificar(any(), any()), times(2));
        }
        verify(codigos, times(2)).sumarIntento(CODIGO_ID);
        verify(codigos, never()).marcarUsado(Mockito.anyLong(), any());
        verify(usuario, never()).cambiarClave(any());
    }

    @Test
    void elCorreoSeNormalizaYUnoVacioSeRegistraComoVacio() {
        when(usuarios.bloquearPorCorreo("(vacío)")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.confirmar("   ", CODIGO, NUEVA, ORIGEN))
                .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);

        assertThat(ultimaAuditoria().getCorreo()).isEqualTo("(vacío)");
    }

    @Test
    void elOrigenSeRecortaConElMismoCriterioQueLaSolicitud() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.confirmar(CORREO, CODIGO, NUEVA, "x".repeat(100)))
                .isInstanceOf(CodigoDeRecuperacionInvalidoException.class);
        assertThat(ultimaAuditoria().getOrigen()).isEqualTo(ServicioRecuperacion.recortarOrigen("x".repeat(100)));
    }

    // -------------------------------------------------------------- la transacción

    @Test
    void laTransaccionVaEnLecturaConfirmadaYElRechazoNoLaRevierte() throws NoSuchMethodException {
        Method confirmar = ServicioRecuperacion.class.getMethod("confirmar", String.class, String.class,
                String.class, String.class);

        Transactional transaccional = confirmar.getAnnotation(Transactional.class);

        assertThat(transaccional).isNotNull();
        // Con el REPEATABLE READ de MySQL, la confirmación que espera su turno contaría los fallos de
        // una foto anterior a la espera y no vería el que la otra acaba de confirmar.
        assertThat(transaccional.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // Sin esto, el 400 revertiría la bitácora y el intento que lo causaron.
        assertThat(transaccional.noRollbackFor()).contains(CodigoDeRecuperacionInvalidoException.class);
    }

    @Test
    void elHashFicticioEsPublicoYTieneElFormatoDeUnResumenReal() {
        assertThat(Seguridad.HASH_FICTICIO).startsWith("pbkdf2$");
        assertThat(Seguridad.verificar("no-es-la-clave", Seguridad.HASH_FICTICIO)).isFalse();
    }
}

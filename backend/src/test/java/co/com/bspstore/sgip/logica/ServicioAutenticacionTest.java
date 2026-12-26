package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.CuentaNoUsableGoogleException;
import co.com.bspstore.sgip.logica.google.IdentidadGoogle;
import co.com.bspstore.sgip.logica.google.SinCuentaGoogleException;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Seguridad;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

@ExtendWith(MockitoExtension.class)
class ServicioAutenticacionTest {

    private static final String CORREO = "admin@bspstore.com.co";
    private static final String CLAVE = "SgipDev2026";
    private static final String TOKEN = "token-actual";

    @Mock UsuarioRepositorio usuarios;
    @Mock AuditoriaAccesoRepositorio auditoria;
    @Mock ServicioSesion sesiones;

    ServicioAutenticacion servicio;
    Usuario usuario;
    RelojAjustable reloj;

    /** Un reloj que la prueba adelanta a mano; un mock devolvería nulo en instant(). */
    private static final class RelojAjustable extends Clock {
        private Instant ahora = Instant.parse("2026-11-05T15:00:00Z");

        void adelantarMinutos(long minutos) {
            ahora = ahora.plusSeconds(minutos * 60);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zona) { return this; }
        @Override public Instant instant() { return ahora; }
    }

    private static final int MINUTOS_DE_BLOQUEO = 15;
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 5, 15, 0);

    @BeforeEach
    void preparar() {
        reloj = new RelojAjustable();
        servicio = new ServicioAutenticacion(usuarios, auditoria, sesiones, reloj, 5, new PoliticaDeBloqueo(MINUTOS_DE_BLOQUEO));
        Rol admin = new Rol("ADMINISTRADOR", "Administrador");
        usuario = new Usuario(admin, "Jesús Durán", CORREO, Seguridad.derivar(CLAVE));
    }

    @Test
    void autenticaConCredencialesCorrectasYLoAudita() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));

        assertSame(usuario, servicio.autenticar(CORREO, CLAVE, "prueba"));
        verify(auditoria).save(argThat(a -> a.isExitoso()));
    }

    @Test
    void normalizaElCorreoAntesDeBuscar() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));

        servicio.autenticar("  ADMIN@BSPstore.com.co ", CLAVE, "prueba");
        verify(usuarios).bloquearPorCorreo(CORREO);
    }

    @Test
    void rechazaUnCorreoInexistenteYRegistraElMotivo() {
        when(usuarios.bloquearPorCorreo(any())).thenReturn(Optional.empty());

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar("nadie@bspstore.com.co", CLAVE, "prueba"));
        verify(auditoria).save(argThat(a ->
                !a.isExitoso() && "USUARIO_INEXISTENTE".equals(a.getMotivo())));
    }

    @Test
    void unaClaveIncorrectaIncrementaLosIntentos() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        assertEquals(1, usuario.getIntentosFallidos());
        assertFalse(usuario.isBloqueado());
    }

    @Test
    void elQuintoIntentoFallidoBloqueaLaCuenta() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));

        for (int i = 0; i < 5; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        }
        assertTrue(usuario.isBloqueado());
    }

    @Test
    void unaCuentaBloqueadaRechazaInclusoLaClaveCorrecta() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        for (int i = 0; i < 5; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        }

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, CLAVE, "prueba"));
        verify(auditoria).save(argThat(a -> "CUENTA_BLOQUEADA".equals(a.getMotivo())));
    }

    @Test
    void unIngresoExitosoReiniciaLosIntentos() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        for (int i = 0; i < 2; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        }

        servicio.autenticar(CORREO, CLAVE, "prueba");
        assertEquals(0, usuario.getIntentosFallidos());
    }

    @Test
    void elMensajeNoRevelaLaCausaDelRechazo() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        when(usuarios.bloquearPorCorreo("nadie@bspstore.com.co")).thenReturn(Optional.empty());

        var porCorreo = assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar("nadie@bspstore.com.co", CLAVE, "prueba"));
        var porClave = assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));

        assertEquals(porCorreo.getMessage(), porClave.getMessage());
    }

    // ------------------------- el tiempo de respuesta no delata nada (I-1)

    /**
     * No se miden tiempos, que serían frágiles: se comprueba que cada rama
     * pasa por la verificación de la clave, que es lo que cuesta. Las ramas
     * sin cuenta que mirar la hacen contra un hash ficticio del mismo costo
     * (mismas iteraciones) que uno real.
     */
    private ServicioAutenticacion espiarServicio() {
        return spy(servicio);
    }

    private static String iteraciones(String hash) {
        return hash.split("[$]")[1];
    }

    @Test
    void conUnCorreoInexistenteTambienSeVerificaLaClave() {
        when(usuarios.bloquearPorCorreo(any())).thenReturn(Optional.empty());
        var espia = espiarServicio();

        assertThrows(CredencialesInvalidasException.class,
                () -> espia.autenticar("nadie@bspstore.com.co", CLAVE, "prueba"));

        verify(espia, times(1)).comprobarClave(eq(CLAVE),
                argThat(h -> iteraciones(h).equals(iteraciones(usuario.getClaveHash()))));
    }

    @Test
    void conUnaCuentaInactivaTambienSeVerificaLaClave() {
        usuario.desactivar();
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        var espia = espiarServicio();

        assertThrows(CredencialesInvalidasException.class,
                () -> espia.autenticar(CORREO, CLAVE, "prueba"));

        verify(espia, times(1)).comprobarClave(eq(CLAVE),
                argThat(h -> iteraciones(h).equals(iteraciones(usuario.getClaveHash()))));
        verify(auditoria).save(argThat(a -> "CUENTA_INACTIVA".equals(a.getMotivo())));
    }

    @Test
    void conUnaCuentaBloqueadaTambienSeVerificaLaClave() {
        usuario.registrarIntentoFallido(1, AHORA);
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        var espia = espiarServicio();

        assertThrows(CredencialesInvalidasException.class,
                () -> espia.autenticar(CORREO, CLAVE, "prueba"));

        verify(espia, times(1)).comprobarClave(eq(CLAVE),
                argThat(h -> iteraciones(h).equals(iteraciones(usuario.getClaveHash()))));
        verify(auditoria).save(argThat(a -> "CUENTA_BLOQUEADA".equals(a.getMotivo())));
    }

    @Test
    void conLaClaveErradaSeVerificaUnaSolaVez() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        var espia = espiarServicio();

        assertThrows(CredencialesInvalidasException.class,
                () -> espia.autenticar(CORREO, "incorrecta", "prueba"));

        verify(espia, times(1)).comprobarClave(anyString(), anyString());
    }

    @Test
    void conLasCredencialesCorrectasSeVerificaUnaSolaVez() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        var espia = espiarServicio();

        espia.autenticar(CORREO, CLAVE, "prueba");

        verify(espia, times(1)).comprobarClave(eq(CLAVE), eq(usuario.getClaveHash()));
    }

    // ------------------------------------------- el bloqueo caduca (I2)

    private void bloquearConCincoErrores() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        for (int i = 0; i < 5; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        }
        assertTrue(usuario.isBloqueado(), "la cuenta llega bloqueada");
    }

    @Test
    void elBloqueoGuardaElInstanteEnQueOcurrio() {
        bloquearConCincoErrores();

        assertEquals(AHORA, usuario.getBloqueadoEn());
    }

    @Test
    void dentroDelPlazoLaClaveCorrectaSigueRechazada() {
        bloquearConCincoErrores();
        reloj.adelantarMinutos(MINUTOS_DE_BLOQUEO - 1);

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, CLAVE, "prueba"));
        assertTrue(usuario.isBloqueado());
    }

    @Test
    void alVencerElPlazoLaClaveCorrectaEntraYLaCuentaQuedaLimpia() {
        bloquearConCincoErrores();
        reloj.adelantarMinutos(MINUTOS_DE_BLOQUEO);

        assertSame(usuario, servicio.autenticar(CORREO, CLAVE, "prueba"));

        assertFalse(usuario.isBloqueado());
        assertEquals(0, usuario.getIntentosFallidos());
        assertNull(usuario.getBloqueadoEn());
    }

    /** Al vencer, los intentos vuelven a cero: un error no vuelve a bloquear de inmediato. */
    @Test
    void alVencerElPlazoUnaClaveErradaEmpiezaLaCuentaDeNuevo() {
        bloquearConCincoErrores();
        reloj.adelantarMinutos(MINUTOS_DE_BLOQUEO);

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));

        assertFalse(usuario.isBloqueado());
        assertEquals(1, usuario.getIntentosFallidos());
        assertNull(usuario.getBloqueadoEn());
    }

    @Test
    void elPlazoSeConfiguraYNoEstaEscritoEnElCodigo() {
        servicio = new ServicioAutenticacion(usuarios, auditoria, sesiones, reloj, 5, new PoliticaDeBloqueo(30));
        bloquearConCincoErrores();
        reloj.adelantarMinutos(29);
        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, CLAVE, "prueba"));

        reloj.adelantarMinutos(1);

        assertSame(usuario, servicio.autenticar(CORREO, CLAVE, "prueba"));
    }

    /**
     * Un bloqueo anterior a la V37 no tiene instante. No hay desde cuando
     * contar, y dejarlo bloqueado para siempre es justo lo que esto corrige.
     */
    @Test
    void unBloqueoSinInstanteSeTomaPorVencido() {
        ReflectionTestUtils.setField(usuario, "bloqueado", true);
        ReflectionTestUtils.setField(usuario, "intentosFallidos", 5);
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));

        assertSame(usuario, servicio.autenticar(CORREO, CLAVE, "prueba"));
        assertFalse(usuario.isBloqueado());
    }

    /**
     * El 401 es el mismo con la clave errada, la cuenta bloqueada o el usuario
     * inexistente, y lleva el plazo configurado: quien se equivoca y no entra
     * necesita saber que esperar sirve, sin que eso diga que le pasó.
     */
    @Test
    void elRechazoEsIgualConClaveErradaCuentaBloqueadaOUsuarioInexistente() {
        when(usuarios.bloquearPorCorreo("nadie@bspstore.com.co")).thenReturn(Optional.empty());
        var inexistente = assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar("nadie@bspstore.com.co", CLAVE, "prueba"));
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        var claveErrada = assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        for (int i = 0; i < 4; i++) {
            assertThrows(CredencialesInvalidasException.class,
                    () -> servicio.autenticar(CORREO, "incorrecta", "prueba"));
        }
        var bloqueada = assertThrows(CredencialesInvalidasException.class,
                () -> servicio.autenticar(CORREO, CLAVE, "prueba"));

        assertTrue(usuario.isBloqueado());
        assertEquals(MINUTOS_DE_BLOQUEO, inexistente.getMinutosDeBloqueo());
        assertEquals(MINUTOS_DE_BLOQUEO, claveErrada.getMinutosDeBloqueo());
        assertEquals(MINUTOS_DE_BLOQUEO, bloqueada.getMinutosDeBloqueo());
        assertEquals(inexistente.getMessage(), claveErrada.getMessage());
        assertEquals(inexistente.getMessage(), bloqueada.getMessage());
    }

    // ------------------------------------------------- desbloqueo (RF-12)

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    private void comoAdministradorDe(Integer empresaId) {
        var u = new UsuarioAutenticado(7, CORREO, "ADMINISTRADOR", empresaId);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
    }

    @Test
    void desbloqueaUnUsuarioDeSuPropiaEmpresa() {
        comoAdministradorDe(3);
        usuario.registrarIntentoFallido(1, AHORA);
        assertTrue(usuario.isBloqueado(), "la cuenta llega bloqueada");
        when(usuarios.findByIdAndEmpresaId(20, 3)).thenReturn(Optional.of(usuario));

        assertTrue(servicio.desbloquear(20));
        assertFalse(usuario.isBloqueado());
        assertEquals(0, usuario.getIntentosFallidos());
    }

    /**
     * El identificador de usuario es único en toda la plataforma y la
     * anotación de rol del controlador solo comprueba que quien pide sea
     * administrador, no de qué empresa. Sin acotar la búsqueda, el
     * administrador de un comercio desbloqueaba cuentas de otro.
     */
    @Test
    void noDesbloqueaUnUsuarioDeOtraEmpresa() {
        comoAdministradorDe(3);
        when(usuarios.findByIdAndEmpresaId(20, 3)).thenReturn(Optional.empty());

        assertFalse(servicio.desbloquear(20), "para lo ajeno responde como para lo inexistente");
        verify(usuarios, never()).findById(any());
    }

    @Test
    void elDesbloqueoNuncaResuelvePorIdentificadorSuelto() {
        comoAdministradorDe(3);
        when(usuarios.findByIdAndEmpresaId(any(), any())).thenReturn(Optional.empty());

        servicio.desbloquear(20);

        // La empresa sale del contexto, no de la llamada: es lo que impide
        // que un número en la ruta alcance a otro comercio.
        verify(usuarios).findByIdAndEmpresaId(20, 3);
    }

    // ------------------------------------------ cambio de contraseña inicial

    @Test
    void cambiarLaClaveGuardaLaNuevaYQuitaLaObligacion() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        assertTrue(usuario.isCambioClaveRequerido(), "el usuario nace con el cambio pendiente");

        servicio.cambiarClave(20, CLAVE, "NuevaClave2026", "10.0.0.5", TOKEN);

        assertFalse(usuario.isCambioClaveRequerido());
        assertTrue(Seguridad.verificar("NuevaClave2026", usuario.getClaveHash()));
        assertFalse(Seguridad.verificar(CLAVE, usuario.getClaveHash()),
                "la contraseña anterior deja de servir");
        // Acertar la actual vuelve a empezar la cuenta de intentos.
        assertEquals(0, usuario.getIntentosFallidos());
    }

    @Test
    void laClaveActualIncorrectaSeRechazaYCuentaComoIntento() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        String hashAntes = usuario.getClaveHash();

        assertThrows(ClaveActualIncorrectaException.class,
                () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));

        assertEquals(1, usuario.getIntentosFallidos(),
                "adivinar la actual desde una sesión robada no puede salir gratis");
        assertEquals(hashAntes, usuario.getClaveHash());
        assertTrue(usuario.isCambioClaveRequerido());
    }

    /** M22: el error al cambiar la clave deja el mismo rastro que el del ingreso. */
    @Test
    void laClaveActualIncorrectaQuedaEnLaAuditoriaDeAccesos() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        assertThrows(ClaveActualIncorrectaException.class,
                () -> servicio.cambiarClave(20, "incorrecta-secreta", "NuevaClave2026", "10.0.0.5", TOKEN));

        verify(auditoria).save(argThat(a -> !a.isExitoso()
                && "CLAVE_INCORRECTA".equals(a.getMotivo())
                && CORREO.equals(a.getCorreo())
                && "10.0.0.5".equals(a.getOrigen())
                && !a.toString().contains("incorrecta-secreta")));
    }

    @Test
    void unaClaveNuevaRechazadaNoCuentaComoAccesoFallido() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        assertThrows(ClaveNuevaInvalidaException.class,
                () -> servicio.cambiarClave(20, CLAVE, "corta", "10.0.0.5", TOKEN));

        verify(auditoria, never()).save(any());
    }

    /**
     * ADR-0028 vale también por esta puerta: intentar con la cuenta bloqueada no
     * alarga el plazo ni sigue contando intentos (la columna admite hasta 50).
     */
    @Test
    void unErrorAlCambiarLaClaveConLaCuentaBloqueadaNoAlargaElBloqueo() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        for (int i = 0; i < 5; i++) {
            assertThrows(ClaveActualIncorrectaException.class,
                    () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));
        }
        assertEquals(AHORA, usuario.getBloqueadoEn());
        reloj.adelantarMinutos(5);

        assertThrows(CuentaBloqueadaException.class,
                () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));

        assertEquals(AHORA, usuario.getBloqueadoEn(), "el plazo sigue contando desde el bloqueo");
        assertEquals(5, usuario.getIntentosFallidos(), "bloqueada, no sigue sumando");
    }

    /**
     * El bloqueo no cierra la sesión abierta, así que esta puerta es alcanzable
     * con la cuenta bloqueada y debe cerrarla ella misma: con la clave actual
     * correcta, antes, la contraseña se cambiaba.
     */
    @Test
    void cambiarLaClaveConLaCuentaBloqueadaSeRechazaAunqueLaActualSeaCorrecta() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        usuario.registrarIntentoFallido(1, AHORA);
        String hashAntes = usuario.getClaveHash();

        var e = assertThrows(CuentaBloqueadaException.class,
                () -> servicio.cambiarClave(20, CLAVE, "NuevaClave2026", "10.0.0.5", TOKEN));

        assertEquals(MINUTOS_DE_BLOQUEO, e.getMinutosDeBloqueo());
        assertEquals(hashAntes, usuario.getClaveHash());
        assertTrue(usuario.isCambioClaveRequerido());
        verify(auditoria).save(argThat(a -> !a.isExitoso()
                && "CUENTA_BLOQUEADA".equals(a.getMotivo())
                && CORREO.equals(a.getCorreo())
                && "10.0.0.5".equals(a.getOrigen())));
    }

    @Test
    void alVencerElBloqueoLaClaveCorrectaSePuedeCambiar() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        usuario.registrarIntentoFallido(1, AHORA);
        reloj.adelantarMinutos(MINUTOS_DE_BLOQUEO);

        servicio.cambiarClave(20, CLAVE, "NuevaClave2026", "10.0.0.5", TOKEN);

        assertFalse(usuario.isBloqueado());
        assertTrue(Seguridad.verificar("NuevaClave2026", usuario.getClaveHash()));
    }

    /** Al vencer el plazo los intentos vuelven a cero también al cambiar la clave. */
    @Test
    void alVencerElBloqueoUnErrorAlCambiarLaClaveEmpiezaLaCuentaDeNuevo() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        for (int i = 0; i < 5; i++) {
            assertThrows(ClaveActualIncorrectaException.class,
                    () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));
        }
        reloj.adelantarMinutos(MINUTOS_DE_BLOQUEO);

        assertThrows(ClaveActualIncorrectaException.class,
                () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));

        assertFalse(usuario.isBloqueado());
        assertEquals(1, usuario.getIntentosFallidos());
        assertNull(usuario.getBloqueadoEn());
    }

    @Test
    void elQuintoIntentoConLaActualIncorrectaBloqueaLaCuenta() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        for (int i = 0; i < 5; i++) {
            assertThrows(ClaveActualIncorrectaException.class,
                    () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));
        }

        assertTrue(usuario.isBloqueado());
    }

    @Test
    void laClaveNuevaIgualALaActualSeRechaza() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        String hashAntes = usuario.getClaveHash();

        assertThrows(ClaveNuevaInvalidaException.class,
                () -> servicio.cambiarClave(20, CLAVE, CLAVE, "10.0.0.5", TOKEN));

        assertEquals(hashAntes, usuario.getClaveHash());
        assertTrue(usuario.isCambioClaveRequerido(),
                "si la nueva es la inicial, el cambio sigue pendiente");
    }

    @Test
    void unaClaveNuevaDemasiadoCortaSeRechazaAunqueElDtoNoLaHayaFiltrado() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        assertThrows(ClaveNuevaInvalidaException.class,
                () -> servicio.cambiarClave(20, CLAVE, "corta", "10.0.0.5", TOKEN));
        assertTrue(usuario.isCambioClaveRequerido());
    }

    /**
     * El cierre de las demás sesiones va dentro del mismo servicio transaccional que
     * el cambio de clave (M16): lo hace aquí y no el controlador en otra transacción.
     */
    @Test
    void alCambiarLaClaveCierraLasDemasSesionesConservandoLaDelToken() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        servicio.cambiarClave(20, CLAVE, "NuevaClave2026", "10.0.0.5", TOKEN);

        verify(sesiones).cerrarLasDemasDe(20, TOKEN);
    }

    @Test
    void siLaClaveNoCambiaNoSeCierraNingunaSesion() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        assertThrows(ClaveActualIncorrectaException.class,
                () -> servicio.cambiarClave(20, "incorrecta", "NuevaClave2026", "10.0.0.5", TOKEN));
        assertThrows(ClaveNuevaInvalidaException.class,
                () -> servicio.cambiarClave(20, CLAVE, "corta", "10.0.0.5", TOKEN));

        verify(sesiones, never()).cerrarLasDemasDe(any(), any());
    }

    @Test
    void cambiarLaClaveDeUnUsuarioInexistenteEsUnRecursoNoEncontrado() {
        when(usuarios.bloquearPorId(99)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class,
                () -> servicio.cambiarClave(99, CLAVE, "NuevaClave2026", "10.0.0.5", TOKEN));
    }

    // ------------------------------------- el ingreso: fila tomada y sesión en la misma transacción

    @Test
    void ingresarAbreLaSesionDelUsuarioQueAutenticoYDevuelveElToken() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        when(sesiones.abrir(usuario, "10.0.0.5", "Firefox")).thenReturn("token-nuevo");

        ServicioAutenticacion.Ingreso ingreso = servicio.ingresar(CORREO, CLAVE, "10.0.0.5", "Firefox");

        assertSame(usuario, ingreso.usuario());
        assertEquals("token-nuevo", ingreso.token());
        verify(auditoria).save(argThat(a -> a.isExitoso()));
    }

    @Test
    void ingresarLeeAlUsuarioConSuFilaTomadaYNuncaSinBloqueo() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));

        servicio.ingresar("  ADMIN@BSPstore.com.co ", CLAVE, "prueba", "Firefox");

        verify(usuarios).bloquearPorCorreo(CORREO);
        verify(usuarios, times(1)).bloquearPorCorreo(anyString());
        verify(usuarios, never()).findById(any());
    }

    @Test
    void ingresarNoAbreSesionSiLasCredencialesFallan() {
        when(usuarios.bloquearPorCorreo(CORREO)).thenReturn(Optional.of(usuario));
        when(usuarios.bloquearPorCorreo("nadie@bspstore.com.co")).thenReturn(Optional.empty());

        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ingresar(CORREO, "incorrecta", "prueba", "Firefox"));
        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ingresar("nadie@bspstore.com.co", CLAVE, "prueba", "Firefox"));
        usuario.desactivar();
        assertThrows(CredencialesInvalidasException.class,
                () -> servicio.ingresar(CORREO, CLAVE, "prueba", "Firefox"));

        verify(sesiones, never()).abrir(any(), any(), any());
    }

    @Test
    void ingresarEsUnaSolaTransaccionConLecturaConfirmadaQueNoRevierteElFallo() throws Exception {
        Method ingresar = ServicioAutenticacion.class.getMethod("ingresar", String.class, String.class,
                String.class, String.class);

        Transactional transaccional = ingresar.getAnnotation(Transactional.class);

        assertNotNull(transaccional);
        // Con el REPEATABLE READ de MySQL, el ingreso que espera la fila decidiría con datos de antes.
        assertEquals(Isolation.READ_COMMITTED, transaccional.isolation());
        // Sin esto, un ingreso fallido revertiría su contador y su bitácora y se podría adivinar sin límite.
        assertTrue(java.util.Arrays.asList(transaccional.noRollbackFor())
                .contains(CredencialesInvalidasException.class));
    }

    // ------------------------------------------------ un solo tope de contraseña

    private static int maximoDeSize(Class<?> registro, String componente) throws Exception {
        return registro.getDeclaredField(componente)
                .getAnnotation(jakarta.validation.constraints.Size.class).max();
    }

    @Test
    void elTopeDeLaContrasenaEsElMismoQueElDeLasAltasYDelCambio() throws Exception {
        assertEquals(100, ServicioAutenticacion.CLAVE_MAXIMA);
        assertEquals(ServicioAutenticacion.CLAVE_MAXIMA,
                maximoDeSize(co.com.bspstore.sgip.api.dto.SolicitudCambioClave.class, "claveNueva"));
        assertEquals(ServicioAutenticacion.CLAVE_MAXIMA,
                maximoDeSize(co.com.bspstore.sgip.api.dto.SolicitudUsuario.class, "clave"));
        assertEquals(ServicioAutenticacion.CLAVE_MAXIMA,
                maximoDeSize(co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa.class, "administradorClave"));
    }

    @Test
    void unaClaveNuevaDeMasDe100CaracteresSeRechazaPorLosDosCaminos() {
        var larga = "a".repeat(101);
        var porLaRecuperacion = assertThrows(ClaveNuevaInvalidaException.class,
                () -> ServicioAutenticacion.exigirLargoDeClaveNueva(larga));
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));
        var porElCambio = assertThrows(ClaveNuevaInvalidaException.class,
                () -> servicio.cambiarClave(20, CLAVE, larga, "10.0.0.5", TOKEN));

        assertEquals("La contraseña nueva no puede pasar de 100 caracteres.", porLaRecuperacion.getMessage());
        assertEquals(porLaRecuperacion.getMessage(), porElCambio.getMessage());
        ServicioAutenticacion.exigirLargoDeClaveNueva("a".repeat(100));
    }

    @Test
    void cambiarLaClaveEsUnaTransaccionConLecturaConfirmadaQueNoRevierteLosFallos() throws Exception {
        Method cambiar = ServicioAutenticacion.class.getMethod("cambiarClave", Integer.class, String.class,
                String.class, String.class, String.class);

        Transactional transaccional = cambiar.getAnnotation(Transactional.class);

        assertNotNull(transaccional);
        // Como las otras tres transacciones que esperan la fila del usuario: tras esperar se lee lo confirmado.
        assertEquals(Isolation.READ_COMMITTED, transaccional.isolation());
        assertTrue(java.util.Arrays.asList(transaccional.noRollbackFor())
                .containsAll(java.util.List.of(ClaveActualIncorrectaException.class, CuentaBloqueadaException.class)));
    }

    @Test
    void elIngresoNoImprimeElTokenEnSuTexto() {
        String texto = new ServicioAutenticacion.Ingreso(usuario, "token-secreto-123").toString();

        assertFalse(texto.contains("token-secreto-123"));
    }

    @Test
    void cambiarLaClaveLeeAlUsuarioConSuFilaTomadaYNuncaSinBloqueo() {
        when(usuarios.bloquearPorId(20)).thenReturn(Optional.of(usuario));

        servicio.cambiarClave(20, CLAVE, "NuevaClave2026", "10.0.0.5", TOKEN);

        verify(usuarios).bloquearPorId(20);
        verify(usuarios, never()).findById(any());
    }

    // ------------------------------------------------ la entrada con Google: por el sub, nunca solo por el correo

    private static final String SUB = "110169484474386276334";
    private static final IdentidadGoogle GOOGLE = new IdentidadGoogle(CORREO, "Jesús en Google", SUB);

    @Test
    void conElSubVinculadoEntraAbreLaSesionYLoAudita() {
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));
        when(sesiones.abrir(usuario, "10.0.0.5", "Chrome")).thenReturn("token-nuevo");

        ServicioAutenticacion.Ingreso ingreso = servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome");

        assertSame(usuario, ingreso.usuario());
        assertEquals("token-nuevo", ingreso.token());
        verify(auditoria).save(argThat(a -> a.isExitoso() && "10.0.0.5".equals(a.getOrigen())));
    }

    @Test
    void conGoogleLaFilaSeTomaPorElSubComoPrimeraLecturaYNoSeMiraElCorreo() {
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));

        servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome");

        verify(usuarios).bloquearPorGoogleSub(SUB);
        verify(usuarios, never()).bloquearPorCorreo(any());
        verify(usuarios, never()).existsByCorreo(any());
        verify(usuarios, never()).findById(any());
    }

    @Test
    void conGoogleNoSeDerivaNingunaClave() {
        ServicioAutenticacion espia = spy(servicio);
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));

        espia.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome");
        usuario.desactivar();
        assertThrows(CuentaNoUsableGoogleException.class, () -> espia.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome"));

        verify(espia, never()).comprobarClave(any(), any());
    }

    @Test
    void entrarConGoogleLimpiaLosIntentosFallidos() {
        usuario.registrarIntentoFallido(5, AHORA);
        usuario.registrarIntentoFallido(5, AHORA);
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));

        servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome");

        assertEquals(0, usuario.getIntentosFallidos());
    }

    /** Toma anticipada: alguien creó una cuenta de Google con el correo de una cuenta con clave. No se vincula. */
    @Test
    void unSubDesconocidoConUnCorreoQueYaTieneCuentaEsCuentaConClaveYNoAbreSesion() {
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.empty());
        when(usuarios.existsByCorreo(CORREO)).thenReturn(true);

        assertThrows(CuentaConClaveException.class, () -> servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome"));

        verify(sesiones, never()).abrir(any(), any(), any());
        verify(usuarios, never()).bloquearPorCorreo(any());
    }

    @Test
    void sinSubNiCorreoConocidosNoHayCuentaYSeDevuelvenElCorreoYElNombre() {
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.empty());
        when(usuarios.existsByCorreo(CORREO)).thenReturn(false);

        var e = assertThrows(SinCuentaGoogleException.class,
                () -> servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome"));

        assertEquals(CORREO, e.getCorreo());
        assertEquals("Jesús en Google", e.getNombre());
        verify(sesiones, never()).abrir(any(), any(), any());
    }

    @Test
    void unaCuentaVinculadaPeroInactivaSeRechazaYLaBitacoraGuardaElMotivo() {
        usuario.desactivar();
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));

        assertThrows(CuentaNoUsableGoogleException.class,
                () -> servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome"));

        verify(auditoria).save(argThat(a -> !a.isExitoso() && "CUENTA_INACTIVA".equals(a.getMotivo())
                && CORREO.equals(a.getCorreo())));
        verify(sesiones, never()).abrir(any(), any(), any());
    }

    @Test
    void unaCuentaVinculadaPeroBloqueadaSeRechazaYLaBitacoraGuardaElMotivo() {
        usuario.registrarIntentoFallido(1, AHORA);
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));

        assertThrows(CuentaNoUsableGoogleException.class,
                () -> servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome"));

        verify(auditoria).save(argThat(a -> !a.isExitoso() && "CUENTA_BLOQUEADA".equals(a.getMotivo())));
        verify(sesiones, never()).abrir(any(), any(), any());
        assertTrue(usuario.isBloqueado());
    }

    @Test
    void alVencerElBloqueoLaCuentaVinculadaEntraConGoogle() {
        usuario.registrarIntentoFallido(1, AHORA);
        reloj.adelantarMinutos(MINUTOS_DE_BLOQUEO + 1);
        when(usuarios.bloquearPorGoogleSub(SUB)).thenReturn(Optional.of(usuario));

        servicio.ingresarConGoogle(GOOGLE, "10.0.0.5", "Chrome");

        assertFalse(usuario.isBloqueado());
        verify(sesiones).abrir(usuario, "10.0.0.5", "Chrome");
    }

    @Test
    void entrarConGoogleEsUnaTransaccionConLecturaConfirmadaQueNoRevierteElRechazo() throws Exception {
        Method ingresar = ServicioAutenticacion.class.getMethod("ingresarConGoogle", IdentidadGoogle.class,
                String.class, String.class);

        Transactional transaccional = ingresar.getAnnotation(Transactional.class);

        assertNotNull(transaccional);
        assertEquals(Isolation.READ_COMMITTED, transaccional.isolation());
        // La bitácora del rechazo se confirma pese a la excepción.
        assertTrue(java.util.Arrays.asList(transaccional.noRollbackFor())
                .contains(CuentaNoUsableGoogleException.class));
    }
}

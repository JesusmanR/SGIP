package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.MiPlan;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.ProductoRepositorio;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.modelo.AccionPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SolicitudDePlan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Lo que ve «Mi plan» y lo que pasa cuando el administrador pide otro, sin base de datos. El reloj es fijo
 * ({@link Clock#fixed}) para poder afirmar la fecha de la solicitud.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ServicioMiPlanTest {

    private static final int EMPRESA = 4;
    private static final int ADMIN = 7;
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 12, 10, 0);

    @Mock ServicioPlan planes;
    @Mock RepositorioPlataforma plataforma;
    @Mock UsuarioRepositorio usuarios;
    @Mock ProductoRepositorio productos;

    private ServicioMiPlan servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(ZonedDateTime.of(AHORA, BOGOTA).toInstant(), BOGOTA);
        servicio = new ServicioMiPlan(planes, plataforma, usuarios, productos, reloj);
        var u = new UsuarioAutenticado(ADMIN, "ana@tienda.co", "ADMINISTRADOR", EMPRESA);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
        when(usuarios.countByEmpresaIdAndActivoTrue(EMPRESA)).thenReturn(3L);
        when(productos.countByEmpresaIdAndActivoTrue(EMPRESA)).thenReturn(48L);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private void plan(Plan guardado, Plan efectivo, boolean enPrueba) {
        when(planes.planGuardado(EMPRESA)).thenReturn(guardado);
        when(planes.situacionDe(EMPRESA)).thenReturn(new SituacionDePlan(guardado, enPrueba, enPrueba, null));
    }

    // ---------------------------------------------------------------- miPlan

    @Test
    void conPruebaVigenteYGuardadoCreceRigeProConTodasLasFuncionesYSinTopeDeProductos() {
        plan(Plan.CRECE, Plan.PRO, true);

        MiPlan m = servicio.de(EMPRESA);

        assertEquals(Plan.CRECE, m.actual());
        assertEquals(Plan.PRO, m.efectivo());
        assertTrue(m.enPrueba());
        assertEquals(List.of(Funcion.IMPORTAR_PRECIOS, Funcion.INFORMES, Funcion.DOMICILIOS, Funcion.ENCARGOS,
                Funcion.ORDENES_COMPRA, Funcion.CATALOGO_QR), m.funciones());
        assertEquals(15, m.limites().usuarios());
        assertNull(m.limites().productos());
        assertEquals(3, m.uso().usuarios());
        assertEquals(48, m.uso().productos());
        assertNull(m.solicitado());
        assertNull(m.solicitadoEn());
    }

    @Test
    void sinPruebaLasFuncionesYLosLimitesSonLosDelPlanGuardado() {
        plan(Plan.CRECE, Plan.CRECE, false);

        MiPlan m = servicio.de(EMPRESA);

        assertFalse(m.enPrueba());
        assertEquals(List.of(Funcion.IMPORTAR_PRECIOS, Funcion.INFORMES, Funcion.DOMICILIOS, Funcion.ENCARGOS),
                m.funciones());
        assertEquals(5, m.limites().usuarios());
        assertEquals(5000, m.limites().productos());
    }

    @Test
    void emprendeNoTraeNingunaFuncion() {
        plan(Plan.EMPRENDE, Plan.EMPRENDE, false);

        MiPlan m = servicio.de(EMPRESA);

        assertEquals(List.of(), m.funciones());
        assertEquals(2, m.limites().usuarios());
        assertEquals(1000, m.limites().productos());
    }

    @Test
    void laSolicitudPendienteSeInforma() {
        plan(Plan.EMPRENDE, Plan.EMPRENDE, false);
        when(planes.situacionDe(EMPRESA)).thenReturn(
                new SituacionDePlan(Plan.EMPRENDE, false, false, new SolicitudDePlan(Plan.PRO, AHORA)));

        MiPlan m = servicio.de(EMPRESA);

        assertEquals(Plan.PRO, m.solicitado());
        assertEquals(AHORA, m.solicitadoEn());
    }

    /** Con la prueba vencida ya no está «en prueba», pero sigue por elegir: se copia de la situación, no se deduce. */
    @Test
    void porElegirSeCopiaDeLaSituacion() {
        when(planes.situacionDe(EMPRESA)).thenReturn(new SituacionDePlan(Plan.EMPRENDE, false, true, null));
        MiPlan vencida = servicio.de(EMPRESA);
        assertFalse(vencida.enPrueba());
        assertTrue(vencida.porElegir());

        when(planes.situacionDe(EMPRESA)).thenReturn(new SituacionDePlan(Plan.EMPRENDE, false, false, null));
        assertFalse(servicio.de(EMPRESA).porElegir());
    }

    /**
     * Esta lectura corre en cada carga de página: el plan, la prueba y la solicitud vienen de una sola lectura
     * (la situación), y el servicio no vuelve a preguntar por ellos; solo cuenta usuarios y productos.
     */
    @Test
    void armarMiPlanPideLaSituacionUnaVezYNadaMasAlPlan() {
        plan(Plan.CRECE, Plan.PRO, true);

        servicio.de(EMPRESA);

        verify(planes).situacionDe(EMPRESA);
        verifyNoMoreInteractions(planes);
        verifyNoMoreInteractions(plataforma);
    }

    // ---------------------------------------------------------------- solicitud

    @Test
    void laHoraDeLaSolicitudEsLaDeBogotaAunqueElRelojVengaEnUtc() {
        Clock utc = Clock.fixed(java.time.Instant.parse("2026-12-13T01:00:00Z"), ZoneId.of("UTC"));
        servicio = new ServicioMiPlan(planes, plataforma, usuarios, productos, utc);
        plan(Plan.EMPRENDE, Plan.EMPRENDE, false);
        when(plataforma.guardarSolicitudDePlan(EMPRESA, Plan.CRECE, LocalDateTime.of(2026, 12, 12, 20, 0))).thenReturn(1);

        servicio.solicitar(Plan.CRECE);

        verify(plataforma).guardarSolicitudDePlan(EMPRESA, Plan.CRECE, LocalDateTime.of(2026, 12, 12, 20, 0));
    }

    @Test
    void solicitarTomaElTurnoDeLaSuscripcionPrimeroGuardaLaSolicitudYLaAnota() {
        plan(Plan.EMPRENDE, Plan.EMPRENDE, false);
        when(plataforma.guardarSolicitudDePlan(EMPRESA, Plan.CRECE, AHORA)).thenReturn(1);

        servicio.solicitar(Plan.CRECE);

        InOrder orden = inOrder(plataforma, planes);
        orden.verify(plataforma).bloquearSuscripcion(EMPRESA);
        orden.verify(planes).planGuardado(EMPRESA);
        orden.verify(plataforma).guardarSolicitudDePlan(EMPRESA, Plan.CRECE, AHORA);
        // La bitácora la firma el administrador de la sesión, sobre su empresa, con el plan pedido.
        orden.verify(plataforma).registrar(ADMIN, EMPRESA, AccionPlataforma.SOLICITUD_PLAN,
                "suscripciones", "plan", String.valueOf(EMPRESA), null, "CRECE", null);
    }

    @Test
    void pedirElPlanActualEs400YNoEscribeNada() {
        plan(Plan.EMPRENDE, Plan.EMPRENDE, false);
        when(plataforma.estadoDe(EMPRESA)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));

        PlanSolicitadoInvalidoException e = assertThrows(PlanSolicitadoInvalidoException.class,
                () -> servicio.solicitar(Plan.EMPRENDE));

        assertEquals("Ya tienes el plan Emprende.", e.getMessage());
        verify(plataforma, never()).guardarSolicitudDePlan(any(), any(), any());
        verify(plataforma, never()).registrar(any(), any(), any(), anyString(), anyString(), anyString(),
                any(), any(), any());
    }

    /** Solo la prueba deja pedir el guardado: desactivada sigue como con la empresa activa. */
    @Test
    void unaEmpresaDesactivadaTampocoPuedePedirElPlanQueTiene() {
        plan(Plan.CRECE, Plan.CRECE, false);
        when(plataforma.estadoDe(EMPRESA)).thenReturn(Optional.of(EstadoEmpresa.DESACTIVADA));

        assertThrows(PlanSolicitadoInvalidoException.class, () -> servicio.solicitar(Plan.CRECE));

        verify(plataforma, never()).guardarSolicitudDePlan(any(), any(), any());
    }

    /**
     * En prueba, vigente o vencida, el plan guardado es solo el de omisión: nadie lo eligió todavía y se puede pedir.
     * El estado se lee con el turno ya tomado; antes, la plataforma podría activar la empresa entre medio.
     */
    @ParameterizedTest(name = "prueba vigente: {0}")
    @ValueSource(booleans = {true, false})
    void enPruebaSePuedePedirElPlanGuardado(boolean vigente) {
        plan(Plan.EMPRENDE, vigente ? Plan.PRO : Plan.EMPRENDE, vigente);
        when(plataforma.estadoDe(EMPRESA)).thenReturn(Optional.of(EstadoEmpresa.PRUEBA));
        when(plataforma.guardarSolicitudDePlan(EMPRESA, Plan.EMPRENDE, AHORA)).thenReturn(1);

        servicio.solicitar(Plan.EMPRENDE);

        InOrder orden = inOrder(plataforma);
        orden.verify(plataforma).bloquearSuscripcion(EMPRESA);
        orden.verify(plataforma).estadoDe(EMPRESA);
        orden.verify(plataforma).guardarSolicitudDePlan(EMPRESA, Plan.EMPRENDE, AHORA);
        orden.verify(plataforma).registrar(ADMIN, EMPRESA, AccionPlataforma.SOLICITUD_PLAN,
                "suscripciones", "plan", String.valueOf(EMPRESA), null, "EMPRENDE", null);
    }

    @Test
    void enPruebaSePuedePedirProAunqueYaRijaComoPro() {
        plan(Plan.CRECE, Plan.PRO, true);
        when(plataforma.guardarSolicitudDePlan(EMPRESA, Plan.PRO, AHORA)).thenReturn(1);

        servicio.solicitar(Plan.PRO);

        verify(plataforma).guardarSolicitudDePlan(EMPRESA, Plan.PRO, AHORA);
    }

    @Test
    void sinSuscripcionNoSeDiceQueSeGuardo() {
        plan(Plan.EMPRENDE, Plan.EMPRENDE, false);
        when(plataforma.guardarSolicitudDePlan(EMPRESA, Plan.CRECE, AHORA)).thenReturn(0);

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.solicitar(Plan.CRECE));

        verify(plataforma, never()).registrar(any(), any(), any(), anyString(), anyString(), anyString(),
                any(), any(), any());
    }
}

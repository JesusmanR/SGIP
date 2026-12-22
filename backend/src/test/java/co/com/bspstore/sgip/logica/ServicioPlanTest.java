package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SolicitudDePlan;
import co.com.bspstore.sgip.modelo.SuscripcionDePlan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * El plan efectivo: con la prueba vigente el negocio usa todo como Pro; en cualquier otro caso rige el
 * plan guardado. «Prueba vigente» es exactamente la regla de {@code FiltroEmpresaActiva}, y por eso se
 * prueba el último día, que {@code fin_prueba} incluye completo.
 */
class ServicioPlanTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final int EMPRESA = 4;
    private static final LocalDate FIN_PRUEBA = LocalDate.of(2026, 12, 20);

    private RepositorioPlataforma plataforma;

    @BeforeEach
    void preparar() {
        plataforma = Mockito.mock(RepositorioPlataforma.class);
    }

    private ServicioPlan servicioEl(LocalDate dia, int hora, int minuto) {
        Clock reloj = Clock.fixed(ZonedDateTime.of(dia.atTime(hora, minuto), BOGOTA).toInstant(), BOGOTA);
        return new ServicioPlan(plataforma, reloj);
    }

    private void empresa(EstadoEmpresa estado, String plan) {
        when(plataforma.estadoDe(EMPRESA)).thenReturn(Optional.of(estado));
        when(plataforma.finDePruebaDe(EMPRESA)).thenReturn(Optional.of(FIN_PRUEBA));
        when(plataforma.planDe(EMPRESA)).thenReturn(Optional.ofNullable(plan));
    }

    @Test
    void conLaPruebaVigenteElPlanEfectivoEsProAunqueElGuardadoSeaEmprende() {
        empresa(EstadoEmpresa.PRUEBA, "EMPRENDE");
        ServicioPlan servicio = servicioEl(FIN_PRUEBA.minusDays(5), 10, 0);

        assertEquals(Plan.EMPRENDE, servicio.planGuardado(EMPRESA));
        assertEquals(Plan.PRO, servicio.planEfectivo(EMPRESA));
        assertTrue(servicio.enPrueba(EMPRESA));
    }

    @Test
    void elUltimoDiaDeLaPruebaTodaviaEsPro() {
        empresa(EstadoEmpresa.PRUEBA, "EMPRENDE");
        ServicioPlan servicio = servicioEl(FIN_PRUEBA, 23, 59);

        assertEquals(Plan.PRO, servicio.planEfectivo(EMPRESA));
        assertTrue(servicio.enPrueba(EMPRESA));
    }

    @Test
    void conLaPruebaVencidaRigeElPlanGuardado() {
        empresa(EstadoEmpresa.PRUEBA, "EMPRENDE");
        ServicioPlan servicio = servicioEl(FIN_PRUEBA.plusDays(1), 0, 0);

        assertEquals(Plan.EMPRENDE, servicio.planEfectivo(EMPRESA));
        assertFalse(servicio.enPrueba(EMPRESA));
    }

    @Test
    void unaEmpresaActivaTieneSuPlanGuardado() {
        empresa(EstadoEmpresa.ACTIVA, "CRECE");
        ServicioPlan servicio = servicioEl(FIN_PRUEBA.minusDays(5), 10, 0);

        assertEquals(Plan.CRECE, servicio.planEfectivo(EMPRESA));
        assertFalse(servicio.enPrueba(EMPRESA), "ACTIVA no está en prueba aunque fin_prueba sea futuro");
    }

    @Test
    void unaEmpresaDesactivadaNoEstaEnPruebaYConservaSuPlan() {
        empresa(EstadoEmpresa.DESACTIVADA, "PRO");
        ServicioPlan servicio = servicioEl(FIN_PRUEBA.minusDays(5), 10, 0);

        assertEquals(Plan.PRO, servicio.planEfectivo(EMPRESA));
        assertFalse(servicio.enPrueba(EMPRESA));
    }

    @Test
    void sinFilaDeSuscripcionOConTextoDesconocidoEsEmprende() {
        empresa(EstadoEmpresa.ACTIVA, null);
        ServicioPlan servicio = servicioEl(FIN_PRUEBA, 10, 0);
        assertEquals(Plan.EMPRENDE, servicio.planGuardado(EMPRESA));

        when(plataforma.planDe(EMPRESA)).thenReturn(Optional.of("OPERADOR"));
        assertEquals(Plan.EMPRENDE, servicio.planGuardado(EMPRESA));
        assertEquals(Plan.EMPRENDE, servicio.planEfectivo(EMPRESA));
    }

    @Test
    void unaEmpresaQueNoExisteNoEstaEnPrueba() {
        when(plataforma.estadoDe(EMPRESA)).thenReturn(Optional.empty());
        when(plataforma.planDe(EMPRESA)).thenReturn(Optional.empty());
        ServicioPlan servicio = servicioEl(FIN_PRUEBA, 10, 0);

        assertFalse(servicio.enPrueba(EMPRESA));
        assertEquals(Plan.EMPRENDE, servicio.planEfectivo(EMPRESA));
    }

    // ------------------------------------------- la situación completa, con una sola lectura

    private void suscripcion(EstadoEmpresa estado, String plan, SolicitudDePlan solicitud) {
        when(plataforma.suscripcionDe(EMPRESA))
                .thenReturn(Optional.of(new SuscripcionDePlan(plan, estado, FIN_PRUEBA, solicitud)));
    }

    /** «Mi plan» se arma en cada carga de página: el plan, la prueba y la solicitud salen de UNA lectura. */
    @Test
    void laSituacionSeLeeConUnaSolaConsultaALaBase() {
        SolicitudDePlan solicitud = new SolicitudDePlan(Plan.PRO, LocalDateTime.of(2026, 12, 12, 10, 0));
        suscripcion(EstadoEmpresa.PRUEBA, "EMPRENDE", solicitud);
        ServicioPlan servicio = servicioEl(FIN_PRUEBA.minusDays(5), 10, 0);

        SituacionDePlan s = servicio.situacionDe(EMPRESA);

        assertEquals(Plan.EMPRENDE, s.actual());
        assertTrue(s.enPrueba());
        assertEquals(Plan.PRO, s.efectivo());
        assertEquals(solicitud, s.solicitud());
        verify(plataforma).suscripcionDe(EMPRESA);
        verifyNoMoreInteractions(plataforma);
    }

    @Test
    void laSituacionConservaLaReglaDelUltimoDiaYDeLaPruebaVencida() {
        suscripcion(EstadoEmpresa.PRUEBA, "CRECE", null);

        SituacionDePlan ultimoDia = servicioEl(FIN_PRUEBA, 23, 59).situacionDe(EMPRESA);
        assertTrue(ultimoDia.enPrueba());
        assertEquals(Plan.PRO, ultimoDia.efectivo());

        SituacionDePlan vencida = servicioEl(FIN_PRUEBA.plusDays(1), 0, 0).situacionDe(EMPRESA);
        assertFalse(vencida.enPrueba());
        assertEquals(Plan.CRECE, vencida.efectivo());
        assertEquals(Plan.CRECE, vencida.actual());
    }

    @Test
    void laSituacionDeUnaEmpresaActivaODesactivadaNoEstaEnPrueba() {
        suscripcion(EstadoEmpresa.ACTIVA, "CRECE", null);
        assertFalse(servicioEl(FIN_PRUEBA.minusDays(5), 10, 0).situacionDe(EMPRESA).enPrueba());

        suscripcion(EstadoEmpresa.DESACTIVADA, "PRO", null);
        SituacionDePlan s = servicioEl(FIN_PRUEBA.minusDays(5), 10, 0).situacionDe(EMPRESA);
        assertFalse(s.enPrueba());
        assertEquals(Plan.PRO, s.efectivo());
    }

    /** Por elegir es estar en PRUEBA, también vencida: quien ya se activó o se desactivó no vuelve a elegir. */
    @Test
    void porElegirEsEstarEnPruebaVigenteOVencida() {
        ServicioPlan vigente = servicioEl(FIN_PRUEBA.minusDays(5), 10, 0);
        suscripcion(EstadoEmpresa.PRUEBA, "EMPRENDE", null);
        assertTrue(vigente.situacionDe(EMPRESA).porElegir());
        assertTrue(servicioEl(FIN_PRUEBA.plusDays(1), 0, 0).situacionDe(EMPRESA).porElegir(), "prueba vencida");

        suscripcion(EstadoEmpresa.ACTIVA, "EMPRENDE", null);
        assertFalse(vigente.situacionDe(EMPRESA).porElegir());

        suscripcion(EstadoEmpresa.DESACTIVADA, "EMPRENDE", null);
        assertFalse(vigente.situacionDe(EMPRESA).porElegir());

        when(plataforma.suscripcionDe(EMPRESA)).thenReturn(Optional.empty());
        assertFalse(vigente.situacionDe(EMPRESA).porElegir(), "sin suscripción");
    }

    @Test
    void sinSuscripcionOConTextoDesconocidoLaSituacionEsEmprendeSinPrueba() {
        when(plataforma.suscripcionDe(EMPRESA)).thenReturn(Optional.empty());
        SituacionDePlan sin = servicioEl(FIN_PRUEBA, 10, 0).situacionDe(EMPRESA);
        assertEquals(Plan.EMPRENDE, sin.efectivo());
        assertFalse(sin.enPrueba());
        assertEquals(null, sin.solicitud());

        suscripcion(EstadoEmpresa.ACTIVA, "OPERADOR", null);
        assertEquals(Plan.EMPRENDE, servicioEl(FIN_PRUEBA, 10, 0).situacionDe(EMPRESA).actual());
    }

    // ---------------------------------------------- la regla pura, sin base: la usan la situación y la puerta del catálogo

    private static java.time.Instant el(LocalDate dia, int hora, int minuto) {
        return ZonedDateTime.of(dia.atTime(hora, minuto), BOGOTA).toInstant();
    }

    @Test
    void efectivoConLaPruebaVigenteEsProYElUltimoDiaTambien() {
        assertEquals(Plan.PRO, ServicioPlan.efectivo(EstadoEmpresa.PRUEBA, FIN_PRUEBA, "EMPRENDE",
                el(FIN_PRUEBA.minusDays(5), 10, 0)));
        assertEquals(Plan.PRO, ServicioPlan.efectivo(EstadoEmpresa.PRUEBA, FIN_PRUEBA, "EMPRENDE",
                el(FIN_PRUEBA, 23, 59)));
    }

    @Test
    void efectivoConLaPruebaVencidaOSinFinEsElPlanGuardado() {
        assertEquals(Plan.CRECE, ServicioPlan.efectivo(EstadoEmpresa.PRUEBA, FIN_PRUEBA, "CRECE",
                el(FIN_PRUEBA.plusDays(1), 0, 0)));
        assertEquals(Plan.PRO, ServicioPlan.efectivo(EstadoEmpresa.PRUEBA, FIN_PRUEBA, "PRO",
                el(FIN_PRUEBA.plusDays(1), 0, 0)));
        // Una PRUEBA sin fin es un dato roto: no regala Pro.
        assertEquals(Plan.EMPRENDE, ServicioPlan.efectivo(EstadoEmpresa.PRUEBA, null, "EMPRENDE",
                el(FIN_PRUEBA, 10, 0)));
    }

    @Test
    void efectivoDeUnaEmpresaActivaODesactivadaEsElPlanGuardado() {
        assertEquals(Plan.CRECE, ServicioPlan.efectivo(EstadoEmpresa.ACTIVA, FIN_PRUEBA, "CRECE",
                el(FIN_PRUEBA.minusDays(5), 10, 0)));
        assertEquals(Plan.PRO, ServicioPlan.efectivo(EstadoEmpresa.DESACTIVADA, FIN_PRUEBA, "PRO",
                el(FIN_PRUEBA.minusDays(5), 10, 0)));
    }

    @Test
    void efectivoConUnTextoDeLaBaseQueNoSeReconoceEsEmprende() {
        assertEquals(Plan.EMPRENDE, ServicioPlan.efectivo(EstadoEmpresa.ACTIVA, null, "OPERADOR",
                el(FIN_PRUEBA, 10, 0)));
        assertEquals(Plan.EMPRENDE, ServicioPlan.efectivo(EstadoEmpresa.ACTIVA, null, null,
                el(FIN_PRUEBA, 10, 0)));
    }
}

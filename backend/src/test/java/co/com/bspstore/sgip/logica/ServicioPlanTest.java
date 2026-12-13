package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
}

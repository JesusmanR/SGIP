package co.com.bspstore.sgip.logica.informes;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * El período por omisión de «sin movimiento»: 90 días hasta el día de {@code hasta}, que por omisión es hoy.
 * No toca la base: el servicio solo resuelve fechas con el reloj.
 */
class ServicioInformeSinMovimientoPeriodoTest {

    /** Mediodía en Bogotá del 26 de noviembre de 2026. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-26T17:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate HOY = LocalDate.of(2026, 11, 26);

    private final ServicioInformeSinMovimiento servicio = new ServicioInformeSinMovimiento(null, RELOJ);

    @Test
    void sinNadaSonLosUltimos90DiasHastaHoy() {
        assertEquals(new Periodo(HOY.minusDays(90), HOY), servicio.periodo(null, null));
        assertEquals(new Periodo(HOY.minusDays(90), HOY), servicio.periodo("", " "));
    }

    @Test
    void soloHastaEmpiezaNoventaDiasAntesDeEsaFecha() {
        // Antes se contaba desde hoy - 90 y un hasta de hace 200 días daba «fecha inicial posterior a la final».
        LocalDate hasta = HOY.minusDays(200);

        Periodo periodo = servicio.periodo(null, hasta.toString());

        assertEquals(new Periodo(hasta.minusDays(90), hasta), periodo);
        assertEquals(new Periodo(HOY.minusDays(290), HOY.minusDays(200)), periodo);
    }

    @Test
    void soloHastaFuturoTambienEmpiezaNoventaDiasAntesDeEl() {
        LocalDate hasta = HOY.plusDays(10);

        assertEquals(new Periodo(hasta.minusDays(90), hasta), servicio.periodo(null, hasta.toString()));
    }

    @Test
    void soloDesdeTerminaHoy() {
        LocalDate desde = HOY.minusDays(30);

        assertEquals(new Periodo(desde, HOY), servicio.periodo(desde.toString(), null));
    }

    @Test
    void conLasDosFechasSeRespetan() {
        assertEquals(new Periodo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)),
                servicio.periodo("2026-10-01", "2026-10-31"));
    }

    @Test
    void loQueNoSirveSigueSiendoUn400() {
        assertThrows(PeriodoInvalidoException.class, () -> servicio.periodo("2026-11-20", "2026-11-10"));
        assertThrows(PeriodoInvalidoException.class, () -> servicio.periodo(null, "ayer"));
        assertThrows(PeriodoInvalidoException.class, () -> servicio.periodo("2025-01-01", null));
    }
}

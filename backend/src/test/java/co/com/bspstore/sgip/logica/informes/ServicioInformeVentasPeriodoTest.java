package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * El período por omisión de las ventas netas (del primer día del mes a hoy) y la agrupación. No toca la
 * base: el servicio solo resuelve fechas con el reloj.
 */
class ServicioInformeVentasPeriodoTest {

    /** Mediodía en Bogotá del 26 de noviembre de 2026. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-26T17:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate HOY = LocalDate.of(2026, 11, 26);

    private final ServicioInformeVentas servicio = new ServicioInformeVentas(null, RELOJ);

    @Test
    void sinNadaEsElMesEnCursoHastaHoy() {
        assertEquals(new Periodo(LocalDate.of(2026, 11, 1), HOY), servicio.periodo(null, null));
        assertEquals(new Periodo(LocalDate.of(2026, 11, 1), HOY), servicio.periodo("", " "));
    }

    @Test
    void elPrimerDiaDelMesElPeriodoEsDeUnDia() {
        Clock primero = Clock.fixed(Instant.parse("2026-12-01T17:00:00Z"), ZoneOffset.UTC);
        LocalDate dia = LocalDate.of(2026, 12, 1);

        assertEquals(new Periodo(dia, dia), new ServicioInformeVentas(null, primero).periodo(null, null));
    }

    @Test
    void soloHastaEmpiezaElPrimerDiaDelMesDeEsaFecha() {
        // Un desde implícito de este mes sería posterior a un hasta de hace meses: nunca debe dar un 400.
        assertEquals(new Periodo(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 15)),
                servicio.periodo(null, "2026-09-15"));
        assertEquals(new Periodo(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 1)),
                servicio.periodo(null, "2025-01-01"));
    }

    @Test
    void soloHastaFuturoEmpiezaElPrimerDiaDeSuMes() {
        assertEquals(new Periodo(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 10)),
                servicio.periodo(null, "2027-01-10"));
        assertEquals(new Periodo(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
                servicio.periodo(null, "2026-12-31"));
    }

    @Test
    void soloDesdeTerminaHoy() {
        assertEquals(new Periodo(LocalDate.of(2026, 11, 10), HOY), servicio.periodo("2026-11-10", null));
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
        assertThrows(PeriodoInvalidoException.class, () -> servicio.periodo("2026-11-27", null),
                "un desde posterior a hoy sin hasta es un período invertido");
    }

    @Test
    void agruparSeNormalizaYSoloAdmiteProductoOVendedor() {
        assertEquals(Agrupacion.PRODUCTO, Agrupacion.de(null));
        assertEquals(Agrupacion.PRODUCTO, Agrupacion.de(""));
        assertEquals(Agrupacion.PRODUCTO, Agrupacion.de("  "));
        assertEquals(Agrupacion.PRODUCTO, Agrupacion.de("producto"));
        assertEquals(Agrupacion.VENDEDOR, Agrupacion.de("Vendedor"));
        assertEquals(Agrupacion.VENDEDOR, Agrupacion.de(" VENDEDOR "));
        assertEquals("vendedor", Agrupacion.VENDEDOR.clave());
        assertEquals("producto", Agrupacion.PRODUCTO.clave());
        for (String malo : new String[]{"cliente", "productos", "producto,vendedor", "1; DROP TABLE ventas"}) {
            FiltroInvalidoException e = assertThrows(FiltroInvalidoException.class, () -> Agrupacion.de(malo));
            assertEquals("Agrupa por producto o por vendedor.", e.getMessage());
        }
    }

    @Test
    void agruparSeNormalizaSinDependerDeLaLocalidad() {
        Locale anterior = Locale.getDefault();
        try {
            // En turco, «I».toLowerCase() es «ı» (sin punto): con la localidad por omisión «PRODUCTO» y «VENDEDOR»
            // no se leerían bien si el código no usara Locale.ROOT.
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(Agrupacion.PRODUCTO, Agrupacion.de("PRODUCTO"));
            assertEquals(Agrupacion.VENDEDOR, Agrupacion.de("VENDEDOR"));
        } finally {
            Locale.setDefault(anterior);
        }
    }
}

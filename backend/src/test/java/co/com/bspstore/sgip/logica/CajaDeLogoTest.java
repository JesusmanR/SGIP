package co.com.bspstore.sgip.logica;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CajaDeLogoTest {

    private static final float ANCHO_RECIBO = CajaDeLogo.mm(50);
    private static final float ALTO_RECIBO = CajaDeLogo.mm(20);
    private static final float TOLERANCIA = 0.01f;

    @Test
    void milimetrosSePasanAPuntosDePdf() {
        assertEquals(72f, CajaDeLogo.mm(25.4f), TOLERANCIA);
    }

    @ParameterizedTest(name = "{0}x{1} px")
    @CsvSource({"400,400", "400,40", "40,400", "40,20"})
    void elLogoCabeEnLaCajaTocaUnLadoYConservaLaProporcion(int anchoPx, int altoPx) {
        CajaDeLogo caja = CajaDeLogo.encajar(anchoPx, altoPx, ANCHO_RECIBO, ALTO_RECIBO);

        assertTrue(caja.ancho() <= ANCHO_RECIBO + TOLERANCIA, "ancho " + caja.ancho());
        assertTrue(caja.alto() <= ALTO_RECIBO + TOLERANCIA, "alto " + caja.alto());
        boolean tocaUnLado = Math.abs(caja.ancho() - ANCHO_RECIBO) < TOLERANCIA
                || Math.abs(caja.alto() - ALTO_RECIBO) < TOLERANCIA;
        assertTrue(tocaUnLado, "no toca ningún lado de la caja: " + caja);
        assertEquals((float) anchoPx / altoPx, caja.ancho() / caja.alto(), TOLERANCIA);
    }

    @Test
    void unLogoDiminutoSeAmpliaHastaLaCaja() {
        // 40x20 px es justo la proporción 2:1; llena el alto de 20 mm y queda en 40 mm de ancho.
        CajaDeLogo caja = CajaDeLogo.encajar(40, 20, ANCHO_RECIBO, ALTO_RECIBO);

        assertEquals(ALTO_RECIBO, caja.alto(), TOLERANCIA);
        assertEquals(CajaDeLogo.mm(40), caja.ancho(), TOLERANCIA);
    }

    @ParameterizedTest(name = "{0}x{1} px")
    @CsvSource({"0,100", "100,0", "0,0", "-5,100", "100,-5"})
    void unLadoSinTamanoSeRechaza(int anchoPx, int altoPx) {
        assertThrows(IllegalArgumentException.class,
                () -> CajaDeLogo.encajar(anchoPx, altoPx, ANCHO_RECIBO, ALTO_RECIBO));
    }
}

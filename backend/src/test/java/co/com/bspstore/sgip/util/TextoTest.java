package co.com.bspstore.sgip.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class TextoTest {

    private static final String EMOJI = "😀"; // un par sustituto: dos char

    @Test
    void unTextoQueCabeSeDevuelveIgual() {
        String texto = "a".repeat(120);

        assertSame(texto, Texto.recortar(texto, 120));
    }

    @Test
    void unTextoMasLargoSeCortaAlMaximo() {
        assertEquals("a".repeat(120), Texto.recortar("a".repeat(121), 120));
    }

    @Test
    void nuloSigueSiendoNulo() {
        assertNull(Texto.recortar(null, 120));
    }

    @Test
    void noPartePorLaMitadUnParSustitutoEnLaPosicion120() {
        String texto = "a".repeat(119) + EMOJI + "zzz"; // el emoji ocupa los índices 119 y 120

        String recortado = Texto.recortar(texto, 120);

        assertEquals("a".repeat(119), recortado);
    }

    @Test
    void conservaUnParSustitutoQueTerminaJustoEnElMaximo() {
        String texto = "a".repeat(118) + EMOJI + "zzz"; // el emoji ocupa 118 y 119

        assertEquals("a".repeat(118) + EMOJI, Texto.recortar(texto, 120));
    }

    @Test
    void oNuloRecortaLosEspaciosYConvierteElVacioEnNulo() {
        assertEquals("Bucaramanga", Texto.oNulo("  Bucaramanga "));
        assertNull(Texto.oNulo("   "));
        assertNull(Texto.oNulo(""));
        assertNull(Texto.oNulo(null));
    }
}

package co.com.bspstore.sgip.logica;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La clave del enlace del catálogo: 32 caracteres de base64url, que nadie puede adivinar. */
class GeneradorDeClaveTest {

    private static final Pattern FORMA = Pattern.compile("[A-Za-z0-9_-]{32}");

    @Test
    void milClavesSonDistintasYTodasTienenLaForma() {
        GeneradorDeClave generador = new GeneradorDeClave();
        Set<String> vistas = new HashSet<>();

        for (int i = 0; i < 1_000; i++) {
            String clave = generador.nueva();
            assertTrue(FORMA.matcher(clave).matches(), "no tiene la forma esperada: " + clave);
            vistas.add(clave);
        }

        assertEquals(1_000, vistas.size());
    }
}

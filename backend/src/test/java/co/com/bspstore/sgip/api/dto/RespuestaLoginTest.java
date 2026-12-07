package co.com.bspstore.sgip.api.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RespuestaLoginTest {

    @Test
    void laRespuestaNoImprimeElToken() {
        var respuesta = new RespuestaLogin("token-secreto-123", 7, "Ana", "ana@tienda.co", "VENDEDOR", false);

        String texto = respuesta.toString();

        assertFalse(texto.contains("token-secreto-123"));
        // El resto de los campos sigue siendo útil para un registro de depuración.
        assertTrue(texto.contains("ana@tienda.co") || texto.contains("RespuestaLogin"));
    }
}

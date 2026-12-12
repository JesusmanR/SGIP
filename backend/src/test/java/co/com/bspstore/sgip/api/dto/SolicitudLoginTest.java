package co.com.bspstore.sgip.api.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class SolicitudLoginTest {

    @Test
    void laSolicitudNoImprimeLaContrasena() {
        String texto = new SolicitudLogin("ana@tienda.co", "Clave2026secreta").toString();

        assertFalse(texto.contains("Clave2026secreta"));
    }
}

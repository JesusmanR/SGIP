package co.com.bspstore.sgip.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** El texto escrito por una persona como literal de un {@code LIKE}: sus comodines valen por sí mismos. */
class ComodinesTest {

    @Test
    void elPorcentajeElGuionBajoYLaBarraSeEscapan() {
        assertEquals("50\\%", Comodines.escapar("50%"));
        assertEquals("a\\_b", Comodines.escapar("a_b"));
        assertEquals("a\\\\b", Comodines.escapar("a\\b"));
    }

    @Test
    void laBarraSeEscapaPrimeroYNoSeDuplicaLoYaEscapado() {
        // «\%» escrito por la persona son dos caracteres literales: la barra y el porcentaje.
        assertEquals("\\\\\\%", Comodines.escapar("\\%"));
    }

    @Test
    void unTextoSinComodinesQuedaIgual() {
        assertEquals("Arroz 1kg", Comodines.escapar("Arroz 1kg"));
        assertEquals("", Comodines.escapar(""));
    }
}

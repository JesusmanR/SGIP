package co.com.bspstore.sgip.datos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * El comodín de la búsqueda pública se arma en un solo sitio y escapa lo que el comprador teclea: un «%» o un
 * «_» buscan esos caracteres y no «todo». La búsqueda real contra la base la cubre {@code VitrinaConBaseTest}.
 */
class ConsultaVitrinaTest {

    @Test
    void sinTextoNoHayFiltro() {
        assertNull(ConsultaVitrina.patronDe(null));
        assertNull(ConsultaVitrina.patronDe(""));
        assertNull(ConsultaVitrina.patronDe("   "));
    }

    @Test
    void elTextoVaEntreComodinesYSinEspaciosEnLosBordes() {
        assertEquals("%filtro de aceite%", ConsultaVitrina.patronDe("  filtro de aceite "));
    }

    @Test
    void losComodinesDelUsuarioSeEscapan() {
        assertEquals("%100\\%\\_x%", ConsultaVitrina.patronDe("100%_x"));
        assertEquals("%a\\\\b%", ConsultaVitrina.patronDe("a\\b"));
        assertEquals("%\\%%", ConsultaVitrina.patronDe("%"));
    }
}

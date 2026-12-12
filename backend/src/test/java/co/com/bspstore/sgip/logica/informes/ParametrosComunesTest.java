package co.com.bspstore.sgip.logica.informes;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Lo que los cuatro informes comparten de los parámetros: el tamaño y el número de la página y el rótulo del filtro
 * de categoría. Sin base. El tamaño y la página son {@code int}: un valor ausente en la dirección llega como 0 (el
 * controlador pone el valor por omisión), así que «null» no existe aquí.
 */
class ParametrosComunesTest {

    @Test
    void losLimitesSonLosDeLaSpec() {
        assertEquals(50, ParametrosComunes.TAMANO_POR_OMISION);
        assertEquals(200, ParametrosComunes.TAMANO_MAXIMO);
    }

    @Test
    void tamanoQueNoEsPositivoUsaElTamanoPorOmision() {
        assertEquals(50, ParametrosComunes.tamano(0));
        assertEquals(50, ParametrosComunes.tamano(-1));
        assertEquals(50, ParametrosComunes.tamano(Integer.MIN_VALUE));
    }

    @Test
    void tamanoPositivoSeRespetaHastaElTope() {
        assertEquals(1, ParametrosComunes.tamano(1));
        assertEquals(50, ParametrosComunes.tamano(50));
        assertEquals(199, ParametrosComunes.tamano(199));
        assertEquals(200, ParametrosComunes.tamano(200));
    }

    @Test
    void tamanoMayorQueElTopeSeAcota() {
        assertEquals(200, ParametrosComunes.tamano(201));
        assertEquals(200, ParametrosComunes.tamano(Integer.MAX_VALUE));
    }

    @Test
    void paginaNegativaEsLaPrimera() {
        assertEquals(0, ParametrosComunes.pagina(-1));
        assertEquals(0, ParametrosComunes.pagina(Integer.MIN_VALUE));
    }

    @Test
    void paginaNoNegativaSeRespeta() {
        assertEquals(0, ParametrosComunes.pagina(0));
        assertEquals(7, ParametrosComunes.pagina(7));
        assertEquals(Integer.MAX_VALUE, ParametrosComunes.pagina(Integer.MAX_VALUE));
    }

    @Test
    void sinCategoriaElRotuloEsTodasYNoConsultaElNombre() {
        assertEquals("Todas", ParametrosComunes.rotuloDeCategoria(null, id -> {
            throw new AssertionError("no debe buscar el nombre sin filtro");
        }));
    }

    @Test
    void conCategoriaElRotuloEsSuNombreOCategoriaNumero() {
        assertEquals("Aseo", ParametrosComunes.rotuloDeCategoria(4, id -> Optional.of("Aseo")));
        assertEquals("Categoría 9", ParametrosComunes.rotuloDeCategoria(9, id -> Optional.empty()));
    }
}

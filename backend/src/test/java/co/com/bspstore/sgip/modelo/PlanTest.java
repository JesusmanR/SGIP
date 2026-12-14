package co.com.bspstore.sgip.modelo;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El catálogo de planes es la fuente de verdad de lo que la landing promete (spec de planes, §1). Estas
 * cifras están escritas a propósito en la prueba y no derivadas de la enumeración: si alguien las cambia
 * en {@link Plan}, esta prueba falla y obliga a decidir si también cambia lo que se vende.
 */
class PlanTest {

    @Test
    void cifrasDeLaLanding() {
        assertEquals(2, Plan.EMPRENDE.maxUsuarios());
        assertEquals(5, Plan.CRECE.maxUsuarios());
        assertEquals(15, Plan.PRO.maxUsuarios());

        assertEquals(1000, Plan.EMPRENDE.maxProductos().getAsInt());
        assertEquals(5000, Plan.CRECE.maxProductos().getAsInt());
        assertTrue(Plan.PRO.maxProductos().isEmpty(), "Pro no tiene tope de productos");
    }

    @Test
    void losNombresSonLosQueSeMuestran() {
        assertEquals("Emprende", Plan.EMPRENDE.nombre());
        assertEquals("Crece", Plan.CRECE.nombre());
        assertEquals("Pro", Plan.PRO.nombre());
    }

    @Test
    void funcionesPorPlan() {
        for (Funcion f : Funcion.values()) {
            assertFalse(Plan.EMPRENDE.incluye(f), "Emprende no incluye " + f);
            assertTrue(Plan.PRO.incluye(f), "Pro incluye " + f);
        }
        assertTrue(Plan.CRECE.incluye(Funcion.IMPORTAR_PRECIOS));
        assertTrue(Plan.CRECE.incluye(Funcion.INFORMES));
        assertTrue(Plan.CRECE.incluye(Funcion.DOMICILIOS));
        assertTrue(Plan.CRECE.incluye(Funcion.ENCARGOS));
        assertFalse(Plan.CRECE.incluye(Funcion.ORDENES_COMPRA));
        assertFalse(Plan.CRECE.incluye(Funcion.CATALOGO_QR));
        assertTrue(Plan.PRO.incluye(Funcion.CATALOGO_QR));
    }

    @Test
    void elPlanMinimoDeCadaFuncion() {
        assertEquals(Plan.PRO, Funcion.ORDENES_COMPRA.planMinimo());
        assertEquals(Plan.PRO, Funcion.CATALOGO_QR.planMinimo());
        assertEquals(Plan.CRECE, Funcion.IMPORTAR_PRECIOS.planMinimo());
        assertEquals(Plan.CRECE, Funcion.INFORMES.planMinimo());
        assertEquals(Plan.CRECE, Funcion.DOMICILIOS.planMinimo());
        assertEquals(Plan.CRECE, Funcion.ENCARGOS.planMinimo());
    }

    @Test
    void elPlanMinimoSiempreIncluyeLaFuncion() {
        for (Funcion f : Funcion.values()) {
            assertTrue(f.planMinimo().incluye(f));
        }
    }

    @Test
    void losTextosParaLosMensajes() {
        assertEquals("importar listas de precios", Funcion.IMPORTAR_PRECIOS.texto());
        assertEquals("informes en Excel", Funcion.INFORMES.texto());
        assertEquals("domicilios", Funcion.DOMICILIOS.texto());
        assertEquals("encargos", Funcion.ENCARGOS.texto());
        assertEquals("órdenes de compra", Funcion.ORDENES_COMPRA.texto());
        assertEquals("catálogo con código QR", Funcion.CATALOGO_QR.texto());
    }

    @Test
    void deTextoReconoceLosTresPlanesSinMirarMayusculas() {
        assertEquals(Optional.of(Plan.CRECE), Plan.de("crece"));
        assertEquals(Optional.of(Plan.EMPRENDE), Plan.de("EMPRENDE"));
        assertEquals(Optional.of(Plan.PRO), Plan.de(" Pro "));
    }

    @Test
    void deTextoDesconocidoOVacioNoDevuelveNada() {
        assertEquals(Optional.empty(), Plan.de("BASICO"));
        assertEquals(Optional.empty(), Plan.de("OPERADOR"));
        assertEquals(Optional.empty(), Plan.de(""));
        assertEquals(Optional.empty(), Plan.de(null));
    }
}

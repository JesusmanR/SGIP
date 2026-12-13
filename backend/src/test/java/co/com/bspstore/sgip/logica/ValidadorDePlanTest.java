package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La puerta de cada punto de entrada (spec de planes y límites, §4.3): decide con el plan efectivo, no con
 * el guardado, y su mensaje sale de la plantilla de la especificación tal cual.
 */
class ValidadorDePlanTest {

    private static final int EMPRESA = 4;

    @Test
    void emprendeNoIncluyeNingunaFuncion() {
        ValidadorDePlan validador = PlanDePrueba.validador(Plan.EMPRENDE);

        for (Funcion f : Funcion.values()) {
            assertFalse(validador.incluye(EMPRESA, f), f.name());
            assertThrows(PlanNoIncluyeException.class, () -> validador.exigir(EMPRESA, f), f.name());
        }
    }

    @Test
    void creceIncluyeLasCuatroPrimerasPeroNoLasOrdenesDeCompra() {
        ValidadorDePlan validador = PlanDePrueba.validador(Plan.CRECE);

        assertDoesNotThrow(() -> validador.exigir(EMPRESA, Funcion.IMPORTAR_PRECIOS));
        assertDoesNotThrow(() -> validador.exigir(EMPRESA, Funcion.INFORMES));
        assertDoesNotThrow(() -> validador.exigir(EMPRESA, Funcion.DOMICILIOS));
        assertDoesNotThrow(() -> validador.exigir(EMPRESA, Funcion.ENCARGOS));
        assertTrue(validador.incluye(EMPRESA, Funcion.ENCARGOS));
        assertFalse(validador.incluye(EMPRESA, Funcion.ORDENES_COMPRA));
        assertThrows(PlanNoIncluyeException.class, () -> validador.exigir(EMPRESA, Funcion.ORDENES_COMPRA));
    }

    @Test
    void proIncluyeTodo() {
        ValidadorDePlan validador = PlanDePrueba.validador(Plan.PRO);

        for (Funcion f : Funcion.values()) {
            assertDoesNotThrow(() -> validador.exigir(EMPRESA, f), f.name());
        }
    }

    /** Review Focus 1: la prueba vigente rige como Pro aunque la suscripción diga Emprende. */
    @Test
    void conLaPruebaVigenteSePuedeTodoAunqueElPlanGuardadoSeaEmprende() {
        ValidadorDePlan validador = PlanDePrueba.validadorEnPrueba(Plan.EMPRENDE);

        for (Funcion f : Funcion.values()) {
            assertDoesNotThrow(() -> validador.exigir(EMPRESA, f), f.name());
            assertTrue(validador.incluye(EMPRESA, f), f.name());
        }
    }

    @Test
    void laExcepcionTraeElPlanLaFuncionYElMensajeDeLaPlantilla() {
        ValidadorDePlan validador = PlanDePrueba.validador(Plan.EMPRENDE);

        PlanNoIncluyeException e = assertThrows(PlanNoIncluyeException.class,
                () -> validador.exigir(EMPRESA, Funcion.INFORMES));

        assertEquals(Plan.EMPRENDE, e.plan());
        assertEquals(Funcion.INFORMES, e.funcion());
        assertEquals("Tu plan Emprende no incluye informes en Excel. Está disponible desde el plan Crece.",
                e.getMessage());
    }

    @Test
    void elMensajeDeLasOrdenesDeCompraNombraElPlanPro() {
        ValidadorDePlan validador = PlanDePrueba.validador(Plan.CRECE);

        PlanNoIncluyeException e = assertThrows(PlanNoIncluyeException.class,
                () -> validador.exigir(EMPRESA, Funcion.ORDENES_COMPRA));

        assertEquals("Tu plan Crece no incluye órdenes de compra. Está disponible desde el plan Pro.",
                e.getMessage());
    }
}

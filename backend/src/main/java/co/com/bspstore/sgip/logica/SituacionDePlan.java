package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SolicitudDePlan;

/**
 * El plan de una empresa en este momento, leído de una sola vez: el guardado, si está en su prueba gratuita
 * vigente y la solicitud de otro plan que espera a la plataforma (nula si no hay).
 */
public record SituacionDePlan(Plan actual, boolean enPrueba, SolicitudDePlan solicitud) {

    /** El plan que se hace cumplir ahora: Pro con la prueba vigente y el guardado en otro caso. */
    public Plan efectivo() {
        return enPrueba ? Plan.PRO : actual;
    }
}

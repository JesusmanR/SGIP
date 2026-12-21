package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SolicitudDePlan;

/**
 * El plan de una empresa en este momento, leído de una sola vez: el guardado, si está en su prueba gratuita
 * vigente, si le falta elegir con cuál plan seguir y la solicitud que espera a la plataforma (nula si no hay).
 *
 * {@code porElegir} no es {@code enPrueba}: también es cierto con la prueba vencida, cuando la empresa todavía no se
 * ha activado y el plan guardado es solo el que le tocó al nacer.
 */
public record SituacionDePlan(Plan actual, boolean enPrueba, boolean porElegir, SolicitudDePlan solicitud) {

    /** El plan que se hace cumplir ahora: Pro con la prueba vigente y el guardado en otro caso. */
    public Plan efectivo() {
        return enPrueba ? Plan.PRO : actual;
    }
}

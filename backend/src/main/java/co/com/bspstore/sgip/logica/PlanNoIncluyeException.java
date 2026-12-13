package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;

/**
 * El plan de la empresa no incluye lo que se quiere crear (spec de planes y límites, §4.3).
 *
 * Es una excepción propia y no un {@code AccessDeniedException} a propósito: el manejador genérico de
 * permisos contesta un 403 con un texto fijo, y aquí la pantalla necesita saber qué función falta y desde
 * qué plan para ofrecer «Ver planes». Quien la lanza es {@link ValidadorDePlan}; {@code ManejadorErrores}
 * la responde con 403, {@code codigo = PLAN_NO_INCLUYE}, {@code funcion} y {@code planMinimo}.
 *
 * El mensaje es la plantilla de la especificación tal cual: «Tu plan Emprende no incluye informes en
 * Excel. Está disponible desde el plan Crece.»
 */
public class PlanNoIncluyeException extends RuntimeException {

    private final Plan plan;
    private final Funcion funcion;

    /**
     * @param plan    el plan que rige hoy para la empresa (el efectivo, no el guardado)
     * @param funcion lo que no incluye
     */
    public PlanNoIncluyeException(Plan plan, Funcion funcion) {
        super("Tu plan " + plan.nombre() + " no incluye " + funcion.texto()
                + ". Está disponible desde el plan " + funcion.planMinimo().nombre() + ".");
        this.plan = plan;
        this.funcion = funcion;
    }

    public Plan plan() {
        return plan;
    }

    public Funcion funcion() {
        return funcion;
    }
}

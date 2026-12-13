package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import org.springframework.stereotype.Service;

/**
 * La puerta de cada punto donde se crea algo que un plan puede no incluir (spec de planes y límites, §4.3).
 *
 * Decide con el plan <em>efectivo</em> ({@link ServicioPlan#planEfectivo}): con la prueba gratuita vigente
 * todo se puede aunque la suscripción diga Emprende. Solo se llama al <b>crear</b>; leer, entregar, cobrar y
 * recibir lo que ya existe nunca pasan por aquí, porque bajar de plan no debe dejar a nadie con un pedido a
 * medias.
 *
 * No es transaccional y no escribe: lee dos filas de la plataforma, así que se puede llamar dentro o fuera
 * de una transacción (la fachada de ventas, que no puede abrir una, también la usa).
 */
@Service
public class ValidadorDePlan {

    private final ServicioPlan planes;

    public ValidadorDePlan(ServicioPlan planes) {
        this.planes = planes;
    }

    /**
     * @throws PlanNoIncluyeException si el plan que rige hoy para la empresa no trae la función
     */
    public void exigir(Integer empresaId, Funcion funcion) {
        Plan plan = planes.planEfectivo(empresaId);
        if (!plan.incluye(funcion)) {
            throw new PlanNoIncluyeException(plan, funcion);
        }
    }

    /** Lo mismo sin lanzar, para quien debe decidir otra cosa cuando falta (los encargos de una venta). */
    public boolean incluye(Integer empresaId, Funcion funcion) {
        return planes.planEfectivo(empresaId).incluye(funcion);
    }
}

package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Lo que la pantalla necesita para mostrar el plan de la empresa: cuál contrató, cuál rige hoy, qué trae y
 * cuánto lleva usado (spec de planes y límites, §4.5). Solo lo lleva {@code GET /api/v1/empresa}.
 *
 * {@code actual} es el plan guardado en la suscripción y {@code efectivo} el que rige ahora: con la prueba
 * gratuita vigente ({@code enPrueba}) el efectivo es Pro aunque el guardado sea otro. {@code porElegir} dice que
 * la empresa sigue en estado de prueba, vigente o vencida: todavía no contrató nada y {@code actual} es solo el plan
 * con el que nació, de modo que la pantalla no lo presenta como suyo y puede pedir cualquiera de los tres.
 * {@code funciones} y
 * {@code limites} son los del plan EFECTIVO, que es lo que el servidor hace cumplir. Un tope de productos nulo
 * significa «sin límite». {@code solicitado} y {@code solicitadoEn} son nulos mientras no haya una solicitud
 * pendiente.
 *
 * Los nombres de las funciones y de los planes son los de las enumeraciones; el texto para la pantalla
 * («Crece», «importar listas de precios») lo arma el front.
 */
public record MiPlan(
        Plan actual,
        Plan efectivo,
        boolean enPrueba,
        boolean porElegir,
        List<Funcion> funciones,
        Limites limites,
        Uso uso,
        Plan solicitado,
        LocalDateTime solicitadoEn
) {

    /** Lo que el plan efectivo permite: usuarios activos y productos activos (nulo = sin tope). */
    public record Limites(int usuarios, Integer productos) {}

    /** Lo que la empresa lleva hoy: usuarios activos y productos activos. */
    public record Uso(long usuarios, long productos) {}
}

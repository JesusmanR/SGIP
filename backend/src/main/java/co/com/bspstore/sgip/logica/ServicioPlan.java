package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SuscripcionDePlan;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Qué plan rige hoy para una empresa (spec de planes y límites, §4.1).
 *
 * Hay dos respuestas y no conviene confundirlas. {@link #planGuardado} es lo que dice la suscripción: lo
 * que se cobrará cuando termine la prueba y lo que muestra «Mi plan». {@link #planEfectivo} es lo que el
 * servidor hace cumplir ahora: con la prueba gratuita vigente el negocio usa todo como Pro, para que
 * conozca el producto completo antes de elegir.
 *
 * «En prueba» es la regla de {@code FiltroEmpresaActiva} y no otra: {@code empresas.estado} (no el de la
 * suscripción) es PRUEBA y {@link VigenciaDePrueba#permiteEscritura} lo permite, o sea que {@code
 * fin_prueba} es el último día incluido. Se reutiliza esa clase a propósito: si aquí se escribiera la
 * fecha a mano, el filtro podría dejar escribir un día en que este servicio ya negara el plan, o al revés.
 *
 * Una prueba vencida o una empresa desactivada ya están en modo consulta por el filtro y no escriben;
 * aquí simplemente vuelve a regir el plan guardado.
 */
@Service
public class ServicioPlan {

    private final RepositorioPlataforma plataforma;
    private final Clock reloj;

    public ServicioPlan(RepositorioPlataforma plataforma, Clock reloj) {
        this.plataforma = plataforma;
        this.reloj = reloj;
    }

    /**
     * El plan de la suscripción. Sin fila o con un texto que no sea de los tres, Emprende: es el más
     * restrictivo, de modo que un dato roto nunca regala funciones.
     */
    public Plan planGuardado(Integer empresaId) {
        return plataforma.planDe(empresaId)
                .flatMap(Plan::de)
                .orElse(Plan.EMPRENDE);
    }

    /** El plan que se hace cumplir ahora: Pro con la prueba vigente y el guardado en otro caso. */
    public Plan planEfectivo(Integer empresaId) {
        return enPrueba(empresaId) ? Plan.PRO : planGuardado(empresaId);
    }

    /** Si la empresa está en su prueba gratuita y todavía no venció, con la misma regla del filtro de escritura. */
    public boolean enPrueba(Integer empresaId) {
        EstadoEmpresa estado = plataforma.estadoDe(empresaId).orElse(null);
        if (estado != EstadoEmpresa.PRUEBA) {
            return false;
        }
        LocalDate finPrueba = plataforma.finDePruebaDe(empresaId).orElse(null);
        return enPrueba(estado, finPrueba, reloj.instant());
    }

    /**
     * El plan guardado, si está en prueba, si le falta elegir y la solicitud pendiente con UNA sola lectura a la
     * base, para lo que se arma en cada carga de página («Mi plan»). Es la misma decisión que {@link #planGuardado} y
     * {@link #enPrueba}, que siguen siendo las de quien solo necesita una de las dos respuestas. Sin suscripción:
     * Emprende, sin prueba, nada por elegir y sin solicitud.
     */
    public SituacionDePlan situacionDe(Integer empresaId) {
        SuscripcionDePlan s = plataforma.suscripcionDe(empresaId).orElse(null);
        if (s == null) {
            return new SituacionDePlan(Plan.EMPRENDE, false, false, null);
        }
        boolean enPrueba = enPrueba(s.estadoEmpresa(), s.finPrueba(), reloj.instant());
        // Por elegir es el estado solo, sin mirar la fecha: una prueba vencida sigue sin haber contratado nada.
        boolean porElegir = s.estadoEmpresa() == EstadoEmpresa.PRUEBA;
        return new SituacionDePlan(Plan.de(s.plan()).orElse(Plan.EMPRENDE), enPrueba, porElegir, s.solicitud());
    }

    /**
     * El plan que rige para una empresa con estos datos, sin leer nada: Pro si está en su prueba vigente y, si no, el
     * plan guardado (Emprende si el texto no es de los tres). Es la regla de {@link #planEfectivo} y de
     * {@link #situacionDe} escrita una sola vez, para quien ya trae la fila de la empresa y su suscripción, como la
     * puerta del catálogo público: ahí una sola consulta trae todo y no hay sesión de la que sacar el identificador.
     *
     * Una prueba vencida o una empresa desactivada devuelven el plan guardado: que además estén en modo consulta
     * es otra pregunta, de {@link VigenciaDePrueba#permiteEscritura}.
     */
    static Plan efectivo(EstadoEmpresa estado, LocalDate finPrueba, String planGuardado, Instant ahora) {
        return enPrueba(estado, finPrueba, ahora) ? Plan.PRO : Plan.de(planGuardado).orElse(Plan.EMPRENDE);
    }

    /** «En prueba» como lo entiende el filtro de escritura: la empresa está en PRUEBA y {@code finPrueba} no pasó. */
    private static boolean enPrueba(EstadoEmpresa estado, LocalDate finPrueba, Instant ahora) {
        return estado == EstadoEmpresa.PRUEBA && VigenciaDePrueba.permiteEscritura(estado, finPrueba, ahora);
    }
}

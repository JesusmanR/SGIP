package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.MiPlan;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.ProductoRepositorio;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.modelo.AccionPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SolicitudDePlan;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * El plan de la empresa visto desde dentro de ella: qué trae, cuánto lleva usado y pedir otro (spec de planes
 * y límites, §4.5).
 *
 * Pedir un plan no lo cambia: solo deja la solicitud a la vista de la plataforma, que es quien lo cambia
 * ({@code ServicioPlataforma}, al cambiarlo o al activar la empresa). No hay pagos.
 */
@Service
public class ServicioMiPlan {

    private final ServicioPlan planes;
    private final RepositorioPlataforma plataforma;
    private final UsuarioRepositorio usuarios;
    private final ProductoRepositorio productos;
    private final Clock reloj;

    public ServicioMiPlan(ServicioPlan planes, RepositorioPlataforma plataforma, UsuarioRepositorio usuarios,
                          ProductoRepositorio productos, Clock reloj) {
        this.planes = planes;
        this.plataforma = plataforma;
        this.usuarios = usuarios;
        this.productos = productos;
        this.reloj = reloj;
    }

    /**
     * El plan de la empresa: el guardado, el que rige, si está en prueba, si le falta elegir, lo que ese
     * plan trae y permite, lo que lleva usado y la solicitud pendiente. Funciones y límites son los del plan
     * EFECTIVO (con la prueba vigente, los de Pro), porque es lo que el servidor hace cumplir hoy.
     */
    @Transactional(readOnly = true)
    public MiPlan de(Integer empresaId) {
        // Una sola lectura para el plan, la prueba y la solicitud: esto corre en cada carga de página.
        SituacionDePlan situacion = planes.situacionDe(empresaId);
        Plan efectivo = situacion.efectivo();
        List<Funcion> funciones = Arrays.stream(Funcion.values()).filter(efectivo::incluye).toList();
        MiPlan.Limites limites = new MiPlan.Limites(efectivo.maxUsuarios(),
                efectivo.maxProductos().isPresent() ? efectivo.maxProductos().getAsInt() : null);
        MiPlan.Uso uso = new MiPlan.Uso(usuarios.countByEmpresaIdAndActivoTrue(empresaId),
                productos.countByEmpresaIdAndActivoTrue(empresaId));
        SolicitudDePlan solicitud = situacion.solicitud();
        return new MiPlan(situacion.actual(), efectivo, situacion.enPrueba(), situacion.porElegir(), funciones,
                limites, uso,
                solicitud == null ? null : solicitud.plan(), solicitud == null ? null : solicitud.en());
    }

    /**
     * El administrador de la sesión pide un plan para su empresa. Una segunda solicitud reemplaza a la primera.
     *
     * Con la empresa en estado PRUEBA, vigente o vencida, se puede pedir cualquiera de los tres, también el
     * guardado: nadie lo eligió, es el que le tocó al nacer, y sin esto quien se registra solo nunca podría quedarse
     * con Emprende. Ya activada (o desactivada), pedir el que tiene es un 400.
     *
     * Toma primero la fila de la suscripción ({@code FOR UPDATE}) y solo bloquea y actualiza esa tabla; de la
     * empresa lee el estado sin bloquear, y al anotar en la bitácora la llave foránea la toma compartida. Es el mismo
     * orden de quien crea un usuario o un producto (la suscripción y después la empresa), de modo que no se abrazan.
     * La bitácora anota al administrador, su empresa y el plan pedido.
     */
    @Transactional
    public void solicitar(Plan plan) {
        // 1. Quién pide y para cuál empresa: siempre los de la sesión, nunca los del cuerpo.
        Integer empresaId = ContextoEmpresa.empresaActual();
        Integer usuarioId = ContextoEmpresa.actual().map(UsuarioAutenticado::usuarioId).orElseThrow();

        // 2. El turno de la suscripción antes de leer o escribir nada.
        plataforma.bloquearSuscripcion(empresaId);

        // 3. Fuera de la prueba no se pide lo que ya se tiene. El estado se lee con el turno tomado: si la plataforma
        // estaba activando la empresa, aquí ya se ve activa.
        boolean porElegir = plataforma.estadoDe(empresaId).filter(EstadoEmpresa.PRUEBA::equals).isPresent();
        Plan guardado = planes.planGuardado(empresaId);
        if (!porElegir && guardado == plan) {
            throw new PlanSolicitadoInvalidoException("Ya tienes el plan " + guardado.nombre() + ".");
        }

        // 4. Se guarda la solicitud (reemplaza la anterior) y se anota.
        int escritas = plataforma.guardarSolicitudDePlan(empresaId, plan, LocalDateTime.now(reloj.withZone(Hoy.ZONA)));
        if (escritas == 0) {
            throw new RecursoNoEncontradoException("Tu empresa no tiene una suscripción.");
        }
        plataforma.registrar(usuarioId, empresaId, AccionPlataforma.SOLICITUD_PLAN,
                "suscripciones", "plan", String.valueOf(empresaId), null, plan.name(), null);
    }
}

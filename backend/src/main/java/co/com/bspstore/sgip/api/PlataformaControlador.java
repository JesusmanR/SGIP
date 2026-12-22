package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.EmpresaEnPlataforma;
import co.com.bspstore.sgip.api.dto.SolicitudActivacion;
import co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa;
import co.com.bspstore.sgip.api.dto.SolicitudCambioEstado;
import co.com.bspstore.sgip.api.dto.SolicitudCambioPlan;
import co.com.bspstore.sgip.api.dto.SolicitudIdentidad;
import co.com.bspstore.sgip.api.dto.UsuarioEnPlataforma;
import co.com.bspstore.sgip.logica.RecursoNoEncontradoException;
import co.com.bspstore.sgip.logica.ServicioPlataforma;
import co.com.bspstore.sgip.modelo.Plan;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * El ciclo de vida de las empresas, para el super administrador
 * (RF-01 a RF-03).
 *
 * La anotación de rol está en la clase y no en cada método. En los demás
 * controladores va método a método porque conviven operaciones de
 * vendedor y de administrador; aquí no hay ninguna que alguien distinto
 * del super administrador deba poder hacer, de modo que ponerla arriba
 * cierra también los métodos que alguien añada mañana sin acordarse.
 *
 * Lo que este controlador no expone, y es la otra mitad de la RN-17:
 * nada de los datos operativos de las empresas. No hay forma de llegar
 * desde aquí al catálogo, al inventario ni a las ventas de un comercio,
 * y los servicios que los sirven piden la empresa al contexto de la
 * sesión, que para un usuario de plataforma está vacío y rechaza con
 * 403. El super administrador administra comercios; no entra en ellos.
 */
@RestController
@RequestMapping("/api/v1/plataforma/empresas")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PlataformaControlador {

    private final ServicioPlataforma servicio;

    public PlataformaControlador(ServicioPlataforma servicio) {
        this.servicio = servicio;
    }

    /** Todas las empresas de la plataforma con su estado. */
    @GetMapping
    public List<EmpresaEnPlataforma> listar() {
        return servicio.listar();
    }

    /** Una empresa por identificador; 404 si no existe. */
    @GetMapping("/{empresaId}")
    public ResponseEntity<EmpresaEnPlataforma> ver(@PathVariable Integer empresaId) {
        return servicio.buscar(empresaId)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
    }

    /** RF-01. Devuelve 409 si la identificación tributaria ya está registrada. */
    @PostMapping
    public ResponseEntity<EmpresaEnPlataforma> darDeAlta(
            @Valid @RequestBody SolicitudAltaEmpresa solicitud) {
        EmpresaEnPlataforma creada = servicio.darDeAlta(solicitud);
        return ResponseEntity
                .created(URI.create("/api/v1/plataforma/empresas/" + creada.empresaId()))
                .body(creada);
    }

    /**
     * RF-02 y RF-03. Son POST sobre un recurso y no un PUT del estado,
     * por lo mismo que el desbloqueo de usuarios y la desactivación de
     * categorías: son decisiones con nombre, no la escritura de un campo.
     * Un PUT invitaría además a mandar el estado como texto libre, y
     * «CONSULTA» —el nombre que el informe le da al tercer estado— no es
     * el que el esquema conoce.
     *
     * El motivo es opcional en la activación y conviene en la
     * desactivación: es lo que alguien va a leer en la bitácora dentro de
     * seis meses cuando pregunte por qué este comercio dejó de escribir.
     *
     * La activación admite además el plan con el que queda la empresa, el que está viendo quien confirma. Sin él,
     * conserva el guardado.
     */
    @PostMapping("/{empresaId}/activar")
    public ResponseEntity<EmpresaEnPlataforma> activar(
            @PathVariable Integer empresaId,
            @Valid @RequestBody(required = false) SolicitudActivacion solicitud) {
        String motivo = solicitud == null ? null : solicitud.motivo();
        Plan plan = solicitud == null ? null : solicitud.plan();
        return servicio.activar(empresaId, motivo, plan)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
    }

    /**
     * Cambia el NIT o la CC y la razón social de una empresa: lo único que el comercio no puede cambiar
     * por sí mismo. Es un PUT porque sustituye los tres datos de identidad (el motivo no se guarda en la
     * empresa, va a la bitácora), y devuelve la empresa tal como quedó. 404 si no existe, 400 si el
     * documento no tiene el formato o falta el motivo, 409 si otra empresa ya tiene ese número.
     */
    @PutMapping("/{empresaId}/identidad")
    public ResponseEntity<EmpresaEnPlataforma> cambiarIdentidad(
            @PathVariable Integer empresaId,
            @Valid @RequestBody SolicitudIdentidad solicitud) {
        return servicio.cambiarIdentidad(empresaId, solicitud)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
    }

    /**
     * Cambia el plan guardado de la empresa y atiende su solicitud (la limpia). Es un PUT porque sustituye el
     * plan; el motivo es opcional y va a la bitácora. Vale también durante la prueba, y ahí, si es justo el plan que
     * el cliente pidió, la solicitud se conserva hasta activar. 404 si la empresa no
     * existe, 400 si el plan no es uno de los tres.
     */
    @PutMapping("/{empresaId}/plan")
    public ResponseEntity<EmpresaEnPlataforma> cambiarPlan(
            @PathVariable Integer empresaId,
            @Valid @RequestBody SolicitudCambioPlan solicitud) {
        return servicio.cambiarPlan(empresaId, solicitud)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
    }

    /**
     * Quiénes son los usuarios de la empresa y cuáles no pueden entrar hoy, para
     * desbloquear a una persona y no a un número. Sin clave ni hash, y 404 si la
     * empresa no existe.
     */
    @GetMapping("/{empresaId}/usuarios")
    public List<UsuarioEnPlataforma> usuarios(@PathVariable Integer empresaId) {
        return servicio.usuariosDe(empresaId);
    }

    /**
     * Levanta el bloqueo de un usuario de esa empresa (ADR-0028). Es un POST
     * sobre un recurso propio y no un DELETE, como el desbloqueo que hace el
     * administrador de la empresa: nada se borra. 404 si el usuario no es de
     * esa empresa, con el mismo texto que si no existiera.
     */
    @PostMapping("/{empresaId}/usuarios/{usuarioId}/desbloquear")
    public ResponseEntity<Void> desbloquearUsuario(@PathVariable Integer empresaId,
                                                   @PathVariable Integer usuarioId) {
        servicio.desbloquearUsuario(empresaId, usuarioId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Pasa la empresa a DESACTIVADA (modo de consulta, RF-03), con un motivo opcional para la bitácora; 404 si no
     * existe.
     */
    @PostMapping("/{empresaId}/desactivar")
    public ResponseEntity<EmpresaEnPlataforma> desactivar(
            @PathVariable Integer empresaId,
            @Valid @RequestBody(required = false) SolicitudCambioEstado solicitud) {
        return servicio.desactivar(empresaId, SolicitudCambioEstado.motivoDe(solicitud))
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
    }
}

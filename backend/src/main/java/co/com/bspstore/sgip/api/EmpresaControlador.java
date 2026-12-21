package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.api.dto.SolicitudDatosEmpresa;
import co.com.bspstore.sgip.api.dto.SolicitudPlan;
import co.com.bspstore.sgip.logica.ServicioEmpresa;
import co.com.bspstore.sgip.logica.ServicioMiPlan;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Los datos de contacto de la empresa, editados por su administrador.
 *
 * El PUT de los datos y la solicitud de otro plan. {@code GET /api/v1/empresa} y el logo siguen en {@link ImagenControlador}, donde nacieron.
 * El administrador manda únicamente los cinco datos de contacto: cualquier otro campo (el NIT, la razón
 * social, el identificador de una empresa) es un 400 que lo nombra, y la empresa es siempre la de la
 * sesión. El NIT o la CC y la razón social los cambia solo la plataforma
 * ({@code PUT /api/v1/plataforma/empresas/{id}/identidad}).
 */
@RestController
@RequestMapping("/api/v1/empresa")
public class EmpresaControlador {

    private final ServicioEmpresa servicio;
    private final ServicioMiPlan miPlan;

    public EmpresaControlador(ServicioEmpresa servicio, ServicioMiPlan miPlan) {
        this.servicio = servicio;
        this.miPlan = miPlan;
    }

    /** Actualiza los datos de contacto de la empresa de la sesión (solo el administrador). */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PutMapping
    public EmpresaResumen actualizar(@Valid @RequestBody SolicitudDatosEmpresa solicitud) {
        // 1. Rechazar con 400 cualquier campo que no sea de contacto (NIT, razón social, empresa...).
        solicitud.exigirSoloCamposConocidos();
        // 2. Guardar los cinco datos de contacto y devolver la empresa resultante.
        return servicio.actualizarDatos(solicitud);
    }

    /**
     * El administrador pide otro plan para su empresa; 204. No lo cambia: deja la solicitud a la vista de la
     * plataforma. Una segunda solicitud reemplaza la anterior; 400 si el plan no existe o si, fuera de la prueba, es
     * el que ya tiene.
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PostMapping("/plan/solicitud")
    public ResponseEntity<Void> solicitarPlan(@Valid @RequestBody SolicitudPlan solicitud) {
        miPlan.solicitar(solicitud.plan());
        return ResponseEntity.noContent().build();
    }
}

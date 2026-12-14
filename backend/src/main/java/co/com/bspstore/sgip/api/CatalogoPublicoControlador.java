package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.SolicitudCatalogoPublico;
import co.com.bspstore.sgip.logica.ServicioCatalogoPublico;
import co.com.bspstore.sgip.modelo.EstadoCatalogo;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * El catálogo público de la empresa de la sesión visto por su administrador: estado, encender o apagar y
 * cambiar el enlace. Las tres rutas responden 200 con el mismo cuerpo, {@link EstadoCatalogo}.
 *
 * Encender y cambiar el enlace dan 403 {@code PLAN_NO_INCLUYE} sin el plan Pro; apagar no lo exige.
 */
@RestController
@RequestMapping("/api/v1/empresa/catalogo-publico")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class CatalogoPublicoControlador {

    private final ServicioCatalogoPublico servicio;

    public CatalogoPublicoControlador(ServicioCatalogoPublico servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public EstadoCatalogo estado() {
        return servicio.estado();
    }

    @PutMapping
    public EstadoCatalogo cambiarActivo(@Valid @RequestBody SolicitudCatalogoPublico solicitud) {
        return servicio.cambiarActivo(solicitud.activo());
    }

    @PostMapping("/clave")
    public EstadoCatalogo cambiarClave() {
        return servicio.cambiarClave();
    }
}

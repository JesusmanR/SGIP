package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Plan;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * El cambio de plan que hace la plataforma ({@code PUT /api/v1/plataforma/empresas/{id}/plan}). El motivo es
 * opcional y va a la bitácora: 200 es lo que cabe en {@code auditoria_plataforma.motivo}. Se recorta antes
 * de validar, de modo que los espacios de los bordes no cuentan.
 */
public record SolicitudCambioPlan(

        @NotNull(message = "El plan es obligatorio")
        Plan plan,

        @Size(max = 200, message = "El motivo no puede pasar de 200 caracteres")
        String motivo
) {

    public SolicitudCambioPlan {
        motivo = motivo == null ? null : motivo.strip();
    }
}

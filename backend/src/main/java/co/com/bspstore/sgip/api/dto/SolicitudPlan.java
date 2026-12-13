package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Plan;
import jakarta.validation.constraints.NotNull;

/**
 * El plan que el administrador pide ({@code POST /api/v1/empresa/plan/solicitud}). Un texto que no sea de los
 * tres planes ya no llega a esta clase: es un 400 al leer el cuerpo.
 */
public record SolicitudPlan(
        @NotNull(message = "El plan es obligatorio")
        Plan plan
) {}

package co.com.bspstore.sgip.api.dto;

import jakarta.validation.constraints.NotNull;

/** Encender o apagar el catálogo público ({@code PUT /api/v1/empresa/catalogo-publico}). */
public record SolicitudCatalogoPublico(
        @NotNull(message = "Indica si el catálogo está activo")
        Boolean activo
) {}

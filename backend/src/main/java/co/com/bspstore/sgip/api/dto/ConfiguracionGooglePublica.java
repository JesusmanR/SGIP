package co.com.bspstore.sgip.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Lo que el front necesita para pintar el botón de Google ({@code GET /api/v1/auth/google}). El ID de cliente es
 * público por diseño de Google. Nulo, y no ausente, cuando no hay: el front entonces no muestra ningún botón.
 */
public record ConfiguracionGooglePublica(@JsonInclude(JsonInclude.Include.ALWAYS) String clienteId) {
}

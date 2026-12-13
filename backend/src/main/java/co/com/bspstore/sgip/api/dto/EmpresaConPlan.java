package co.com.bspstore.sgip.api.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * La respuesta de {@code GET /api/v1/empresa}: los datos de la empresa de siempre, en la raíz del JSON, más el
 * objeto {@code miPlan}.
 *
 * Es un envoltorio y no un campo más de {@link EmpresaResumen} porque ese resumen también lo devuelven el PUT
 * de «Mi empresa» y los documentos (cotización, recibo), y el plan solo debe salir en esta lectura.
 */
public record EmpresaConPlan(@JsonUnwrapped EmpresaResumen empresa, MiPlan miPlan) {}

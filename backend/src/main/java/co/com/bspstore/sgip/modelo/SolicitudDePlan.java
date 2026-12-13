package co.com.bspstore.sgip.modelo;

import java.time.LocalDateTime;

/**
 * El plan que el administrador de una empresa pidió y la plataforma todavía no atendió
 * ({@code suscripciones.plan_solicitado} y {@code plan_solicitado_en}, V55).
 */
public record SolicitudDePlan(Plan plan, LocalDateTime en) {}

package co.com.bspstore.sgip.modelo;

import java.time.LocalDate;

/**
 * Lo que hace falta de la suscripción y de la empresa para saber qué plan rige hoy, leído de una sola vez:
 * el plan guardado (texto tal cual está en la base), el estado de la EMPRESA (no el de la suscripción), el último
 * día de la prueba y la solicitud de plan pendiente (nula si no hay).
 */
public record SuscripcionDePlan(String plan, EstadoEmpresa estadoEmpresa, LocalDate finPrueba,
                                SolicitudDePlan solicitud) {}

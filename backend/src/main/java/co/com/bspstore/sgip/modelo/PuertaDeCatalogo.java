package co.com.bspstore.sgip.modelo;

import java.time.LocalDate;

/**
 * Lo que la puerta del catálogo público necesita saber de la empresa dueña de una clave, leído de una sola
 * vez: quién es, cómo se llama, dónde está su logo, si publicó el catálogo y lo que hace falta para decidir
 * qué plan rige hoy (el estado de la empresa, el último día de la prueba y el plan guardado, tal cual está en
 * la base).
 *
 * {@code logoRuta} es la ruta interna del archivo: no sale nunca al exterior, solo se usa para leerlo.
 */
public record PuertaDeCatalogo(Integer empresaId, String negocio, String logoRuta, boolean activo,
                               EstadoEmpresa estado, LocalDate finPrueba, String plan) {}

package co.com.bspstore.sgip.modelo;

/**
 * Cómo está el catálogo público de una empresa: si está publicado y cuál es la clave de su enlace.
 *
 * {@code clave} es nula mientras nunca se haya encendido. Apagar no la borra: el mismo enlace vuelve a
 * funcionar al encender. Es también el cuerpo JSON de las tres rutas del administrador.
 */
public record EstadoCatalogo(boolean activo, String clave) {}

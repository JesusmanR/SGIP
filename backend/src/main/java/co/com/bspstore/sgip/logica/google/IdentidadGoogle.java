package co.com.bspstore.sgip.logica.google;

/**
 * Lo que SGIP toma de una credencial de Google ya verificada. No se guarda ningún token: solo el {@code sub}, que es
 * el identificador estable de la cuenta en Google, y solo en las cuentas creadas con Google.
 *
 * @param correo normalizado: sin espacios y en minúsculas
 * @param nombre el que la persona tiene en Google; puede venir vacío, nunca nulo
 * @param sub    el identificador de la cuenta en Google; el vínculo es este y no el correo (toma anticipada)
 */
public record IdentidadGoogle(String correo, String nombre, String sub) {
}

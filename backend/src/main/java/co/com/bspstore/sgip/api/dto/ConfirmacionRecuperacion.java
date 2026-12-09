package co.com.bspstore.sgip.api.dto;

/**
 * Lo que llega al confirmar el código de recuperación (RF-65): el correo, el código de 6 dígitos y
 * la contraseña nueva.
 *
 * Sin validaciones a propósito: las revisa el servicio, en el orden de la spec. La contraseña nueva
 * va primero, antes de buscar nada; un código o un correo mal escritos reciben el mismo 400 que uno
 * errado, y rechazarlos antes con otro mensaje diría qué formato se acepta. Ni el código ni la
 * contraseña salen en {@code toString}: un registro impreso en un log no debe llevarlos.
 */
public record ConfirmacionRecuperacion(String correo, String codigo, String nueva) {

    /** Texto sin datos: ni el código ni la contraseña nueva deben llegar a un log. */
    @Override
    public String toString() {
        return "ConfirmacionRecuperacion[...]";
    }
}

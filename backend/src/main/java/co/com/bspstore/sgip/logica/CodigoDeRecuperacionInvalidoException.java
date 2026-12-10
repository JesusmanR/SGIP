package co.com.bspstore.sgip.logica;

/**
 * La confirmación del código de recuperación no se pudo hacer (RF-65). Es la misma excepción con un
 * correo que no existe, una cuenta inactiva, un código errado, vencido, agotado o inexistente, y
 * con una cuenta que ya acumuló demasiados fallos: distinguirlas le diría a quien sondea qué
 * correos están registrados y cuántos intentos le quedan al código.
 *
 * Se responde con un 400 y no con un 401: el cliente trata todo 401 como «la sesión expiró», y
 * quien recupera la contraseña no tiene sesión.
 *
 * La transacción de la confirmación no se revierte con ella: el intento y la fila de la bitácora
 * que la causaron deben quedar.
 *
 * La lanza {@code ServicioRecuperacion} al confirmar el código.
 */
public class CodigoDeRecuperacionInvalidoException extends RuntimeException {

    /** Sin parámetros: el texto es el mismo para todas las causas, a propósito. */
    public CodigoDeRecuperacionInvalidoException() {
        super("Código de recuperación no válido");
    }
}

package co.com.bspstore.sgip.logica;

/**
 * El PIN que el administrador quiere fijar no sirve, o falta el actual para
 * cambiarlo. 400: es un dato del cuerpo, no un problema de sesión ni de permiso.
 *
 * Los mensajes son fijos y nunca llevan el PIN, ni el nuevo ni el actual.
 *
 * La lanza {@code ServicioAutorizacion} al fijar o cambiar el PIN.
 */
public class PinNuevoInvalidoException extends RuntimeException {

    /**
     * @param mensaje por qué no sirve el PIN; nunca incluye el PIN
     */
    public PinNuevoInvalidoException(String mensaje) {
        super(mensaje);
    }
}

package co.com.bspstore.sgip.logica;

/**
 * La contraseña nueva no sirve: es la misma que la actual o no cumple el
 * largo mínimo. 400 por la misma razón que
 * {@link ClaveActualIncorrectaException}: no es un problema de sesión.
 *
 * La lanza {@code ServicioAutenticacion} al cambiar la contraseña.
 */
public class ClaveNuevaInvalidaException extends RuntimeException {

    /**
     * @param mensaje por qué no sirve la clave nueva (igual a la actual o demasiado corta)
     */
    public ClaveNuevaInvalidaException(String mensaje) {
        super(mensaje);
    }
}

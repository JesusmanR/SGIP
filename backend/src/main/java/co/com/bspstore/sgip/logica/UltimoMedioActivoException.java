package co.com.bspstore.sgip.logica;

/**
 * Desactivar el medio dejaría a la empresa sin ninguno activo, y sin medios la
 * caja no puede cobrar. Es un 409: la petición es válida y es el estado actual
 * lo que impide atenderla; con otro medio activo, la misma petición funciona.
 *
 * La lanza {@code ServicioMediosPago} al desactivar un medio.
 */
public class UltimoMedioActivoException extends RuntimeException {

    /**
     * @param mensaje el texto para quien administra los medios de pago
     */
    public UltimoMedioActivoException(String mensaje) {
        super(mensaje);
    }
}

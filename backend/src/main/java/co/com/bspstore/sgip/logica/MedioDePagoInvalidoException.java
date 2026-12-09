package co.com.bspstore.sgip.logica;

/**
 * Se intentó con un medio de pago algo que no se puede hacer a mano: crear,
 * activar o desactivar el medio de sistema «Saldo a favor». Es un 400: la
 * petición pide algo que ninguna empresa puede hacer, sea cual sea su estado.
 *
 * La lanza {@code ServicioMediosPago}.
 */
public class MedioDePagoInvalidoException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public MedioDePagoInvalidoException(String mensaje) {
        super(mensaje);
    }
}

package co.com.bspstore.sgip.logica;

/**
 * Se intentó editar al «Consumidor final», que lo gestiona el sistema. Es un 409: la
 * petición es válida y es la naturaleza de ese cliente lo que impide atenderla.
 *
 * La lanza {@code ServicioClientes} al editar.
 */
public class ClienteNoEditableException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public ClienteNoEditableException(String mensaje) {
        super(mensaje);
    }
}

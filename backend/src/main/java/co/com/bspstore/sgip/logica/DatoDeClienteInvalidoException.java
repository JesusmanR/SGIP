package co.com.bspstore.sgip.logica;

/**
 * Un dato del cliente incumple una regla que depende de la empresa o del
 * consentimiento y que una anotación no puede mirar: falta la autorización para
 * tratar sus datos, o no hay ciudad ni en el cliente ni en la empresa. Es un 400.
 *
 * La lanza {@code ServicioClientes} al crear o editar un cliente.
 */
public class DatoDeClienteInvalidoException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public DatoDeClienteInvalidoException(String mensaje) {
        super(mensaje);
    }
}

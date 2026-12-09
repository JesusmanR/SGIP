package co.com.bspstore.sgip.logica;

/**
 * La identificación tributaria de una empresa ya está registrada.
 *
 * Es una {@link RegistroRepetidoException} con tipo propio: el formulario del
 * alta marca el campo del NIT sin tener que leer el texto del mensaje.
 *
 * La lanza {@code ServicioPlataforma} al dar de alta una empresa.
 */
public class NitRepetidoException extends RegistroRepetidoException {

    /**
     * @param mensaje el texto que dice que el NIT ya está registrado
     */
    public NitRepetidoException(String mensaje) {
        super(mensaje);
    }
}

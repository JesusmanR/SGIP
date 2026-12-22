package co.com.bspstore.sgip.logica;

/**
 * La identificación tributaria de una empresa ya está registrada.
 *
 * Es una {@link RegistroRepetidoException} con tipo propio: el formulario del
 * alta marca el campo del NIT sin tener que leer el texto del mensaje.
 *
 * La lanzan {@code AltaDeEmpresa}, al dar de alta una empresa por cualquiera de los dos caminos,
 * {@code ServicioRegistro}, antes del alta, con el texto del registro propio, y {@code ServicioPlataforma}
 * al cambiar la identidad de una empresa.
 */
public class NitRepetidoException extends RegistroRepetidoException {

    /**
     * @param mensaje el texto que dice que el NIT ya está registrado
     */
    public NitRepetidoException(String mensaje) {
        super(mensaje);
    }
}

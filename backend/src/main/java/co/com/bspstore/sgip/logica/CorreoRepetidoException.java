package co.com.bspstore.sgip.logica;

/**
 * El correo de un usuario ya pertenece a otro usuario de la plataforma.
 *
 * Es una {@link RegistroRepetidoException} con tipo propio: el formulario del
 * alta de empresa marca el campo del correo sin tener que leer el texto.
 *
 * La lanzan {@code ServicioUsuarios} al crear un usuario, {@code AltaDeEmpresa} al crear el administrador de
 * una empresa nueva y {@code ServicioRegistro}, antes del alta, con el texto del registro propio.
 */
public class CorreoRepetidoException extends RegistroRepetidoException {

    /**
     * @param mensaje el texto que dice que el correo ya está en uso
     */
    public CorreoRepetidoException(String mensaje) {
        super(mensaje);
    }
}

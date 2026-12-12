package co.com.bspstore.sgip.logica;

/**
 * El correo de un usuario ya pertenece a otro usuario de la plataforma.
 *
 * Es una {@link RegistroRepetidoException} con tipo propio: el formulario del
 * alta de empresa marca el campo del correo sin tener que leer el texto.
 *
 * La lanzan {@code ServicioUsuarios} y {@code ServicioPlataforma} al crear o cambiar un usuario.
 */
public class CorreoRepetidoException extends RegistroRepetidoException {

    /**
     * @param mensaje el texto que dice que el correo ya está en uso
     */
    public CorreoRepetidoException(String mensaje) {
        super(mensaje);
    }
}

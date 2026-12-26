package co.com.bspstore.sgip.logica.google;

/**
 * La credencial es buena, pero Google no es la autoridad de ese correo: no es de Gmail y el token no trae el
 * dominio de Workspace ({@code hd}) igual al del correo. Una cuenta de Google creada con un correo ajeno (por ejemplo
 * de Yahoo) no prueba que ese correo sea de quien la usa. Se responde 401 {@code SIN_AUTORIDAD_GOOGLE}.
 *
 * No hereda de {@link CredencialGoogleInvalidaException}: el cliente distingue los dos códigos.
 */
public class CorreoSinAutoridadGoogleException extends RuntimeException {

    public CorreoSinAutoridadGoogleException() {
        super("Correo sin autoridad de Google");
    }
}

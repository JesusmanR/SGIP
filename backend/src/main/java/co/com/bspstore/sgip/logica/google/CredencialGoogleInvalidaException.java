package co.com.bspstore.sgip.logica.google;

/**
 * La credencial de Google no se pudo confirmar: firma ajena, otra audiencia u otro emisor, vencida, sin correo
 * verificado, vacía, demasiado larga, o no hay ID de cliente configurado. Todas dan la misma respuesta (401
 * {@code CREDENCIAL_GOOGLE}): distinguirlas solo le serviría a quien fabrica tokens.
 */
public class CredencialGoogleInvalidaException extends RuntimeException {

    public CredencialGoogleInvalidaException() {
        super("Credencial de Google inválida");
    }
}

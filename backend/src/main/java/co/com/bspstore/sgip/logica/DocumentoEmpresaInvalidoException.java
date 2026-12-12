package co.com.bspstore.sgip.logica;

/**
 * El documento de la empresa no tiene el formato: quedó algo que no es un dígito, o no son de 5 a 15
 * dígitos. Es un 400 con el tipo {@code urn:sgip:empresa:documento-invalido}.
 *
 * El mensaje es fijo y no repite lo que escribió el cliente.
 *
 * La lanza {@code DocumentoEmpresa} al normalizar el número que escribió quien da de alta la empresa.
 */
public class DocumentoEmpresaInvalidoException extends RuntimeException {

    public static final String MENSAJE =
            "El número de documento debe tener solo dígitos, entre 5 y 15, sin dígito de verificación. "
                    + "Se aceptan puntos y espacios como separadores.";

    /** Para el guion: casi siempre es el dígito de verificación, que nunca se pide. */
    public static final String MENSAJE_SIN_DIGITO = "Escribe solo el número, sin el dígito de verificación.";

    /** Con el texto general del formato; es el caso de lo que no son dígitos o el largo no vale. */
    public DocumentoEmpresaInvalidoException() {
        super(MENSAJE);
    }

    /** Con el texto que elige la fábrica; es privado para que solo existan los dos textos fijos. */
    private DocumentoEmpresaInvalidoException(String mensaje) {
        super(mensaje);
    }

    /** Para el documento escrito con guion: casi siempre trae el dígito de verificación, que no se pide. */
    public static DocumentoEmpresaInvalidoException conDigitoDeVerificacion() {
        return new DocumentoEmpresaInvalidoException(MENSAJE_SIN_DIGITO);
    }
}

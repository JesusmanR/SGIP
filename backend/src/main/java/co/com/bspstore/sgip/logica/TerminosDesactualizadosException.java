package co.com.bspstore.sgip.logica;

/**
 * La persona aceptó una versión de los términos que ya no es la vigente: la página estaba abierta desde antes de un
 * cambio. Es un 400 con el tipo {@code urn:sgip:registro:terminos}; guardar la aceptación de un texto que no leyó no
 * probaría nada.
 *
 * La lanza {@code ServicioRegistro}.
 */
public class TerminosDesactualizadosException extends RuntimeException {

    public static final String MENSAJE = "Los términos cambiaron. Recarga la página y léelos de nuevo.";

    public TerminosDesactualizadosException() {
        super(MENSAJE);
    }
}

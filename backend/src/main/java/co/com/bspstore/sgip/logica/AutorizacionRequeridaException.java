package co.com.bspstore.sgip.logica;

/**
 * La operación necesita la autorización de un administrador y no la tiene: no
 * vino, o no cubre lo que se está por hacer. 403, porque se sabe quién pide y aun
 * así no puede.
 *
 * El texto es fijo: no dice qué se quería hacer ni qué datos llegaron.
 *
 * La lanzan {@link Autorizacion#exigir}, cuando lo que se va a hacer no está cubierto, y {@code ServicioAutorizacion}, cuando falta el PIN o quien lo pide no es administrador.
 */
public class AutorizacionRequeridaException extends RuntimeException {

    /** Sin parámetros: el texto es fijo para no revelar qué se quería hacer. */
    public AutorizacionRequeridaException() {
        super("Esta operación necesita la autorización de un administrador.");
    }
}

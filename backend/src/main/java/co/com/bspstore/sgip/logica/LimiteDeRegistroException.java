package co.com.bspstore.sgip.logica;

/**
 * Desde el mismo origen se pidieron demasiados registros en la última hora. Es un 429 con el tipo
 * {@code urn:sgip:registro:limite}.
 *
 * El texto pide esperar una hora, y esa espera siempre basta: la ventana es deslizante y, sin intentos nuevos, a la
 * hora no queda ninguno dentro. No dice cuántos van ni cuántos se admiten.
 *
 * La lanza {@code TopeDeRegistro}.
 */
public class LimiteDeRegistroException extends RuntimeException {

    public static final String MENSAJE =
            "Hiciste muchos intentos de registro. Espera una hora y vuelve a intentarlo.";

    public LimiteDeRegistroException() {
        super(MENSAJE);
    }
}

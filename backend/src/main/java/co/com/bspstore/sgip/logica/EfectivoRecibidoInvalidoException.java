package co.com.bspstore.sgip.logica;

/**
 * El efectivo recibido no sirve para dar cambio (ausente, con centavos o menor que el total en
 * efectivo). Es un 400. El mensaje es un texto fijo y no repite lo que se envió.
 *
 * La lanza {@code CalculoDeVenta.cambio} al calcular el cambio.
 */
public class EfectivoRecibidoInvalidoException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public EfectivoRecibidoInvalidoException(String mensaje) {
        super(mensaje);
    }
}

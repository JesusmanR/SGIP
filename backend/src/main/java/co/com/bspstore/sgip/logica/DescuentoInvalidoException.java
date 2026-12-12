package co.com.bspstore.sgip.logica;

/**
 * Un descuento que el cálculo de la venta no admite (valor ausente o negativo, porcentaje mayor que
 * 100, o un monto mayor que lo que se descuenta). Es un 400. El mensaje es un texto fijo que
 * nombra la regla y no repite lo que se envió.
 *
 * La lanza {@code CalculoDeVenta} al validar un descuento, de línea o de toda la compra.
 */
public class DescuentoInvalidoException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public DescuentoInvalidoException(String mensaje) {
        super(mensaje);
    }
}

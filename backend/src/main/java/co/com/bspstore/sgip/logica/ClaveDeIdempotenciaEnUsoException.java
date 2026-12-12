package co.com.bspstore.sgip.logica;

/**
 * La clave de idempotencia ya registró una venta (o una devolución) con OTRA carga. Un reintento lleva la misma
 * carga; esto es una clave reutilizada para una venta distinta. Es un 409.
 *
 * La lanzan {@code RegistradorDeVenta} y {@code RegistradorDeDevolucion} al comparar la carga con la ya guardada para esa clave.
 */
public class ClaveDeIdempotenciaEnUsoException extends RuntimeException {

    /** Con el texto de la venta, que es el caso habitual. */
    public ClaveDeIdempotenciaEnUsoException() {
        super("Esa clave de idempotencia ya registró otra venta. Genera una clave nueva para una venta distinta.");
    }

    /** Con el texto de otra operación que también se reintenta (la devolución). */
    public ClaveDeIdempotenciaEnUsoException(String mensaje) {
        super(mensaje);
    }
}

package co.com.bspstore.sgip.logica;

/**
 * La cotización no se puede convertir en venta: ya se convirtió, está anulada o venció mientras se cobraba con
 * sus precios. Es un 409 con un texto fijo que nombra la cotización por su número y nunca repite lo enviado.
 */
public class CotizacionNoConvertibleException extends RuntimeException {

    private CotizacionNoConvertibleException(String mensaje) {
        super(mensaje);
    }

    public static CotizacionNoConvertibleException yaConvertida(String numero) {
        return new CotizacionNoConvertibleException("La cotización " + numero + " ya se convirtió en venta.");
    }

    public static CotizacionNoConvertibleException anulada(String numero) {
        return new CotizacionNoConvertibleException("La cotización " + numero + " está anulada.");
    }

    /** Un estado guardado que la aplicación nunca escribe (BORRADOR, VENCIDA): no se cobra. */
    public static CotizacionNoConvertibleException noCobrable(String numero) {
        return new CotizacionNoConvertibleException("La cotización " + numero + " no se puede cobrar en su estado actual.");
    }

    /** La caja armó el total con los precios congelados y, entre cargarla y cobrarla, pasó la medianoche del vencimiento. */
    public static CotizacionNoConvertibleException vencida() {
        return new CotizacionNoConvertibleException("La cotización venció mientras la cobrabas; vuelve a cargarla.");
    }
}

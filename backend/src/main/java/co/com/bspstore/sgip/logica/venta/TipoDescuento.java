package co.com.bspstore.sgip.logica.venta;

/** Cómo se expresa un descuento: un porcentaje del valor o un monto en pesos. */
public enum TipoDescuento {
    /** Un porcentaje de 0 a 100 sobre la base. */
    PORCENTAJE,
    /** Un monto en pesos enteros. */
    PESOS
}

package co.com.bspstore.sgip.logica;

/**
 * Lo que un vendedor no puede hacer solo y el administrador autoriza con su PIN
 * (ADR-0032). Una autorización puede cubrir varias a la vez: un solo PIN autoriza,
 * por ejemplo, un descuento y un encargo de la misma venta.
 *
 * {@code ServicioVentas} y {@code ServicioDevoluciones} calculan cuáles hacen falta en cada petición, {@code ServicioAutorizacion} las
 * verifica con el PIN y {@code RegistradorDeVenta} y {@code RegistradorDeDevolucion} las exigen con {@link Autorizacion#exigir}.
 */
public enum ExcepcionAutorizable {
    /** Vender con un descuento de línea o de toda la compra. */
    DESCUENTO,
    /** Vender sin existencia suficiente: queda como encargo pendiente de reposición. */
    ENCARGO,
    /** Devolver una venta. */
    DEVOLUCION
}

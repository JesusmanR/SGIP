package co.com.bspstore.sgip.logica.venta;

import java.math.BigDecimal;
import java.util.List;

/**
 * El resultado de calcular una venta. {@code descuento} es la suma de los descuentos de todas las
 * líneas (el propio más el repartido), de modo que {@code total = subtotal − descuento + iva}.
 *
 * La produce {@code CalculoDeVenta} y la consumen {@code RegistradorDeVenta} y {@code ServicioCotizaciones}.
 *
 * @param lineas        las líneas con todo lo que se cobra
 * @param subtotal      suma de los subtotales
 * @param descuento     suma de los descuentos
 * @param iva           suma del impuesto de todas las líneas, IVA e INC
 * @param inc           la parte de {@code iva} que es INC: el impuesto de las líneas de clase {@code "INC"}
 * @param total         lo que paga el cliente
 * @param tieneDescuento si se pidió algún descuento, lo que exige la autorización con PIN
 */
public record VentaCalculada(List<LineaCalculada> lineas, BigDecimal subtotal, BigDecimal descuento,
        BigDecimal iva, BigDecimal inc, BigDecimal total, boolean tieneDescuento) {
}

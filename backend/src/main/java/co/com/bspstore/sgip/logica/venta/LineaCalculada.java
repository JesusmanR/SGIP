package co.com.bspstore.sgip.logica.venta;

import java.math.BigDecimal;

/**
 * Una línea con todo lo que se cobra. {@code descuento} suma el propio de la línea y la parte que le
 * tocó del descuento sobre toda la compra; {@code base = subtotal − descuento} y
 * {@code total = base + iva}. Los importes son pesos enteros con escala 2, la de {@code venta_items}.
 *
 * La produce {@code CalculoDeVenta} y la guarda {@code RegistradorDeVenta} como línea de la venta.
 *
 * @param productoId     producto vendido
 * @param cantidad       unidades
 * @param precioUnitario precio de una unidad, sin IVA
 * @param subtotal       precio por cantidad
 * @param descuento      descuento total de la línea
 * @param base           subtotal menos descuento
 * @param tarifaIva      tarifa aplicada
 * @param tratamientoIva cómo se trata el IVA del producto
 * @param claseImpuesto  de qué impuesto es {@code iva}: {@code "IVA"} o {@code "INC"}
 * @param iva            impuesto de la línea, sea IVA o INC según {@code claseImpuesto}
 * @param total          base más impuesto
 */
public record LineaCalculada(Integer productoId, int cantidad, BigDecimal precioUnitario,
        BigDecimal subtotal, BigDecimal descuento, BigDecimal base, BigDecimal tarifaIva,
        String tratamientoIva, String claseImpuesto, BigDecimal iva, BigDecimal total) {
}

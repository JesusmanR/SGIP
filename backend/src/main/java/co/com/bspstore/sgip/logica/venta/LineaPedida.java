package co.com.bspstore.sgip.logica.venta;

import java.math.BigDecimal;

/**
 * Una línea de la venta tal como la pide el mostrador, ya con el precio que fijó el servidor.
 * El {@code precioUnitario} es SIN IVA; {@code descuento} puede ser nulo.
 *
 * La arma solo {@code LineaVendible}, con el precio, la tarifa, el tratamiento y la clase que lee de la vista de
 * precios ({@code NormalizadorDeVenta} no la arma: solo valida lo que pide el cliente), y la recibe
 * {@code CalculoDeVenta.calcular}.
 *
 * @param productoId     producto pedido
 * @param cantidad       unidades
 * @param precioUnitario precio sin IVA que fijó el servidor
 * @param tarifaIva      tarifa del IVA del producto
 * @param tratamientoIva cómo se trata el IVA del producto
 * @param claseImpuesto  de qué impuesto es la tarifa: {@code "IVA"} o {@code "INC"} (el cálculo rechaza otra)
 * @param descuento      descuento de la línea; nulo si no tiene
 */
public record LineaPedida(Integer productoId, int cantidad, BigDecimal precioUnitario,
        BigDecimal tarifaIva, String tratamientoIva, String claseImpuesto, Descuento descuento) {
}

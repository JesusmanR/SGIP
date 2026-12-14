package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.logica.informes.Periodo;

import java.math.BigDecimal;
import java.util.List;

/**
 * Las ventas netas (RF-59): lo vendido, lo devuelto y lo que queda, agrupado por producto o por vendedor.
 *
 * Todo va con los impuestos incluidos (IVA e impuesto al consumo), para que la cifra cuadre peso a peso con la
 * plata cobrada y devuelta. El impuesto al consumo va en su propia columna, aparte del IVA. Los
 * totales y la tabla salen de la misma lectura (una sola transacción) y cubren todo el período, no solo la
 * página.
 *
 * @param periodo    el período usado, con las fechas ya resueltas (el que se pidió o el de por omisión)
 * @param agrupar    {@code producto} o {@code vendedor}
 * @param totales    la suma de todas las filas del período
 * @param filas      la página pedida, de mayor a menor ingreso neto
 * @param totalFilas cuántas filas tiene la tabla completa
 */
public record InformeVentas(Periodo periodo, String agrupar, Totales totales, List<Fila> filas, long totalFilas) {

    /**
     * Las cifras de un conjunto de ventas y devoluciones.
     *
     * @param vendidas    unidades vendidas (todo lo que salió, incluidas las unidades en encargo)
     * @param devueltas   unidades devueltas
     * @param subtotal    Σ subtotal de las líneas, antes de descuentos e IVA
     * @param descuentos  Σ descuento de las líneas, con el de toda la compra ya repartido
     * @param iva         Σ IVA de las líneas de clase IVA (sin el impuesto al consumo)
     * @param inc         Σ impuesto al consumo de las líneas de clase INC
     * @param vendido     subtotal − descuentos + IVA + impuesto al consumo
     * @param devoluciones Σ de lo devuelto al cliente (con IVA y neto de descuento)
     * @param neto        vendido − devoluciones; puede ser negativo si se devolvió lo vendido en otro período
     */
    public record Totales(long vendidas, long devueltas, BigDecimal subtotal, BigDecimal descuentos,
                          BigDecimal iva, BigDecimal inc, BigDecimal vendido, BigDecimal devoluciones,
                          BigDecimal neto) {
    }

    /**
     * Una fila de la tabla: un producto o un vendedor. {@code id} es el {@code producto_id} o el
     * {@code usuario_id}, según {@code agrupar}.
     */
    public record Fila(Integer id, String nombre, long vendidas, long devueltas, BigDecimal subtotal,
                       BigDecimal descuentos, BigDecimal iva, BigDecimal inc, BigDecimal vendido,
                       BigDecimal devoluciones, BigDecimal neto) {
    }
}

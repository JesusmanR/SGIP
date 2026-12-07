package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.logica.informes.Periodo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Los productos sin movimiento (RF-58): lo que está en bodega y no se vendió en el período, con la plata
 * que tiene quieta.
 *
 * Los totales y la tabla salen de la misma lectura (una sola transacción) y cubren todo lo que pasa el
 * filtro, no solo la página.
 *
 * @param periodo     el período usado, con las fechas ya resueltas (el que se pidió o el de por omisión)
 * @param referencias cuántos productos entran
 * @param capital     el capital inmovilizado: la suma de existencia por costo de esos productos
 * @param filas       la página pedida, de mayor a menor capital
 * @param totalFilas  cuántas filas tiene la tabla completa (igual a {@code referencias})
 */
public record InformeSinMovimiento(Periodo periodo, long referencias, BigDecimal capital, List<Fila> filas,
                                   long totalFilas) {

    /**
     * Un producto de la tabla. {@code ultimaVenta} es el último egreso del producto, sin límite de fecha
     * (puede ser anterior al período y también posterior si el período es pasado); nula si nunca se vendió,
     * y la pantalla muestra «Nunca».
     */
    public record Fila(Integer productoId, String codigo, String nombre, int existencia, BigDecimal costo,
                       BigDecimal capital, LocalDateTime ultimaVenta) {
    }
}

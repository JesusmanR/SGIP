package co.com.bspstore.sgip.api.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Los pendientes de reposición (RF-69): los encargos, es decir los productos vendidos sin existencia, que
 * faltan por reponer o que ya llegaron y todavía no se han entregado.
 *
 * Las tres cifras de arriba son la foto de lo que falta por reponer <b>hoy</b> y no cambian con el filtro:
 * con {@code estado = LLEGO} la tabla muestra lo que ya llegó, pero las tarjetas siguen diciendo cuánto
 * queda por reponer. Solo {@code totalFilas} sigue al filtro: es cuántas filas tiene la tabla completa.
 *
 * @param estado             {@code PENDIENTE} (por omisión) o {@code LLEGO}: el filtro de la tabla
 * @param encargos           líneas de encargo pendientes (la existencia del producto sigue en negativo)
 * @param unidadesPorReponer Σ {@code cantidad_encargo} de esas líneas
 * @param unidadesBajoCero   Σ −existencia de los productos activos en negativo: la cifra del Panel. Puede
 *                           diferir de {@code unidadesPorReponer} cuando hubo recepciones parciales o
 *                           salidas sin encargo. Un encargo de un producto inactivo sí cuenta en
 *                           {@code encargos} y en {@code unidadesPorReponer} (se le debe al cliente), pero no
 *                           aquí, porque el Panel solo mira productos activos
 * @param filas              la página pedida, de la venta más antigua a la más reciente
 * @param totalFilas         cuántas filas tiene la tabla completa con el filtro de {@code estado}
 */
public record InformePendientes(String estado, long encargos, long unidadesPorReponer, long unidadesBajoCero,
                                List<Fila> filas, long totalFilas) {

    /**
     * Una línea de encargo. {@code venta} es el consecutivo de la venta; {@code unidades} son las que
     * quedaron debiéndose ({@code cantidad_encargo}); {@code vendedor} es quien hizo la venta y
     * {@code autorizo} quien autorizó el encargo (vacío si la venta no pidió autorización).
     */
    public record Fila(Long ventaId, String venta, LocalDateTime fecha, String cliente, String codigo,
                       String producto, int unidades, LocalDate entregaEstimada, String vendedor,
                       String autorizo) {
    }
}

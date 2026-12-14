package co.com.bspstore.sgip.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Una cotización completa (RF-37): la cabecera, el cliente, quién la creó y sus líneas.
 *
 * {@code estado} es {@code VIGENTE}, {@code VENCIDA}, {@code CONVERTIDA} o {@code ANULADA}. {@code VENCIDA} no se
 * guarda: se calcula al leer, con el día de hoy de Bogotá, a partir de una cotización vigente cuya fecha de
 * vencimiento ya pasó. {@code consumidorFinal} dice si el cliente es el genérico «Consumidor final» de la empresa
 * (la caja no lo trata como un cliente identificado). {@code ventaId} y {@code ventaNumero} (el consecutivo que se imprime en el recibo, no el
 * identificador interno) solo los tiene una convertida y {@code motivoAnulacion}, una anulada.
 * Nunca lleva costo ni utilidad.
 *
 * {@code iva} es el IVA <b>sin</b> el impuesto al consumo: la cotización guarda en {@code cotizaciones.iva} todo el
 * impuesto y en {@code cotizaciones.inc} la parte de consumo, y aquí se entregan separados. {@code inc} es nulo
 * cuando la cotización no tiene impuesto al consumo. El total no cambia: lleva los dos.
 */
public record CotizacionDetalle(Long id, String numero, String estado, LocalDate fechaEmision,
                                LocalDate fechaVencimiento, int vigenciaDias, Integer clienteId,
                                String clienteNombre, String clienteIdentificacion, Integer usuarioId,
                                String creadaPor, List<LineaDeCotizacion> lineas, BigDecimal subtotal,
                                BigDecimal iva, BigDecimal inc, BigDecimal total, String observaciones, Long ventaId,
                                String motivoAnulacion, boolean consumidorFinal, String ventaNumero) {
}

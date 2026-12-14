package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.TipoMedio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * El recibo de una venta (RF-70): lo mismo que se imprime en el mostrador, para reimprimir una venta pasada
 * o sacarla en PDF. Nunca lleva costo ni utilidad, tampoco al administrador.
 *
 * {@code iva} (el total y el de cada línea) es nulo cuando la empresa no es responsable de IVA (RF-34): el
 * recibo no discrimina un impuesto que la empresa no cobra. {@code marcas} son los avisos del recibo, ya
 * escritos, en el orden en que se imprimen.
 *
 * <b>El impuesto al consumo (INC) va aparte.</b> El {@code iva} del total ya viene sin el INC (la venta guarda en
 * {@code ventas.iva} todo el impuesto; aquí se resta {@code ventas.inc}) y {@code inc} lleva la otra parte: es
 * nulo cuando la venta no tiene INC, y entonces el recibo no dibuja la fila. El impuesto de cada línea
 * ({@code LineaDeRecibo.iva}) es el suyo sea de la clase que sea; {@code claseImpuesto} ({@code "IVA"} o
 * {@code "INC"}) dice cuál es, para rotularlo.
 *
 * Los datos de la empresa ({@code empresa}, {@code nitEmpresa} y los tres últimos campos) son los que la venta
 * guardó el día que se hizo (V48); una venta anterior a esa copia usa los datos actuales. {@code direccionEmpresa}
 * y {@code telefonoEmpresa} son de la empresa, no del domicilio de entrega del cliente; pueden ser nulos.
 */
public record Recibo(String empresa, String nitEmpresa, String consecutivo, OffsetDateTime fecha, String cajero,
                     String cliente, String identificacionCliente, List<LineaDeRecibo> lineas,
                     BigDecimal subtotal, BigDecimal descuento, BigDecimal iva, BigDecimal inc,
                     BigDecimal total, List<PagoDeRecibo> pagos, BigDecimal cambio, List<String> marcas,
                     String tipoDocumentoEmpresa, String direccionEmpresa, String telefonoEmpresa) {

    /** La frase con que termina todo recibo: no sustituye a la factura electrónica. */
    public static final String PIE = "Este recibo no es una factura electrónica.";

    /**
     * Una línea: lo vendido, con su descuento y su impuesto; {@code total} ya los incluye. {@code iva} es el
     * impuesto de la línea, de la clase que sea ({@code claseImpuesto}: {@code "IVA"} o {@code "INC"}).
     */
    public record LineaDeRecibo(String nombre, int cantidad, BigDecimal precioUnitario, BigDecimal descuento,
                                BigDecimal iva, BigDecimal total, String claseImpuesto) {}

    /**
     * Un pago: el medio y su clase (el saldo a favor aparece como tal), lo cobrado por la venta y, si se
     * recibió más en efectivo, lo recibido.
     */
    public record PagoDeRecibo(String medio, TipoMedio tipo, BigDecimal monto, BigDecimal recibido,
                               String referencia) {}
}

package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.Domicilio;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.Reembolso;
import co.com.bspstore.sgip.api.dto.SolicitudDevolucion;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.api.dto.UnidadDevuelta;
import co.com.bspstore.sgip.api.dto.VentaRegistrada;
import co.com.bspstore.sgip.logica.ServicioDevoluciones;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.logica.venta.Descuento;
import co.com.bspstore.sgip.logica.venta.TipoDescuento;
import co.com.bspstore.sgip.util.Hoy;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * El escenario de las ventas netas, armado con los servicios reales de la caja (no con INSERT a mano) para
 * que el kárdex sea el verdadero. Lo comparten {@code InformeVentasConBaseTest} y
 * {@code ConciliacionVentasKardexConBaseTest}.
 *
 * <pre>
 * Empresa responsable de IVA (19 %). Productos A (10 000), B (7 000) y C (3 000, con existencia 1).
 * Dos vendedores: el administrador (llamado «Prueba») y el vendedor («Vendedor»).
 *
 *  V1 administrador  A x1 (con 10 % propio) + B x1, y 1 000 de descuento sobre toda la compra   17 850
 *                    se anula entera (queda ANULADA) con una devolución del administrador       -17 850
 *  V2 vendedor       A x3                                                                       35 700
 *                    el administrador devuelve 1 unidad de A (devolución parcial)              -11 900
 *  V3 vendedor       B x2                                                                       16 660
 *  V4 administrador  C x3 con existencia 1: un encargo, la existencia queda en -2              10 710
 *  V5 administrador  B x1 contra entrega, sin cobrar                                             8 330
 * </pre>
 *
 * Los totales del escenario, calculados a mano:
 * <pre>
 *            vendidas devueltas  subtotal  descuentos     IVA   vendido  devoluciones     neto
 *  A             4        2        40 000       1 562    7 303    45 741      21 941      23 800
 *  B             4        1        28 000         438    5 237    32 799       7 809      24 990
 *  C             3        0         9 000           0    1 710    10 710           0      10 710
 *  total        11        3        77 000       2 000   14 250    89 250      29 750      59 500
 *
 *  Prueba        6        2        33 000       2 000    5 890    36 890      17 850      19 040
 *  Vendedor      5        1        44 000           0    8 360    52 360      11 900      40 460
 * </pre>
 *
 * El descuento de 1 000 sobre 9 000 + 7 000 reparte 563 y 438 al peso y sobra 1: el residuo le quita 1 a la
 * línea de mayor valor (A queda con 562), de modo que los descuentos de las líneas suman exactamente 1 000.
 */
final class EscenarioDeVentas {

    static final String MOTIVO_DEL_ENCARGO = "No había existencia";
    private static final Domicilio CONTRA_ENTREGA =
            new Domicilio("Calle 1 # 2-3", "Cali", "3001112233", "Ana Pérez", true);

    final CajaDePrueba caja;
    private final ServicioVentas ventas;
    private final ServicioDevoluciones devoluciones;
    private final Clock reloj;

    Integer a;
    Integer b;
    Integer c;
    Long v1;
    Long v2;
    Long v3;
    Long v4;
    Long v5;
    /** La devolución parcial de V2, registrada por el administrador. */
    Long devolucionParcialDeV2;

    EscenarioDeVentas(CajaDePrueba caja, ServicioVentas ventas, ServicioDevoluciones devoluciones, Clock reloj) {
        this.reloj = reloj;
        this.caja = caja;
        this.ventas = ventas;
        this.devoluciones = devoluciones;
    }

    /** Arma la empresa (IVA, turnos, productos) y las cinco ventas; deja a este hilo como administrador. */
    EscenarioDeVentas armar() {
        caja.responsableDeIva19();
        caja.abrirTurno(caja.administradorId);
        caja.abrirTurno(caja.vendedorId);
        a = caja.producto("A", 100, "10000");
        b = caja.producto("B", 100, "7000");
        c = caja.producto("C", 1, "3000");

        caja.entrarComoAdministrador();
        v1 = vender(caja.clienteId, List.of(
                        new LineaSolicitada(a, null, 1, new Descuento(TipoDescuento.PORCENTAJE, new BigDecimal("10")), null),
                        new LineaSolicitada(b, null, 1, null, null)),
                new Descuento(TipoDescuento.PESOS, new BigDecimal("1000")), "17850", null).id();
        anular(v1, "17850");

        caja.entrarComoVendedor();
        v2 = vender(caja.clienteId, List.of(new LineaSolicitada(a, null, 3, null, null)), null, "35700", null).id();
        v3 = vender(caja.clienteId, List.of(new LineaSolicitada(b, null, 2, null, null)), null, "16660", null).id();

        caja.entrarComoAdministrador();
        devolucionParcialDeV2 = devolver(v2, List.of(new UnidadDevuelta(a, 1)), "11900").id();
        v4 = vender(caja.clienteId, List.of(
                        new LineaSolicitada(c, null, 3, null, Hoy.de(reloj).plusDays(7))),
                null, "10710", MOTIVO_DEL_ENCARGO).id();
        v5 = contraEntrega(b, 1).id();
        return this;
    }

    /** Un domicilio contra entrega sin pagos: sale del inventario y queda por cobrar. */
    VentaRegistrada contraEntrega(Integer producto, int cantidad) {
        return ventas.registrar(new SolicitudVenta(UUID.randomUUID(), caja.clienteId,
                List.of(new LineaSolicitada(producto, null, cantidad, null, null)), null, List.of(), null, null,
                CONTRA_ENTREGA));
    }

    VentaRegistrada vender(Integer cliente, List<LineaSolicitada> lineas, Descuento descuento, String efectivo,
                           String motivoEncargo) {
        return ventas.registrar(new SolicitudVenta(UUID.randomUUID(), cliente, lineas, descuento,
                List.of(new PagoSolicitado(caja.efectivoId, new BigDecimal(efectivo), null, null)),
                motivoEncargo, null, null));
    }

    co.com.bspstore.sgip.api.dto.DevolucionRegistrada devolver(Long venta, List<UnidadDevuelta> unidades,
                                                              String efectivo) {
        return devoluciones.registrar(new SolicitudDevolucion(UUID.randomUUID(), venta, unidades,
                "El cliente se arrepintió",
                List.of(new Reembolso(caja.efectivoId, new BigDecimal(efectivo), null)), null));
    }

    co.com.bspstore.sgip.api.dto.DevolucionRegistrada anular(Long venta, String efectivo) {
        return devolver(venta, List.of(), efectivo);
    }
}

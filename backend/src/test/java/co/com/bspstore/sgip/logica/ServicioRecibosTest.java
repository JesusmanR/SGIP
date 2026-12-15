package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.Recibo;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioRecibos;
import co.com.bspstore.sgip.datos.RepositorioRecibos.CabeceraDeRecibo;
import co.com.bspstore.sgip.datos.RepositorioRecibos.LineaDeVenta;
import co.com.bspstore.sgip.datos.RepositorioRecibos.PagoDeVenta;
import co.com.bspstore.sgip.modelo.TipoMedio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El recibo de una venta (RF-70): qué trae, cuándo discrimina el IVA, qué marcas lleva y que la venta de otra
 * empresa es, para quien pregunta, una venta que no existe. El repositorio se simula: el SQL y el número de
 * consultas están en {@code ReciboConsultasConBaseTest}.
 */
@ExtendWith(MockitoExtension.class)
class ServicioRecibosTest {

    private static final Integer EMPRESA = 3;
    private static final Long VENTA = 9L;

    @Mock RepositorioRecibos repositorio;

    private ServicioRecibos servicio;

    @BeforeEach
    void comoVendedor() {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "VENDEDOR", EMPRESA);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
        servicio = new ServicioRecibos(repositorio);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static BigDecimal d(String valor) {
        return new BigDecimal(valor);
    }

    private static CabeceraDeRecibo cabecera(boolean responsableIva, boolean domicilio, boolean contraEntrega,
                                             String estadoPago) {
        return cabecera(responsableIva, domicilio, contraEntrega, estadoPago, "3610.00");
    }

    private static CabeceraDeRecibo cabecera(boolean responsableIva, boolean domicilio, boolean contraEntrega,
                                             String estadoPago, String iva) {
        return cabecera(responsableIva, domicilio, contraEntrega, estadoPago, iva, "0.00");
    }

    /** {@code iva} es todo el impuesto de la venta (la columna {@code ventas.iva}) e {@code inc} su parte de consumo. */
    private static CabeceraDeRecibo cabecera(boolean responsableIva, boolean domicilio, boolean contraEntrega,
                                             String estadoPago, String iva, String inc) {
        return new CabeceraDeRecibo("Black Steel Parts S.A.S.", "900123456-7", responsableIva, "V-00000012",
                LocalDateTime.of(2026, 11, 21, 15, 30, 5), "Ana Gómez", "Carlos Ruiz", "CC", "79123456",
                d("20000.00"), d("1000.00"), d(iva), d(inc), d("22610.00"), estadoPago, contraEntrega, domicilio,
                domicilio ? "Calle 1 # 2-3" : null, domicilio ? "Cali" : null, domicilio ? "3001112233" : null,
                domicilio ? "Ana Pérez" : null, "NIT", null, null);
    }

    private static LineaDeVenta linea(String nombre, int cantidad, String precio, String descuento, String iva,
                                      String total, int encargo, LocalDate entrega) {
        return new LineaDeVenta(nombre, cantidad, d(precio), d(descuento), d(iva), d(total), encargo, entrega, "IVA");
    }

    private static LineaDeVenta lineaInc(String nombre, String precio, String descuento, String inc, String total) {
        return new LineaDeVenta(nombre, 1, d(precio), d(descuento), d(inc), d(total), 0, null, "INC");
    }

    private static LineaDeVenta lineaSimple() {
        return linea("Celular económico", 2, "10000.00", "1000.00", "3610.00", "22610.00", 0, null);
    }

    private void venta(CabeceraDeRecibo cabecera, List<LineaDeVenta> lineas, List<PagoDeVenta> pagos) {
        when(repositorio.cabecera(EMPRESA, VENTA)).thenReturn(Optional.of(cabecera));
        when(repositorio.lineas(EMPRESA, VENTA)).thenReturn(lineas);
        when(repositorio.pagos(EMPRESA, VENTA)).thenReturn(pagos);
    }

    private static PagoDeVenta efectivo(String monto, String recibido) {
        return new PagoDeVenta("Efectivo", TipoMedio.EFECTIVO, d(monto), recibido == null ? null : d(recibido), null);
    }

    // ------------------------------------------------------- la empresa del recibo (V48)

    private static CabeceraDeRecibo cabeceraDeEmpresa(String tipoDocumento, String direccion, String telefono) {
        return new CabeceraDeRecibo("Tienda Aurora", "900123456", true, "V-00000012",
                LocalDateTime.of(2026, 11, 21, 15, 30, 5), "Ana Gómez", "Carlos Ruiz", "CC", "79123456",
                d("20000.00"), d("1000.00"), d("3610.00"), d("0.00"), d("22610.00"), "PAGADA", false, false,
                null, null, null, null, tipoDocumento, direccion, telefono);
    }

    @Test
    void elReciboMuestraDireccionYTelefono() {
        venta(cabeceraDeEmpresa("CC", "Calle 5 # 6-7", "3001234567"), List.of(lineaSimple()),
                List.of(efectivo("22610.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertEquals("Tienda Aurora", r.empresa());
        assertEquals("CC", r.tipoDocumentoEmpresa());
        assertEquals("900123456", r.nitEmpresa());
        assertEquals("Calle 5 # 6-7", r.direccionEmpresa());
        assertEquals("3001234567", r.telefonoEmpresa());
    }

    @Test
    void sinDireccionNiTelefonoElReciboLosLlevaNulos() {
        venta(cabeceraDeEmpresa("NIT", null, null), List.of(lineaSimple()), List.of(efectivo("22610.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertNull(r.direccionEmpresa());
        assertNull(r.telefonoEmpresa());
    }

    @Test
    void laDireccionDeLaEmpresaNoSeConfundeConLaDelDomicilio() {
        venta(cabecera(true, true, false, "PAGADA"), List.of(lineaSimple()), List.of(efectivo("22610.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertNull(r.direccionEmpresa(), "el domicilio de entrega es del cliente, no de la empresa");
        assertTrue(r.marcas().stream().anyMatch(m -> m.contains("Calle 1 # 2-3")));
    }

    // ------------------------------------------------------- qué trae (RF-70)

    @Test
    void reciboTraeLoQuePideRf70() {
        venta(cabecera(true, false, false, "PAGADA"), List.of(lineaSimple()),
                List.of(new PagoDeVenta("Tarjeta", TipoMedio.TARJETA, d("12610.00"), null, "AUT-889"),
                        efectivo("10000.00", "15000.00")));

        Recibo r = servicio.recibo(VENTA);

        assertEquals("Black Steel Parts S.A.S.", r.empresa());
        assertEquals("900123456-7", r.nitEmpresa());
        assertEquals("V-00000012", r.consecutivo());
        assertEquals(OffsetDateTime.of(2026, 11, 21, 15, 30, 5, 0, ZoneOffset.ofHours(-5)), r.fecha());
        assertEquals("Ana Gómez", r.cajero());
        assertEquals("Carlos Ruiz", r.cliente());
        assertEquals("CC 79123456", r.identificacionCliente());
        assertEquals(1, r.lineas().size());
        Recibo.LineaDeRecibo l = r.lineas().get(0);
        assertEquals("Celular económico", l.nombre());
        assertEquals(2, l.cantidad());
        assertEquals(d("10000.00"), l.precioUnitario());
        assertEquals(d("1000.00"), l.descuento());
        assertEquals(d("3610.00"), l.iva());
        assertEquals(d("22610.00"), l.total());
        assertEquals(d("20000.00"), r.subtotal());
        assertEquals(d("1000.00"), r.descuento());
        assertEquals(d("3610.00"), r.iva());
        assertEquals(d("22610.00"), r.total());
        assertEquals(2, r.pagos().size());
        assertEquals("Tarjeta", r.pagos().get(0).medio());
        assertEquals("AUT-889", r.pagos().get(0).referencia());
        assertEquals(d("12610.00"), r.pagos().get(0).monto());
        assertEquals(d("15000.00"), r.pagos().get(1).recibido());
        // el cambio es lo recibido en efectivo menos lo cobrado en efectivo
        assertEquals(d("5000.00"), r.cambio());
        assertTrue(r.marcas().isEmpty());
    }

    @Test
    void sinEfectivoRecibidoElCambioEsCero() {
        venta(cabecera(true, false, false, "PAGADA"), List.of(lineaSimple()), List.of(efectivo("22610.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertEquals(0, r.cambio().compareTo(BigDecimal.ZERO));
    }

    @Test
    void unPagoConSaldoAFavorApareceComoSaldoAFavorEntreLosPagosYNoEntraEnElCambio() {
        venta(cabecera(true, false, false, "PAGADA"), List.of(lineaSimple()),
                List.of(new PagoDeVenta("Saldo a favor", TipoMedio.SALDO_A_FAVOR, d("10000.00"), null, null),
                        efectivo("12610.00", "13000.00")));

        Recibo r = servicio.recibo(VENTA);

        assertEquals(TipoMedio.SALDO_A_FAVOR, r.pagos().get(0).tipo());
        assertEquals(d("10000.00"), r.pagos().get(0).monto());
        assertEquals(d("390.00"), r.cambio());
    }

    // ------------------------------------------------------- el IVA (RF-34)

    @Test
    void empresaNoResponsableNoMuestraIva() {
        venta(cabecera(false, false, false, "PAGADA", "0.00"),
                List.of(linea("Celular económico", 2, "10000.00", "1000.00", "0.00", "19000.00", 0, null)),
                List.of(efectivo("19000.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertNull(r.iva(), "una empresa que no es responsable de IVA no discrimina el impuesto");
        assertNull(r.lineas().get(0).iva());
    }

    @Test
    void unaVentaConIvaGuardadoLoSigueMostrandoAunqueLaEmpresaYaNoSeaResponsable() {
        // se vendió cuando la empresa era responsable y después dejó de serlo: el total ya lleva ese IVA
        venta(cabecera(false, false, false, "PAGADA", "3610.00"), List.of(lineaSimple()),
                List.of(efectivo("22610.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertEquals(d("3610.00"), r.iva());
        assertEquals(d("3610.00"), r.lineas().get(0).iva());
    }

    @Test
    void empresaResponsableMuestraElIvaAunqueSeaCero() {
        venta(cabecera(true, false, false, "PAGADA"),
                List.of(linea("Libro", 1, "10000.00", "0.00", "0.00", "10000.00", 0, null)),
                List.of(efectivo("10000.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertEquals(d("3610.00"), r.iva());
        assertEquals(d("0.00"), r.lineas().get(0).iva());
    }

    // ------------------------------------------------------- el impuesto al consumo (INC)

    /** El caso compartido: A (IVA 19 %) y B (INC 8 %) de 10 000, 2 000 de descuento: IVA 1 710, INC 720, total 20 430. */
    private void ventaMezclada(boolean responsableIva) {
        venta(cabecera(responsableIva, false, false, "PAGADA", "2430.00", "720.00"),
                List.of(linea("Producto A", 1, "10000.00", "1000.00", "1710.00", "10710.00", 0, null),
                        lineaInc("Producto B", "10000.00", "1000.00", "720.00", "9720.00")),
                List.of(efectivo("20430.00", null)));
    }

    @Test
    void ventaMezcladaEntregaElIvaSinElIncYElIncAparte() {
        ventaMezclada(true);

        Recibo r = servicio.recibo(VENTA);

        assertEquals(d("1710.00"), r.iva(), "iva ya sin el INC: 2 430 - 720");
        assertEquals(d("720.00"), r.inc());
        assertEquals(List.of("IVA", "INC"), r.lineas().stream().map(Recibo.LineaDeRecibo::claseImpuesto).toList());
        assertEquals(d("1710.00"), r.lineas().get(0).iva());
        assertEquals(d("720.00"), r.lineas().get(1).iva(), "el impuesto de la línea INC es su INC");
    }

    @Test
    void ventaSinIncLlevaIncNuloYElIvaDeSiempre() {
        venta(cabecera(true, false, false, "PAGADA"), List.of(lineaSimple()), List.of(efectivo("22610.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertNull(r.inc());
        assertEquals(d("3610.00"), r.iva());
        assertEquals("IVA", r.lineas().get(0).claseImpuesto());
    }

    @Test
    void empresaNoResponsableDeIvaConSoloIncMuestraElIncYNoElIva() {
        // el IVA que se mira es iva - inc: aquí 720 - 720 = 0 y la empresa no es responsable de IVA
        venta(cabecera(false, false, false, "PAGADA", "720.00", "720.00"),
                List.of(lineaInc("Producto B", "10000.00", "0.00", "720.00", "10720.00")),
                List.of(efectivo("10720.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertNull(r.iva(), "sin IVA que mostrar y sin ser responsable, la fila de IVA no sale");
        assertEquals(d("720.00"), r.inc());
        assertEquals(d("720.00"), r.lineas().get(0).iva(), "la línea INC muestra su impuesto");
        assertEquals("INC", r.lineas().get(0).claseImpuesto());
    }

    @Test
    void empresaResponsableDeIvaConSoloIncMuestraElIvaEnCero() {
        venta(cabecera(true, false, false, "PAGADA", "720.00", "720.00"),
                List.of(lineaInc("Producto B", "10000.00", "0.00", "720.00", "10720.00")),
                List.of(efectivo("10720.00", null)));

        Recibo r = servicio.recibo(VENTA);

        assertEquals(0, r.iva().signum(), "responsable de IVA: la fila de IVA sale aunque sea 0");
        assertEquals(d("720.00"), r.inc());
    }

    // ------------------------------------------------------- las marcas

    @Test
    void marcasDeEncargoYDomicilio() {
        venta(cabecera(true, true, false, "PAGADA"),
                List.of(linea("Pastillas de freno", 3, "10000.00", "0.00", "0.00", "30000.00", 2,
                                LocalDate.of(2026, 12, 3)),
                        linea("Aceite", 1, "5000.00", "0.00", "0.00", "5000.00", 0, null),
                        linea("Filtro", 1, "5000.00", "0.00", "0.00", "5000.00", 1, LocalDate.of(2027, 1, 9))),
                List.of(efectivo("40000.00", null)));

        List<String> marcas = servicio.recibo(VENTA).marcas();

        assertEquals(List.of(
                "Encargo — entrega estimada: 03/12/2026",
                "Encargo — entrega estimada: 09/01/2027",
                "Domicilio",
                "Entrega: Calle 1 # 2-3, Cali · Tel. 3001112233 · Recibe: Ana Pérez"), marcas);
    }

    @Test
    void elContraEntregaPendienteSeMarcaPorCobrarYNoTienePagos() {
        venta(cabecera(true, true, true, "PENDIENTE"), List.of(lineaSimple()), List.of());

        Recibo r = servicio.recibo(VENTA);

        assertTrue(r.marcas().contains("Domicilio"));
        assertTrue(r.marcas().contains("Pago contra entrega — por cobrar"));
        assertTrue(r.pagos().isEmpty());
        assertEquals(0, r.cambio().compareTo(BigDecimal.ZERO));
    }

    @Test
    void elContraEntregaYaCobradoNoSeMarcaPorCobrar() {
        venta(cabecera(true, true, true, "PAGADA"), List.of(lineaSimple()), List.of(efectivo("22610.00", "23000.00")));

        Recibo r = servicio.recibo(VENTA);

        assertFalse(r.marcas().contains("Pago contra entrega — por cobrar"));
        assertEquals(1, r.pagos().size());
    }

    // ------------------------------------------------------- de quién es la venta

    @Test
    void reciboDeOtraEmpresaEs404() {
        // la venta existe en otra empresa: para esta, el repositorio no la encuentra
        when(repositorio.cabecera(EMPRESA, 55L)).thenReturn(Optional.empty());

        var e = assertThrows(RecursoNoEncontradoException.class, () -> servicio.recibo(55L));

        assertEquals("La venta no existe.", e.getMessage());
        verify(repositorio).cabecera(EMPRESA, 55L);
    }

    // ------------------------------------------------------- el costo nunca sale

    @Test
    void elReciboNoTraeCosto() {
        List<String> prohibidos = List.of("costo", "utilidad", "margen", "ganancia");
        List<String> encontrados = new ArrayList<>();
        for (Class<?> tipo : List.of(Recibo.class, Recibo.LineaDeRecibo.class, Recibo.PagoDeRecibo.class)) {
            for (RecordComponent campo : tipo.getRecordComponents()) {
                String nombre = campo.getName().toLowerCase();
                for (String p : prohibidos) {
                    if (nombre.contains(p)) {
                        encontrados.add(tipo.getSimpleName() + "." + campo.getName());
                    }
                }
            }
        }

        assertTrue(encontrados.isEmpty(), "el recibo trae campos de costo: " + encontrados);
    }
}

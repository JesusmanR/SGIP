package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import co.com.bspstore.sgip.logica.ServicioDevoluciones;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import co.com.bspstore.sgip.logica.informes.ServicioInformeVentas;
import co.com.bspstore.sgip.logica.venta.Descuento;
import co.com.bspstore.sgip.logica.venta.TipoDescuento;
import co.com.bspstore.sgip.util.Hoy;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las ventas netas (RF-59) contra el esquema real: las fórmulas, lo que cuenta en cada lado (una venta
 * devuelta por completo, un contra entrega por cobrar, una devolución de otro período), el vendedor de la
 * devolución, los bordes del período, el aislamiento por empresa, cuántas consultas cuesta y el Excel.
 *
 * Las ventas y las devoluciones se crean con los servicios reales de la caja ({@link EscenarioDeVentas}), así que el
 * kárdex es el verdadero; solo cuando una prueba necesita una fecha distinta se mueve con un {@code UPDATE}
 * de {@code ventas.fecha} o {@code devoluciones.creado_en} (la caja siempre escribe «ahora»). Crea sus
 * empresas y las borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class InformeVentasConBaseTest {

    @Autowired ServicioInformeVentas informe;
    @Autowired ServicioVentas ventas;
    @Autowired ServicioDevoluciones devoluciones;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired Clock reloj;
    @MockitoSpyBean JdbcClient jdbc;

    private final List<CajaDePrueba> cajasCreadas = new ArrayList<>();
    private LocalDate hoy;
    private Periodo deHoy;

    @BeforeEach
    void preparar() {
        hoy = Hoy.de(reloj);
        deHoy = new Periodo(hoy, hoy);
    }

    @AfterEach
    void borrarLoQueCreo() {
        RuntimeException primero = null;
        for (CajaDePrueba creada : cajasCreadas) {
            try {
                creada.borrar();
            } catch (RuntimeException e) {
                primero = primero == null ? e : primero;
            }
        }
        if (primero != null) {
            throw primero;
        }
    }

    private CajaDePrueba nuevaCaja(String nombre) {
        CajaDePrueba caja = CajaDePrueba.crear(nombre, jdbc, plataforma, categorias, proveedores, clientes);
        cajasCreadas.add(caja);
        return caja;
    }

    private EscenarioDeVentas escenario() {
        return new EscenarioDeVentas(nuevaCaja("Ventas netas"), ventas, devoluciones, reloj).armar();
    }

    /** Una empresa con el IVA, los turnos y los productos A y B, para las pruebas que arman su propia venta. */
    private EscenarioDeVentas vacio() {
        EscenarioDeVentas e = new EscenarioDeVentas(nuevaCaja("Ventas netas"), ventas, devoluciones, reloj);
        e.caja.responsableDeIva19();
        e.caja.abrirTurno(e.caja.administradorId);
        e.caja.abrirTurno(e.caja.vendedorId);
        e.a = e.caja.producto("A", 100, "10000");
        e.b = e.caja.producto("B", 100, "7000");
        e.caja.entrarComoAdministrador();
        return e;
    }

    private InformeVentas por(Agrupacion agrupar) {
        return informe.pagina(deHoy, agrupar, 0, 200);
    }

    private static void igual(String esperado, BigDecimal real, String que) {
        assertTrue(new BigDecimal(esperado).compareTo(real) == 0, que + ": esperaba " + esperado + " y fue " + real);
    }

    private static void fila(Fila f, Integer id, String nombre, long vendidas, long devueltas, String subtotal,
                             String descuentos, String iva, String vendido, String devoluciones, String neto) {
        assertEquals(id, f.id(), nombre);
        assertEquals(nombre, f.nombre());
        assertEquals(vendidas, f.vendidas(), nombre + ": vendidas");
        assertEquals(devueltas, f.devueltas(), nombre + ": devueltas");
        igual(subtotal, f.subtotal(), nombre + ": subtotal");
        igual(descuentos, f.descuentos(), nombre + ": descuentos");
        igual(iva, f.iva(), nombre + ": IVA");
        igual("0", f.inc(), nombre + ": INC (el escenario no lo usa)");
        igual(vendido, f.vendido(), nombre + ": vendido");
        igual(devoluciones, f.devoluciones(), nombre + ": devoluciones");
        igual(neto, f.neto(), nombre + ": neto");
    }

    private void moverVenta(Long venta, Integer empresa, LocalDateTime fecha) {
        // La caja escribe «ahora»; para probar los bordes del período se mueve la fecha de la venta ya registrada.
        jdbc.sql("UPDATE ventas SET fecha = :f WHERE empresa_id = :e AND venta_id = :v")
                .param("f", fecha).param("e", empresa).param("v", venta).update();
    }

    private void moverDevolucion(Long devolucion, Integer empresa, LocalDateTime fecha) {
        jdbc.sql("UPDATE devoluciones SET creado_en = :f WHERE empresa_id = :e AND devolucion_id = :d")
                .param("f", fecha).param("e", empresa).param("d", devolucion).update();
    }

    private static BigDecimal sumaDeNetos(InformeVentas informe) {
        return informe.filas().stream().map(Fila::neto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Map<String, Fila> porNombre(InformeVentas informe) {
        Map<String, Fila> filas = new HashMap<>();
        informe.filas().forEach(f -> filas.put(f.nombre(), f));
        return filas;
    }

    /** Una venta de una línea por producto, del administrador, a 11 900 con IVA cada una. */
    private void venderUnaDeCadaUno(EscenarioDeVentas e, List<Integer> productos) {
        List<LineaSolicitada> lineas = productos.stream()
                .map(p -> new LineaSolicitada(p, null, 1, null, null)).toList();
        e.vender(e.caja.clienteId, lineas, null,
                new BigDecimal("11900").multiply(BigDecimal.valueOf(productos.size())).toPlainString(), null);
    }

    // ------------------------------------------------------------------------------ las fórmulas

    @Test
    void formulas() {
        EscenarioDeVentas e = escenario();

        InformeVentas porProducto = por(Agrupacion.PRODUCTO);

        assertEquals("producto", porProducto.agrupar());
        assertEquals(deHoy, porProducto.periodo());
        InformeVentas.Totales t = porProducto.totales();
        assertEquals(11, t.vendidas());
        assertEquals(3, t.devueltas());
        igual("77000", t.subtotal(), "subtotal");
        igual("2000", t.descuentos(), "descuentos");
        igual("14250", t.iva(), "IVA");
        igual("0", t.inc(), "INC (el escenario no lo usa)");
        igual("89250", t.vendido(), "vendido = 77 000 - 2 000 + 14 250");
        igual("29750", t.devoluciones(), "devoluciones = 17 850 + 11 900");
        igual("59500", t.neto(), "neto = 89 250 - 29 750");
        assertEquals(3, porProducto.totalFilas());
        // De mayor a menor neto: B 24 990, A 23 800, C 10 710.
        assertEquals(3, porProducto.filas().size());
        fila(porProducto.filas().get(0), e.b, "Producto B", 4, 1, "28000", "438", "5237", "32799", "7809", "24990");
        fila(porProducto.filas().get(1), e.a, "Producto A", 4, 2, "40000", "1562", "7303", "45741", "21941", "23800");
        fila(porProducto.filas().get(2), e.c, "Producto C", 3, 0, "9000", "0", "1710", "10710", "0", "10710");

        InformeVentas porVendedor = por(Agrupacion.VENDEDOR);

        assertEquals("vendedor", porVendedor.agrupar());
        assertEquals(2, porVendedor.totalFilas());
        fila(porVendedor.filas().get(0), e.caja.vendedorId, "Vendedor", 5, 1, "44000", "0", "8360", "52360",
                "11900", "40460");
        fila(porVendedor.filas().get(1), e.caja.administradorId, "Prueba", 6, 2, "33000", "2000", "5890", "36890",
                "17850", "19040");
        // Por producto o por vendedor, los totales son los mismos y las filas suman los totales.
        assertEquals(t, porVendedor.totales());
        // Contra la base: «vendido» es lo que dice ventas.total (todo con IVA) y el envío, que el informe no
        // suma, hoy es siempre 0. Si el envío deja de ser 0 esta prueba avisa: vendido ya no cuadraría.
        Map<String, Object> deLaBase = jdbc.sql("""
                        SELECT SUM(total) AS total, SUM(envio) AS envio FROM ventas
                         WHERE empresa_id = :e AND fecha >= :inicio AND fecha < :fin
                        """)
                .param("e", e.caja.empresa.empresaId).param("inicio", deHoy.inicio()).param("fin", deHoy.fin())
                .query().singleRow();
        assertEquals(0, ((BigDecimal) deLaBase.get("total")).compareTo(t.vendido()),
                "vendido = Σ ventas.total del período");
        igual("89250", (BigDecimal) deLaBase.get("total"), "Σ ventas.total");
        assertEquals(0, ((BigDecimal) deLaBase.get("envio")).signum(),
                "el envío debe ser 0: el informe no lo suma");
        igual("59500", sumaDeNetos(porProducto), "Σ netos por producto");
        igual("59500", sumaDeNetos(porVendedor), "Σ netos por vendedor");
    }

    /**
     * El caso compartido con la caja: C (IVA 19 %, regla propia) y D (INC 8 %, sin regla propia) de 10 000, con
     * 2 000 de descuento sobre la compra: IVA 1 710, INC 720, vendido 20 430.
     */
    private EscenarioDeVentas ventaMezclada() {
        EscenarioDeVentas e = vacio();
        jdbc.sql("UPDATE empresa_config SET responsable_inc = TRUE WHERE empresa_id = :e")
                .param("e", e.caja.empresa.empresaId).update();
        Integer c = e.caja.producto("C", 100, "10000");
        Integer d = e.caja.producto("D", 100, "10000");
        jdbc.sql("""
                INSERT INTO reglas_iva (empresa_id, producto_id, tipo_impuesto_id, vigente_desde)
                SELECT :e, :p, tipo_impuesto_id, '2026-01-01' FROM tipos_impuesto WHERE codigo = 'IVA_19'
                """).param("e", e.caja.empresa.empresaId).param("p", c).update();
        e.vender(e.caja.clienteId, List.of(new LineaSolicitada(c, null, 1, null, null),
                new LineaSolicitada(d, null, 1, null, null)),
                new Descuento(TipoDescuento.PESOS, new BigDecimal("2000")), "20430", null);
        return e;
    }

    @Test
    void laVentaMezcladaSeparaElIvaDelIncYElVendidoLosSuma() {
        ventaMezclada();

        InformeVentas porProducto = por(Agrupacion.PRODUCTO);

        InformeVentas.Totales t = porProducto.totales();
        igual("20000", t.subtotal(), "subtotal");
        igual("2000", t.descuentos(), "descuentos");
        igual("1710", t.iva(), "IVA solo de las líneas IVA, no 2 430");
        igual("720", t.inc(), "INC");
        igual("20430", t.vendido(), "vendido = 20 000 - 2 000 + 1 710 + 720");
        igual("20430", t.neto(), "neto");
        assertEquals(2, porProducto.filas().size());
        Fila deIva = porNombre(porProducto).get("Producto C");
        igual("1710", deIva.iva(), "C: IVA");
        igual("0", deIva.inc(), "C: INC");
        igual("10710", deIva.vendido(), "C: vendido");
        Fila deInc = porNombre(porProducto).get("Producto D");
        igual("0", deInc.iva(), "D: IVA");
        igual("720", deInc.inc(), "D: INC");
        igual("9720", deInc.vendido(), "D: vendido");
        assertEquals(t, por(Agrupacion.VENDEDOR).totales(), "por vendedor, los mismos totales");
    }

    @Test
    void elExcelDeLaVentaMezcladaTraeLaColumnaDeImpuestoAlConsumo() throws IOException {
        ventaMezclada();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();

        informe.escribirExcel(deHoy, Agrupacion.PRODUCTO, salida);

        Hoja hoja = leer(salida.toByteArray(), "Producto");
        assertEquals(1710, numero(hoja.porEtiqueta(), "IVA"), 0.001);
        assertEquals(720, numero(hoja.porEtiqueta(), "Impuesto al consumo"), 0.001);
        assertEquals(20430, numero(hoja.porEtiqueta(), "Vendido (con impuestos)"), 0.001);
        assertTrue(hoja.encabezados().contains("Impuesto al consumo"), hoja.encabezados().toString());
    }

    @Test
    void anuladaCuentaEnLosDosLados() {
        EscenarioDeVentas e = vacio();
        Long venta = e.vender(e.caja.clienteId, List.of(new LineaSolicitada(e.a, null, 2, null, null)), null,
                "23800", null).id();
        e.anular(venta, "23800");
        assertEquals("ANULADA", jdbc.sql("SELECT estado FROM ventas WHERE empresa_id = :e AND venta_id = :v")
                .param("e", e.caja.empresa.empresaId).param("v", venta).query(String.class).single());

        InformeVentas resultado = por(Agrupacion.PRODUCTO);

        assertEquals(2, resultado.totales().vendidas(), "la venta anulada sigue contando como vendida");
        assertEquals(2, resultado.totales().devueltas(), "y su devolución como devuelta");
        igual("23800", resultado.totales().vendido(), "vendido");
        igual("23800", resultado.totales().devoluciones(), "devoluciones");
        igual("0", resultado.totales().neto(), "el neto cuadra con la plata: se cobró y se devolvió lo mismo");
        assertEquals(1, resultado.totalFilas());
    }

    @Test
    void contraEntregaCuenta() {
        EscenarioDeVentas e = vacio();
        Long venta = e.contraEntrega(e.b, 1).id();
        assertEquals("PENDIENTE", jdbc.sql("SELECT estado_pago FROM ventas WHERE empresa_id = :e AND venta_id = :v")
                .param("e", e.caja.empresa.empresaId).param("v", venta).query(String.class).single(),
                "sigue por cobrar");

        InformeVentas resultado = por(Agrupacion.PRODUCTO);

        assertEquals(1, resultado.totales().vendidas(), "ya salió del inventario");
        igual("8330", resultado.totales().vendido(), "7 000 + 1 330 de IVA");
        igual("8330", resultado.totales().neto(), "neto");
    }

    @Test
    void devolucionAlVendedorDeLaVenta() {
        EscenarioDeVentas e = escenario();
        assertEquals(e.caja.administradorId, jdbc.sql("""
                        SELECT registrado_por FROM devoluciones WHERE empresa_id = :e AND devolucion_id = :d
                        """).param("e", e.caja.empresa.empresaId).param("d", e.devolucionParcialDeV2)
                .query(Integer.class).single(), "la registró el administrador");

        Map<String, Fila> porVendedor = porNombre(por(Agrupacion.VENDEDOR));

        assertEquals(1, porVendedor.get("Vendedor").devueltas(), "se le devuelve al vendedor de la venta");
        igual("11900", porVendedor.get("Vendedor").devoluciones(), "la parcial de V2 es del vendedor");
        igual("17850", porVendedor.get("Prueba").devoluciones(), "al administrador solo le toca su venta anulada");
    }

    @Test
    void devolucionDeOtroPeriodoDaNetoNegativo() {
        EscenarioDeVentas e = vacio();
        e.caja.entrarComoVendedor();
        Long venta = e.vender(e.caja.clienteId, List.of(new LineaSolicitada(e.a, null, 1, null, null)), null,
                "11900", null).id();
        e.caja.entrarComoAdministrador();
        e.anular(venta, "11900");
        // La venta fue hace 40 días (siempre antes del primer día del mes); la devolución es de hoy.
        moverVenta(venta, e.caja.empresa.empresaId, hoy.minusDays(40).atTime(10, 0));

        InformeVentas esteDia = por(Agrupacion.PRODUCTO);

        assertEquals(0, esteDia.totales().vendidas());
        assertEquals(1, esteDia.totales().devueltas());
        igual("-11900", esteDia.totales().neto(), "se devolvió lo que se vendió en otro período");
        igual("-11900", esteDia.filas().get(0).neto(), "la fila del producto");
        igual("-11900", por(Agrupacion.VENDEDOR).filas().get(0).neto(), "la fila del vendedor de la venta");

        // El período de la venta todavía no ve la devolución.
        InformeVentas elOtro = informe.pagina(new Periodo(hoy.minusDays(45), hoy.minusDays(35)),
                Agrupacion.PRODUCTO, 0, 50);
        assertEquals(1, elOtro.totales().vendidas());
        assertEquals(0, elOtro.totales().devueltas());
        igual("11900", elOtro.totales().neto(), "neto de ese período");
    }

    @Test
    void descuentosDeLineaIgualanCabecera() {
        EscenarioDeVentas e = escenario();

        List<Map<String, Object>> ventasDeLaEmpresa = jdbc.sql("""
                        SELECT v.venta_id, v.descuento AS cabecera, COALESCE(SUM(i.descuento), 0) AS lineas
                          FROM ventas v
                          LEFT JOIN venta_items i ON i.empresa_id = v.empresa_id AND i.venta_id = v.venta_id
                         WHERE v.empresa_id = :e
                         GROUP BY v.venta_id, v.descuento
                        """)
                .param("e", e.caja.empresa.empresaId).query().listOfRows();

        assertEquals(5, ventasDeLaEmpresa.size());
        for (Map<String, Object> venta : ventasDeLaEmpresa) {
            assertEquals(0, ((BigDecimal) venta.get("cabecera")).compareTo((BigDecimal) venta.get("lineas")),
                    "los descuentos de las líneas suman el de la venta " + venta.get("venta_id"));
        }
        assertTrue(ventasDeLaEmpresa.stream()
                .anyMatch(v -> ((BigDecimal) v.get("cabecera")).signum() > 0), "el escenario sí tiene descuentos");
    }

    // --------------------------------------------------------------------------- el período

    /**
     * Ocho ventas de un mismo producto, cada una de una cantidad que es una potencia de dos para leer en la suma
     * cuáles entraron, y cada una anulada. Las fechas de la venta y de la devolución se mueven a los bordes
     * del día, de a una en cada lado: hoy 00:00:00 y 23:59:59 entran; mañana 00:00:00 y ayer 23:59:59 no.
     */
    @Test
    void unDiaIncluyeHastaLas2359() {
        EscenarioDeVentas e = vacio();
        Integer empresa = e.caja.empresa.empresaId;
        Integer z = e.caja.producto("Z", 1000, "10000");
        LocalDateTime inicio = hoy.atStartOfDay();
        LocalDateTime mediodia = hoy.atTime(12, 0);
        LocalDateTime fin = hoy.atTime(23, 59, 59);
        LocalDateTime manana = hoy.plusDays(1).atStartOfDay();
        LocalDateTime ayer = hoy.minusDays(1).atTime(23, 59, 59);
        // cantidad, fecha de la venta, fecha de la devolución
        Object[][] casos = {
                {1, inicio, mediodia}, {2, fin, mediodia}, {4, manana, mediodia}, {8, ayer, mediodia},
                {16, mediodia, inicio}, {32, mediodia, fin}, {64, mediodia, manana}, {128, mediodia, ayer}};
        for (Object[] caso : casos) {
            int cantidad = (Integer) caso[0];
            String total = new BigDecimal("11900").multiply(BigDecimal.valueOf(cantidad)).toPlainString();
            Long venta = e.vender(e.caja.clienteId, List.of(new LineaSolicitada(z, null, cantidad, null, null)),
                    null, total, null).id();
            Long devolucion = e.anular(venta, total).id();
            moverVenta(venta, empresa, (LocalDateTime) caso[1]);
            moverDevolucion(devolucion, empresa, (LocalDateTime) caso[2]);
        }

        InformeVentas resultado = por(Agrupacion.PRODUCTO);

        // Entran las ventas de 1, 2, 16, 32, 64 y 128; las devoluciones de 1, 2, 4, 8, 16 y 32.
        assertEquals(1 + 2 + 16 + 32 + 64 + 128, resultado.totales().vendidas(), "ventas del día, semiabierto");
        assertEquals(1 + 2 + 4 + 8 + 16 + 32, resultado.totales().devueltas(), "devoluciones del día, semiabierto");
    }

    @Test
    void porOmisionElMesEnCursoHastaHoy() {
        assertEquals(new Periodo(hoy.withDayOfMonth(1), hoy), informe.periodo(null, null));
    }

    // ------------------------------------------------------------------------------ agrupar

    @Test
    void agruparInvalido() {
        FiltroInvalidoException e = assertThrows(FiltroInvalidoException.class, () -> Agrupacion.de("cliente"));
        assertEquals("Agrupa por producto o por vendedor.", e.getMessage());
        assertEquals(Agrupacion.PRODUCTO, Agrupacion.de(null));
        assertEquals(Agrupacion.VENDEDOR, Agrupacion.de(" VENDEDOR "));
    }

    // ------------------------------------------------------------------------------- la empresa

    @Test
    void otraEmpresaNoCuenta() {
        // La otra empresa tiene las mismas ventas, con los mismos consecutivos: un cruce sin empresa las
        // contaría dos veces.
        escenario();
        EscenarioDeVentas propia = escenario();
        propia.caja.entrarComoAdministrador();

        InformeVentas porProducto = por(Agrupacion.PRODUCTO);
        InformeVentas porVendedor = por(Agrupacion.VENDEDOR);

        assertEquals(11, porProducto.totales().vendidas());
        assertEquals(3, porProducto.totales().devueltas());
        igual("59500", porProducto.totales().neto(), "neto propio");
        assertEquals(3, porProducto.totalFilas());
        assertEquals(2, porVendedor.totalFilas());
        assertTrue(porProducto.filas().stream().allMatch(f ->
                List.of(propia.a, propia.b, propia.c).contains(f.id())), "ningún producto ajeno");
        assertTrue(porVendedor.filas().stream().allMatch(f ->
                List.of(propia.caja.administradorId, propia.caja.vendedorId).contains(f.id())), "ningún vendedor ajeno");
    }

    // --------------------------------------------------------------------- tabla y paginación

    @Test
    void laPaginaTrae200ComoMaximoYElOrdenDesempataPorId() {
        EscenarioDeVentas e = vacio();
        List<Integer> productos = new ArrayList<>();
        for (int i = 0; i < 205; i++) {
            productos.add(e.caja.producto("M" + i, 5, "10000"));
        }
        venderUnaDeCadaUno(e, productos.subList(0, 150));
        venderUnaDeCadaUno(e, productos.subList(150, 205));

        InformeVentas primera = informe.pagina(deHoy, Agrupacion.PRODUCTO, 0, 500);

        assertEquals(200, primera.filas().size(), "con tamano=500 se usan 200");
        assertEquals(205, primera.totalFilas());
        assertEquals(205, primera.totales().vendidas());
        InformeVentas segunda = informe.pagina(deHoy, Agrupacion.PRODUCTO, 1, 500);
        assertEquals(5, segunda.filas().size(), "la segunda página trae el resto");
        assertEquals(50, informe.pagina(deHoy, Agrupacion.PRODUCTO, 0, 0).filas().size(), "sin tamaño válido, 50");
        // Todas valen lo mismo: el desempate por id da el orden de creación y no repite ni pierde ninguna.
        List<Integer> ids = new ArrayList<>(primera.filas().stream().map(Fila::id).toList());
        ids.addAll(segunda.filas().stream().map(Fila::id).toList());
        assertEquals(productos, ids);
    }

    @Test
    void sinVentasDaCeros() {
        vacio();

        InformeVentas resultado = por(Agrupacion.PRODUCTO);

        assertEquals(0, resultado.totales().vendidas());
        igual("0", resultado.totales().neto(), "neto");
        igual("0", resultado.totales().subtotal(), "subtotal");
        assertTrue(resultado.filas().isEmpty());
        assertEquals(0, resultado.totalFilas());
    }

    // ---------------------------------------------------------------------------- las consultas

    @Test
    void consultasConstantes() {
        EscenarioDeVentas e = vacio();
        e.vender(e.caja.clienteId, List.of(new LineaSolicitada(e.a, null, 1, null, null)), null, "11900", null);
        long conUno = consultasDeLaPagina(Agrupacion.PRODUCTO);
        long conUnoPorVendedor = consultasDeLaPagina(Agrupacion.VENDEDOR);

        List<Integer> muchos = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            muchos.add(e.caja.producto("N" + i, 5, "10000"));
        }
        venderUnaDeCadaUno(e, muchos);
        long conSesenta = consultasDeLaPagina(Agrupacion.PRODUCTO);
        long conSesentaPorVendedor = consultasDeLaPagina(Agrupacion.VENDEDOR);

        assertEquals(conUno, conSesenta, "el número de consultas no puede depender de cuántos productos haya");
        assertEquals(conUnoPorVendedor, conSesentaPorVendedor);
        assertTrue(conSesenta <= 2, "totales y página: fueron " + conSesenta);
        assertTrue(conSesentaPorVendedor <= 2, "totales y página: fueron " + conSesentaPorVendedor);
    }

    private long consultasDeLaPagina(Agrupacion agrupar) {
        Mockito.clearInvocations(jdbc);
        InformeVentas resultado = informe.pagina(deHoy, agrupar, 0, 50);
        assertFalse(resultado.filas().isEmpty());
        return Mockito.mockingDetails(jdbc).getInvocations().stream()
                .filter(llamada -> llamada.getMethod().getName().equals("sql"))
                .count();
    }

    // -------------------------------------------------------------------------------- el Excel

    private record Hoja(Map<String, Row> porEtiqueta, List<String> encabezados, List<Row> filas) {
    }

    private static Hoja leer(byte[] contenido, String primeraColumna) throws IOException {
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(contenido))) {
            Map<String, Row> porEtiqueta = new HashMap<>();
            List<Row> filas = new ArrayList<>();
            List<String> encabezados = new ArrayList<>();
            boolean enTabla = false;
            for (Row fila : libro.getSheetAt(0)) {
                String primera = texto(fila.getCell(0));
                if (enTabla) {
                    filas.add(fila);
                } else if (primeraColumna.equals(primera) && "Vendidas".equals(texto(fila.getCell(1)))) {
                    enTabla = true;
                    fila.forEach(c -> encabezados.add(texto(c)));
                } else if (primera != null) {
                    porEtiqueta.put(primera, fila);
                }
            }
            return new Hoja(porEtiqueta, encabezados, filas);
        }
    }

    @Test
    void excel() throws IOException {
        EscenarioDeVentas e = escenario();
        // Un nombre que empieza por = no puede volverse fórmula.
        jdbc.sql("UPDATE productos SET nombre = '=SUMA(1+1)' WHERE empresa_id = :e AND producto_id = :p")
                .param("e", e.caja.empresa.empresaId).param("p", e.b).update();
        InformeVentas pantalla = por(Agrupacion.PRODUCTO);

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(deHoy, Agrupacion.PRODUCTO, salida);

        Hoja hoja = leer(salida.toByteArray(), "Producto");
        assertEquals(hoy.toString(), texto(hoja.porEtiqueta().get("Desde").getCell(1)));
        assertEquals(hoy.toString(), texto(hoja.porEtiqueta().get("Hasta").getCell(1)));
        assertEquals("Producto", texto(hoja.porEtiqueta().get("Agrupar por").getCell(1)));
        assertEquals(11, numero(hoja.porEtiqueta(), "Unidades vendidas"), 0.001);
        assertEquals(3, numero(hoja.porEtiqueta(), "Unidades devueltas"), 0.001);
        assertEquals(77000, numero(hoja.porEtiqueta(), "Subtotal"), 0.001);
        assertEquals(2000, numero(hoja.porEtiqueta(), "Descuentos"), 0.001);
        assertEquals(14250, numero(hoja.porEtiqueta(), "IVA"), 0.001);
        assertFalse(hoja.porEtiqueta().containsKey("Impuesto al consumo"), "sin INC no hay total de INC");
        assertEquals(89250, numero(hoja.porEtiqueta(), "Vendido (con impuestos)"), 0.001);
        assertEquals(29750, numero(hoja.porEtiqueta(), "Devoluciones"), 0.001);
        assertEquals(59500, numero(hoja.porEtiqueta(), "Ingreso neto"), 0.001);
        assertEquals("\"$\"#,##0", hoja.porEtiqueta().get("Ingreso neto").getCell(1).getCellStyle()
                .getDataFormatString(), "el neto va en pesos");
        assertEquals("#,##0", hoja.porEtiqueta().get("Unidades vendidas").getCell(1).getCellStyle()
                .getDataFormatString(), "las unidades");
        // Sin impuesto al consumo en el período, las columnas de siempre.
        assertEquals(List.of("Producto", "Vendidas", "Devueltas", "Subtotal", "Descuentos", "IVA",
                "Vendido", "Devoluciones", "Neto"), hoja.encabezados());
        assertEquals(pantalla.totalFilas(), hoja.filas().size(), "la tabla completa, sin paginar");

        Row primera = hoja.filas().get(0);
        assertEquals("=SUMA(1+1)", texto(primera.getCell(0)), "B es la de mayor neto");
        assertEquals(CellType.STRING, primera.getCell(0).getCellType());
        assertTrue(primera.getCell(0).getCellStyle().getQuotePrefixed(), "el texto no es fórmula");
        assertEquals(4, primera.getCell(1).getNumericCellValue(), 0.001);
        assertEquals(1, primera.getCell(2).getNumericCellValue(), 0.001);
        assertEquals(24990, primera.getCell(8).getNumericCellValue(), 0.001);
        assertEquals("#,##0", primera.getCell(1).getCellStyle().getDataFormatString(), "unidades");
        for (int columna = 3; columna <= 8; columna++) {
            assertEquals("\"$\"#,##0", primera.getCell(columna).getCellStyle().getDataFormatString(),
                    "columna " + columna + " en pesos");
        }
    }

    @Test
    void elExcelPorVendedorDiceElNombreYTraeLasMismasCifras() throws IOException {
        escenario();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(deHoy, Agrupacion.VENDEDOR, salida);

        Hoja hoja = leer(salida.toByteArray(), "Vendedor");

        assertEquals("Vendedor", texto(hoja.porEtiqueta().get("Agrupar por").getCell(1)));
        assertEquals(59500, numero(hoja.porEtiqueta(), "Ingreso neto"), 0.001);
        assertEquals(2, hoja.filas().size());
        assertEquals("Vendedor", texto(hoja.filas().get(0).getCell(0)));
        assertEquals(40460, hoja.filas().get(0).getCell(8).getNumericCellValue(), 0.001); // sin INC, Neto en la 8
        assertEquals("Prueba", texto(hoja.filas().get(1).getCell(0)));
    }

    /** Con más de 100 filas (la ventana de SXSSF) ninguna se pierde ni se cuela una de otra empresa. */
    @Test
    void elExcelTraeTodasLasFilasPropiasConMasDeCien() throws IOException {
        escenario();                       // otra empresa, con ventas propias
        EscenarioDeVentas e = vacio();
        List<Integer> productos = new ArrayList<>();
        for (int i = 0; i < 130; i++) {
            productos.add(e.caja.producto("X" + i, 5, "10000"));
        }
        venderUnaDeCadaUno(e, productos);
        List<Fila> pantalla = informe.pagina(deHoy, Agrupacion.PRODUCTO, 0, 200).filas();

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(deHoy, Agrupacion.PRODUCTO, salida);

        Hoja hoja = leer(salida.toByteArray(), "Producto");
        assertEquals(130, hoja.filas().size(), "ni una menos ni una más");
        assertEquals(pantalla.stream().map(Fila::nombre).toList(),
                hoja.filas().stream().map(f -> texto(f.getCell(0))).toList(), "las mismas, en el mismo orden");
    }

    @Test
    void elExcelSeLlamaComoElInformeYElPeriodo() {
        Periodo periodo = new Periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 26));

        assertEquals("informe-ventas-netas-2026-11-01-2026-11-26.xlsx", informe.nombreDeArchivo(periodo));
    }

    private static String texto(Cell celda) {
        return celda != null && celda.getCellType() == CellType.STRING ? celda.getStringCellValue() : null;
    }

    private static double numero(Map<String, Row> filas, String etiqueta) {
        Row fila = filas.get(etiqueta);
        assertTrue(fila != null, "falta la fila «" + etiqueta + "» en el Excel");
        return fila.getCell(1).getNumericCellValue();
    }
}

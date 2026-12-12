package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.EncargoPendiente;
import co.com.bspstore.sgip.api.dto.InformePendientes;
import co.com.bspstore.sgip.api.dto.InformePendientes.Fila;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.SolicitudAutorizacion;
import co.com.bspstore.sgip.api.dto.SolicitudIngreso;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.api.dto.UnidadDevuelta;
import co.com.bspstore.sgip.api.dto.VentaRegistrada;
import co.com.bspstore.sgip.logica.ServicioDevoluciones;
import co.com.bspstore.sgip.logica.ServicioEncargos;
import co.com.bspstore.sgip.logica.ServicioInventario;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.logica.informes.EstadoDeReposicion;
import co.com.bspstore.sgip.logica.informes.ServicioInformePendientes;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Los pendientes de reposición (RF-69) contra el esquema real: qué encargos entran (los que siguen debiéndose),
 * cuáles no (entregados, devueltos, de una venta anulada), el estado que se calcula con la existencia de hoy,
 * quién vendió y quién autorizó, la cifra bajo cero igual a la del Panel, el aislamiento por empresa, el orden y
 * la página, cuántas consultas cuesta y el Excel.
 *
 * Las ventas, las recepciones y las devoluciones se crean con los servicios reales de la caja
 * ({@link EscenarioDeVentas}), así que el kárdex es el verdadero. Solo cuando una prueba necesita una fecha o un
 * dato que la caja no deja escribir se mueve con un {@code UPDATE}. Crea sus empresas y las borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class InformePendientesConBaseTest {

    private static final String PENDIENTE = "PENDIENTE";

    @Autowired ServicioInformePendientes informe;
    @Autowired ServicioVentas ventas;
    @Autowired ServicioDevoluciones devoluciones;
    @Autowired ServicioEncargos encargos;
    @Autowired ServicioInventario inventario;
    @Autowired RepositorioPanel panel;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired Clock reloj;
    @MockitoSpyBean JdbcClient jdbc;

    private final List<CajaDePrueba> cajasCreadas = new ArrayList<>();
    private LocalDate hoy;

    @BeforeEach
    void preparar() {
        hoy = Hoy.de(reloj);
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

    private CajaDePrueba nuevaCaja() {
        CajaDePrueba caja = CajaDePrueba.crear("Pendientes", jdbc, plataforma, categorias, proveedores, clientes);
        cajasCreadas.add(caja);
        return caja;
    }

    /** El escenario fijo de las ventas netas (con IVA del 19 %): la venta V4 es un encargo de 2 unidades de C. */
    private EscenarioDeVentas fijo() {
        return new EscenarioDeVentas(nuevaCaja(), ventas, devoluciones, reloj).armar();
    }

    /** Una empresa sin IVA (un producto de 10 000 vale 10 000), con los dos turnos abiertos y el administrador dentro. */
    private EscenarioDeVentas vacio() {
        EscenarioDeVentas e = new EscenarioDeVentas(nuevaCaja(), ventas, devoluciones, reloj);
        e.caja.abrirTurno(e.caja.administradorId);
        e.caja.abrirTurno(e.caja.vendedorId);
        e.caja.entrarComoAdministrador();
        return e;
    }

    private static String pesos(long valor) {
        return Long.toString(valor);
    }

    /** Vende {@code cantidad} de un producto de 10 000 sin IVA como encargo, entrega en {@code dias} días. */
    private VentaRegistrada encargo(EscenarioDeVentas e, Integer producto, int cantidad, int dias) {
        return e.vender(e.caja.clienteId,
                List.of(new LineaSolicitada(producto, null, cantidad, null, hoy.plusDays(dias))),
                null, pesos(10_000L * cantidad), EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
    }

    private Long itemDe(EscenarioDeVentas e, Long venta, Integer producto) {
        return jdbc.sql("SELECT item_id FROM venta_items WHERE empresa_id = :e AND venta_id = :v AND producto_id = :p")
                .param("e", e.caja.empresa.empresaId).param("v", venta).param("p", producto)
                .query(Long.class).single();
    }

    private InformePendientes pendientes() {
        return informe.pagina(EstadoDeReposicion.PENDIENTE, 0, 200);
    }

    private InformePendientes llegaron() {
        return informe.pagina(EstadoDeReposicion.LLEGO, 0, 200);
    }

    private static List<Long> ventasDe(InformePendientes r) {
        return r.filas().stream().map(Fila::ventaId).toList();
    }

    private void recibir(Integer producto, int cantidad) {
        inventario.ingresar(new SolicitudIngreso(producto, cantidad, "FAC-1", null));
    }

    // ------------------------------------------------------------------------------ qué entra

    @Test
    void encargoPendiente() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 1, "10000");
        VentaRegistrada v = encargo(e, producto, 3, 7);

        InformePendientes r = pendientes();

        assertEquals(PENDIENTE, r.estado());
        assertEquals(1, r.encargos());
        assertEquals(2, r.unidadesPorReponer(), "se vendió 1 de bodega y 2 quedaron debiéndose");
        assertEquals(2, r.unidadesBajoCero());
        assertEquals(1, r.totalFilas());
        Fila f = r.filas().get(0);
        assertEquals(v.id(), f.ventaId());
        assertEquals(v.consecutivo(), f.venta());
        assertEquals("Cliente " + e.caja.empresa.marca.toLowerCase(), f.cliente());
        assertEquals("A-" + e.caja.empresa.marca, f.codigo());
        assertEquals("Producto A", f.producto());
        assertEquals(2, f.unidades());
        assertEquals(hoy.plusDays(7), f.entregaEstimada());
        assertEquals(hoy, f.fecha().toLocalDate(), "la fecha de la venta, en hora de Bogotá");
        assertEquals(List.of(), llegaron().filas());
    }

    @Test
    void recepcionLoPasaALlego() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);
        assertEquals(List.of(v.id()), ventasDe(pendientes()));

        recibir(producto, 2);

        InformePendientes pendientes = pendientes();
        assertEquals(List.of(), pendientes.filas(), "con la existencia en cero ya no se debe nada");
        assertEquals(0, pendientes.encargos());
        assertEquals(0, pendientes.unidadesPorReponer());
        assertEquals(0, pendientes.unidadesBajoCero());
        assertEquals(0, pendientes.totalFilas());
        InformePendientes llegaron = llegaron();
        assertEquals("LLEGO", llegaron.estado());
        assertEquals(List.of(v.id()), ventasDe(llegaron));
        assertEquals(1, llegaron.totalFilas(), "el total de filas sigue al filtro");
        assertEquals(0, llegaron.encargos(), "las tarjetas siguen diciendo lo que falta por reponer");
    }

    @Test
    void entregadoNoAparece() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);
        recibir(producto, 2);
        assertEquals(List.of(v.id()), ventasDe(llegaron()));

        encargos.entregar(itemDe(e, v.id(), producto));

        assertEquals(List.of(), llegaron().filas());
        assertEquals(List.of(), pendientes().filas());
    }

    @Test
    void elEntregadoNoCuentaEnLasTarjetasAunqueLaExistenciaSigaEnNegativo() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);

        encargos.entregar(itemDe(e, v.id(), producto));

        InformePendientes r = pendientes();
        assertEquals(List.of(), r.filas());
        assertEquals(0, r.encargos());
        assertEquals(0, r.unidadesPorReponer());
        assertEquals(2, r.unidadesBajoCero(), "la existencia sí sigue en -2: es la cifra del Panel");
    }

    @Test
    void devueltoNoAparece() {
        EscenarioDeVentas e = vacio();
        Integer normal = e.caja.producto("A", 10, "10000");
        Integer faltante = e.caja.producto("B", 0, "10000");
        VentaRegistrada v = e.vender(e.caja.clienteId, List.of(
                        new LineaSolicitada(normal, null, 1, null, null),
                        new LineaSolicitada(faltante, null, 3, null, hoy.plusDays(7))),
                null, pesos(40_000), EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        assertEquals(List.of(v.id()), ventasDe(pendientes()));

        e.devolver(v.id(), List.of(new UnidadDevuelta(faltante, 3)), pesos(30_000));

        assertEquals(List.of(), pendientes().filas(), "la línea se devolvió por completo");
        assertEquals(List.of(), llegaron().filas());
    }

    @Test
    void unaDevolucionParcialDejaElEncargoEnLaLista() {
        EscenarioDeVentas e = vacio();
        Integer faltante = e.caja.producto("B", 0, "10000");
        VentaRegistrada v = encargo(e, faltante, 3, 7);

        e.devolver(v.id(), List.of(new UnidadDevuelta(faltante, 1)), pesos(10_000));

        assertEquals(List.of(v.id()), ventasDe(pendientes()), "devolvió 1 de 3: la línea no se devolvió por completo");
    }

    @Test
    void anuladaNoAparece() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);
        assertEquals(List.of(v.id()), ventasDe(pendientes()));

        e.anular(v.id(), pesos(20_000));

        assertEquals(List.of(), pendientes().filas());
        assertEquals(List.of(), llegaron().filas());
    }

    @Test
    void unaVentaMarcadaAnuladaSinDevolucionTampocoAparece() {
        // La guarda es el estado de la venta y no solo la devolución de sus líneas: aquí no hay devolución.
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);
        jdbc.sql("UPDATE ventas SET estado = 'ANULADA', estado_pago = 'ANULADA' WHERE empresa_id = :e AND venta_id = :v")
                .param("e", e.caja.empresa.empresaId).param("v", v.id()).update();

        assertEquals(List.of(), pendientes().filas());
        assertEquals(0, pendientes().encargos());
    }

    @Test
    void laVentaSinEncargoNoApareceNiLaLineaQueTuvoExistencia() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 5, "10000");
        e.vender(e.caja.clienteId, List.of(new LineaSolicitada(producto, null, 2, null, null)), null, "20000", null);

        assertEquals(List.of(), pendientes().filas());
        assertEquals(List.of(), llegaron().filas());
    }

    // ------------------------------------------------------------------------- quién vendió y autorizó

    @Test
    void autorizoYVendedor() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        // El vendedor vende sin existencia con el PIN del administrador: vendió «Vendedor», autorizó «Prueba».
        e.caja.entrarComoVendedor();
        VentaRegistrada v = ventas.registrar(new SolicitudVenta(UUID.randomUUID(), e.caja.clienteId,
                List.of(new LineaSolicitada(producto, null, 2, null, hoy.plusDays(5))), null,
                List.of(new PagoSolicitado(e.caja.efectivoId, new BigDecimal("20000"), null, null)),
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO,
                new SolicitudAutorizacion(e.caja.administradorId, CajaDePrueba.PIN), null));
        // El administrador vende solo: él es quien vende y quien autoriza.
        e.caja.entrarComoAdministrador();
        Integer otro = e.caja.producto("B", 0, "10000");
        VentaRegistrada propia = encargo(e, otro, 1, 6);

        List<Fila> filas = pendientes().filas();

        assertEquals(2, filas.size());
        Fila delVendedor = filas.stream().filter(f -> f.ventaId().equals(v.id())).findFirst().orElseThrow();
        assertEquals("Vendedor", delVendedor.vendedor(), "ventas.usuario_id");
        assertEquals("Prueba", delVendedor.autorizo(), "ventas.autorizada_por");
        Fila delAdministrador = filas.stream().filter(f -> f.ventaId().equals(propia.id())).findFirst().orElseThrow();
        assertEquals("Prueba", delAdministrador.vendedor());
        assertEquals("Prueba", delAdministrador.autorizo());
    }

    @Test
    void sinAutorizadorLaFilaSaleConElCampoVacio() throws IOException {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 1, 7);
        // La base no deja una venta sin existencia sin quien la autorizó (ck_ventas_sin_existencia): para probar la
        // defensa del LEFT JOIN se le quita también la marca, como una fila de antes de esa regla.
        jdbc.sql("UPDATE ventas SET sin_existencia = 0, autorizada_por = NULL WHERE empresa_id = :e AND venta_id = :v")
                .param("e", e.caja.empresa.empresaId).param("v", v.id()).update();

        List<Fila> filas = pendientes().filas();

        assertEquals(1, filas.size(), "el LEFT JOIN no descarta la línea");
        assertNull(filas.get(0).autorizo());
        assertEquals("Prueba", filas.get(0).vendedor());
        Hoja hoja = leer(excel(EstadoDeReposicion.PENDIENTE));
        assertEquals(1, hoja.filas().size(), "el Excel tampoco descarta la línea");
        Cell autorizo = hoja.filas().get(0).getCell(8);
        assertTrue(autorizo == null || autorizo.getCellType() == CellType.BLANK, "la celda de «Autorizó» queda vacía");
        assertEquals("Prueba", texto(hoja.filas().get(0).getCell(7)));
    }

    // ----------------------------------------------------------------- un producto desactivado

    @Test
    void unEncargoDeUnProductoDesactivadoSigueEnLaLista() throws IOException {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);
        e.caja.desactivarProducto(producto);

        InformePendientes r = pendientes();

        assertEquals(List.of(v.id()), ventasDe(r), "desactivar el producto no borra lo que se le debe al cliente");
        assertEquals(1, r.encargos());
        assertEquals(2, r.unidadesPorReponer());
        assertEquals(0, r.unidadesBajoCero(), "«bajo cero» sigue al Panel: solo cuenta productos activos");
        assertEquals(r.unidadesBajoCero(), panel.cifras(e.caja.empresa.empresaId).unidadesPendientes());
        assertEquals(1, r.totalFilas());
        Hoja hoja = leer(excel(EstadoDeReposicion.PENDIENTE));
        assertEquals(1, hoja.filas().size());
        assertEquals(v.consecutivo(), texto(hoja.filas().get(0).getCell(1)));
        assertEquals(2, hoja.filas().get(0).getCell(5).getNumericCellValue(), 0.001);
        assertEquals(1, numero(hoja.porEtiqueta(), "Encargos pendientes"), 0.001);
        assertEquals(0, numero(hoja.porEtiqueta(), "Unidades bajo cero en bodega"), 0.001);
        assertEquals(List.of(itemDe(e, v.id(), producto)),
                encargos.listar("PENDIENTE").stream().map(EncargoPendiente::itemId).toList(),
                "la lista de la caja lo trae igual");
    }

    @Test
    void unEncargoDeUnProductoDesactivadoQueYaLlegoSigueEnLaLista() {
        EscenarioDeVentas e = vacio();
        Integer producto = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, producto, 2, 7);
        e.caja.desactivarProducto(producto);
        recibir(producto, 2);

        InformePendientes llegaron = llegaron();

        assertEquals(List.of(v.id()), ventasDe(llegaron));
        assertEquals(1, llegaron.totalFilas());
        assertEquals(0, llegaron.encargos());
        assertEquals(List.of(), pendientes().filas());
        assertEquals(List.of(itemDe(e, v.id(), producto)),
                encargos.listar("LLEGO").stream().map(EncargoPendiente::itemId).toList());
    }

    // --------------------------------------------------------------------- la cifra del Panel

    @Test
    void unidadesBajoCeroIgualAlPanel() {
        EscenarioDeVentas e = vacio();
        // Sin existencia: 3 debidas, todas encargo.
        Integer completo = e.caja.producto("A", 0, "10000");
        encargo(e, completo, 3, 7);
        // Recepción parcial: se debían 4, llegó 1 y quedan 3 bajo cero; la línea sigue diciendo 4 por reponer.
        Integer parcial = e.caja.producto("B", 1, "10000");
        encargo(e, parcial, 5, 7);
        recibir(parcial, 1);
        // En negativo sin ningún encargo (un ajuste): cuenta en el Panel y no en la tabla.
        Integer sinEncargo = e.caja.producto("C", 0, "10000");
        jdbc.sql("UPDATE productos SET existencia = -5 WHERE empresa_id = :e AND producto_id = :p")
                .param("e", e.caja.empresa.empresaId).param("p", sinEncargo).update();
        // Inactivo en negativo: el Panel solo cuenta los activos.
        Integer inactivo = e.caja.producto("D", 0, "10000");
        jdbc.sql("UPDATE productos SET existencia = -7 WHERE empresa_id = :e AND producto_id = :p")
                .param("e", e.caja.empresa.empresaId).param("p", inactivo).update();
        e.caja.desactivarProducto(inactivo);

        InformePendientes r = pendientes();

        assertEquals(panel.cifras(e.caja.empresa.empresaId).unidadesPendientes(), r.unidadesBajoCero(),
                "es la cifra del Panel");
        assertEquals(11, r.unidadesBajoCero(), "3 + 3 + 5; el inactivo no cuenta");
        assertEquals(2, r.encargos());
        assertEquals(7, r.unidadesPorReponer(), "3 + 4: las dos cifras difieren con una recepción parcial");
        assertEquals(2, r.totalFilas());
    }

    @Test
    void sinEncargosTodoEsCeroYLaTablaVacia() {
        EscenarioDeVentas e = vacio();
        e.caja.producto("A", 4, "10000");

        InformePendientes r = pendientes();

        assertEquals(new InformePendientes(PENDIENTE, 0, 0, 0, List.of(), 0), r);
    }

    // ------------------------------------------------------------------ lo que listar no debe cambiar

    /**
     * Prueba de caracterización de {@code RepositorioEncargos.listar}: se escribió antes de extraer la condición
     * compartida {@code ENCARGOS_ABIERTOS} y debe dar lo mismo antes y después. Con el escenario fijo, más un
     * encargo entregado, uno devuelto, uno de una venta anulada y uno que ya llegó.
     */
    @Test
    void listarDeEncargosNoCambia() {
        EscenarioDeVentas e = fijo();                       // V4: C x3 con existencia 1, 2 por reponer, entrega +7
        Integer d = e.caja.producto("D", 0, "10000");
        Integer f = e.caja.producto("F", 0, "10000");
        Integer g = e.caja.producto("G", 0, "10000");
        Integer h = e.caja.producto("H", 0, "10000");
        Integer i = e.caja.producto("I", 0, "10000");
        Integer j = e.caja.producto("J", 0, "10000");
        Long itemV4 = itemDe(e, e.v4, e.c);
        // Pendiente que promete antes que V4: va primero.
        VentaRegistrada pendiente = e.vender(e.caja.clienteId,
                List.of(new LineaSolicitada(d, null, 2, null, hoy.plusDays(3))), null, "23800",
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        // Entregado.
        VentaRegistrada entregada = e.vender(e.caja.clienteId,
                List.of(new LineaSolicitada(f, null, 1, null, hoy.plusDays(1))), null, "11900",
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        encargos.entregar(itemDe(e, entregada.id(), f));
        // Devuelto por completo (en una venta con otra línea, para que la venta siga vigente).
        VentaRegistrada devuelta = e.vender(e.caja.clienteId, List.of(
                        new LineaSolicitada(e.a, null, 1, null, null),
                        new LineaSolicitada(g, null, 1, null, hoy.plusDays(1))), null, "23800",
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        e.devolver(devuelta.id(), List.of(new UnidadDevuelta(g, 1)), "11900");
        // Venta anulada.
        VentaRegistrada anulada = e.vender(e.caja.clienteId,
                List.of(new LineaSolicitada(h, null, 1, null, hoy.plusDays(1))), null, "11900",
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        e.anular(anulada.id(), "11900");
        // Ya llegó: se vendió sin existencia y después entró mercancía de sobra.
        VentaRegistrada llego = e.vender(e.caja.clienteId,
                List.of(new LineaSolicitada(i, null, 1, null, hoy.plusDays(2))), null, "11900",
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        recibir(i, 5);
        // Un encargo pendiente más, el que promete más tarde.
        VentaRegistrada tarde = e.vender(e.caja.clienteId,
                List.of(new LineaSolicitada(j, null, 1, null, hoy.plusDays(20))), null, "11900",
                EscenarioDeVentas.MOTIVO_DEL_ENCARGO);

        List<EncargoPendiente> pendientes = encargos.listar("PENDIENTE");
        List<EncargoPendiente> llegaron = encargos.listar("LLEGO");

        assertEquals(List.of(itemDe(e, pendiente.id(), d), itemV4, itemDe(e, tarde.id(), j)),
                pendientes.stream().map(EncargoPendiente::itemId).toList(),
                "del que promete la fecha más cercana al más lejano");
        assertEquals(List.of(itemDe(e, llego.id(), i)), llegaron.stream().map(EncargoPendiente::itemId).toList());
        EncargoPendiente primero = pendientes.get(0);
        assertEquals(pendiente.id(), primero.ventaId());
        assertEquals(pendiente.consecutivo(), primero.consecutivo());
        assertEquals("Cliente " + e.caja.empresa.marca.toLowerCase(), primero.cliente());
        assertEquals("3001112233", primero.telefono());
        assertEquals(2, primero.cantidad());
        assertEquals(2, primero.cantidadEncargo());
        assertEquals(hoy.plusDays(3), primero.entregaEstimada());
        assertEquals(-2, primero.existencia());
        assertEquals(PENDIENTE, primero.estado());
        EncargoPendiente deV4 = pendientes.get(1);
        assertEquals(3, deV4.cantidad());
        assertEquals(2, deV4.cantidadEncargo(), "de las 3 que pidió, 1 había en bodega");
        assertEquals(-2, deV4.existencia());
        assertEquals("LLEGO", llegaron.get(0).estado());
        assertEquals(4, llegaron.get(0).existencia(), "5 que entraron menos la 1 que se debía");
    }

    // ------------------------------------------------------------------------ otra empresa

    @Test
    void otraEmpresaNoCuenta() {
        EscenarioDeVentas ajena = vacio();
        Integer deAjena = ajena.caja.producto("A", 0, "10000");
        encargo(ajena, deAjena, 4, 7);
        encargo(ajena, ajena.caja.producto("B", 0, "10000"), 1, 7);
        EscenarioDeVentas propia = vacio();      // deja a este hilo como el administrador de la propia
        Integer deLaPropia = propia.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(propia, deLaPropia, 2, 7);

        InformePendientes r = pendientes();

        assertEquals(List.of(v.id()), ventasDe(r));
        assertEquals(1, r.encargos());
        assertEquals(2, r.unidadesPorReponer());
        assertEquals(2, r.unidadesBajoCero());
        assertEquals(1, r.totalFilas());
        assertEquals("Cliente " + propia.caja.empresa.marca.toLowerCase(), r.filas().get(0).cliente());

        ajena.caja.entrarComoAdministrador();
        InformePendientes deLaAjena = pendientes();
        assertEquals(2, deLaAjena.encargos());
        assertEquals(5, deLaAjena.unidadesBajoCero());
        assertFalse(ventasDe(deLaAjena).contains(v.id()));
    }

    // ---------------------------------------------------------------------- el orden y la página

    @Test
    void laMasAntiguaPrimeroYElDesempateEsPorLinea() {
        EscenarioDeVentas e = vacio();
        Integer p1 = e.caja.producto("A", 0, "10000");
        Integer p2 = e.caja.producto("B", 0, "10000");
        Integer p3 = e.caja.producto("C", 0, "10000");
        Integer p4 = e.caja.producto("D", 0, "10000");
        // Tres líneas en una sola venta: la misma fecha, así que el orden entre ellas lo da la línea.
        VentaRegistrada triple = e.vender(e.caja.clienteId, List.of(
                        new LineaSolicitada(p3, null, 1, null, hoy.plusDays(1)),
                        new LineaSolicitada(p1, null, 1, null, hoy.plusDays(1)),
                        new LineaSolicitada(p2, null, 1, null, hoy.plusDays(1))),
                null, pesos(30_000), EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
        VentaRegistrada reciente = encargo(e, p4, 1, 9);
        VentaRegistrada antigua = encargo(e, e.caja.producto("E", 0, "10000"), 1, 30);
        LocalDateTime base = hoy.atTime(10, 0);
        mover(e, antigua.id(), base.minusDays(5));
        mover(e, triple.id(), base);
        mover(e, reciente.id(), base.plusHours(3));

        InformePendientes r = pendientes();

        assertEquals(List.of(antigua.id(), triple.id(), triple.id(), triple.id(), reciente.id()), ventasDe(r),
                "por fecha de venta, la más antigua primero, aunque prometa la entrega más lejana");
        List<String> porLinea = jdbc.sql("""
                SELECT p.nombre FROM venta_items i
                  JOIN productos p ON p.empresa_id = i.empresa_id AND p.producto_id = i.producto_id
                 WHERE i.empresa_id = :e AND i.venta_id = :v ORDER BY i.item_id
                """).param("e", e.caja.empresa.empresaId).param("v", triple.id()).query(String.class).list();
        assertEquals(3, porLinea.size());
        assertEquals(porLinea, r.filas().subList(1, 4).stream().map(Fila::producto).toList(),
                "dentro de la misma venta, por orden de línea");
        // Paginado de a 2: las páginas suman la tabla, sin repetir ni saltar.
        List<Fila> unidas = new ArrayList<>();
        for (int pagina = 0; pagina < 3; pagina++) {
            unidas.addAll(informe.pagina(EstadoDeReposicion.PENDIENTE, pagina, 2).filas());
        }
        assertEquals(r.filas(), unidas);
        assertEquals(5, informe.pagina(EstadoDeReposicion.PENDIENTE, 0, 2).totalFilas(), "el total no es el de la página");
    }

    private void mover(EscenarioDeVentas e, Long venta, LocalDateTime fecha) {
        jdbc.sql("UPDATE ventas SET fecha = :f WHERE empresa_id = :e AND venta_id = :v")
                .param("f", fecha).param("e", e.caja.empresa.empresaId).param("v", venta).update();
    }

    // ------------------------------------------------------------------------ consultas

    /** Vende {@code cantidad} productos nuevos, de a una unidad cada uno y sin existencia, en una sola venta. */
    private void encargosEnUnaVenta(EscenarioDeVentas e, String prefijo, int cantidad) {
        List<LineaSolicitada> lineas = new ArrayList<>();
        for (int n = 0; n < cantidad; n++) {
            lineas.add(new LineaSolicitada(e.caja.producto(prefijo + n, 0, "10000"), null, 1, null, hoy.plusDays(7)));
        }
        e.vender(e.caja.clienteId, lineas, null, pesos(10_000L * cantidad), EscenarioDeVentas.MOTIVO_DEL_ENCARGO);
    }

    private long consultas(Runnable lectura) {
        Mockito.clearInvocations(jdbc);
        lectura.run();
        return Mockito.mockingDetails(jdbc).getInvocations().stream()
                .filter(llamada -> llamada.getMethod().getName().equals("sql"))
                .count();
    }

    @Test
    void consultasConstantes() {
        EscenarioDeVentas e = vacio();
        encargo(e, e.caja.producto("A", 0, "10000"), 1, 7);
        long conUno = consultas(() -> assertFalse(
                informe.pagina(EstadoDeReposicion.PENDIENTE, 0, 50).filas().isEmpty()));
        long conUnoQueLlego = consultas(() -> informe.pagina(EstadoDeReposicion.LLEGO, 0, 50));

        encargosEnUnaVenta(e, "N", 60);
        Integer lleno = e.caja.producto("Z", 0, "10000");
        encargo(e, lleno, 1, 7);
        recibir(lleno, 5);
        long conSesenta = consultas(() -> assertEquals(61,
                informe.pagina(EstadoDeReposicion.PENDIENTE, 0, 50).totalFilas()));
        long conSesentaQueLlego = consultas(() -> assertEquals(1,
                informe.pagina(EstadoDeReposicion.LLEGO, 0, 50).totalFilas()));

        assertEquals(conUno, conSesenta, "el número de consultas no puede depender de cuántos encargos haya");
        assertEquals(conUnoQueLlego, conSesentaQueLlego);
        assertTrue(conSesenta <= 2, "totales y página: fueron " + conSesenta);
    }

    // -------------------------------------------------------------------------------- el Excel

    private record Hoja(Map<String, Row> porEtiqueta, List<String> encabezados, List<Row> filas) {
    }

    private static Hoja leer(byte[] contenido) throws IOException {
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(contenido))) {
            Map<String, Row> porEtiqueta = new HashMap<>();
            List<Row> filas = new ArrayList<>();
            List<String> encabezados = new ArrayList<>();
            boolean enTabla = false;
            for (Row fila : libro.getSheetAt(0)) {
                String primera = texto(fila.getCell(0));
                if (enTabla) {
                    filas.add(fila);
                } else if ("Fecha".equals(primera) && "Venta".equals(texto(fila.getCell(1)))) {
                    enTabla = true;
                    fila.forEach(c -> encabezados.add(texto(c)));
                } else if (primera != null) {
                    porEtiqueta.put(primera, fila);
                }
            }
            return new Hoja(porEtiqueta, encabezados, filas);
        }
    }

    private static String texto(Cell celda) {
        return celda != null && celda.getCellType() == CellType.STRING ? celda.getStringCellValue() : null;
    }

    private static double numero(Map<String, Row> filas, String etiqueta) {
        Row fila = filas.get(etiqueta);
        assertTrue(fila != null, "falta la fila «" + etiqueta + "» en el Excel");
        return fila.getCell(1).getNumericCellValue();
    }

    private byte[] excel(EstadoDeReposicion estado) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(estado, salida);
        return salida.toByteArray();
    }

    @Test
    void excel() throws IOException {
        EscenarioDeVentas e = fijo();     // V4 es el único encargo pendiente: C x3, 2 por reponer
        // Un nombre que empieza por = no puede volverse fórmula.
        jdbc.sql("UPDATE clientes SET razon_social = '=SUMA(1+1)' WHERE empresa_id = :e AND cliente_id = :c")
                .param("e", e.caja.empresa.empresaId).param("c", e.caja.clienteId).update();
        InformePendientes pantalla = pendientes();

        Hoja hoja = leer(excel(EstadoDeReposicion.PENDIENTE));

        assertEquals("Pendiente", texto(hoja.porEtiqueta().get("Estado").getCell(1)));
        assertEquals(pantalla.encargos(), numero(hoja.porEtiqueta(), "Encargos pendientes"), 0.001);
        assertEquals(1, numero(hoja.porEtiqueta(), "Encargos pendientes"), 0.001);
        assertEquals(2, numero(hoja.porEtiqueta(), "Unidades por reponer"), 0.001);
        assertEquals(2, numero(hoja.porEtiqueta(), "Unidades bajo cero en bodega"), 0.001);
        assertEquals("#,##0", hoja.porEtiqueta().get("Unidades por reponer").getCell(1).getCellStyle()
                .getDataFormatString(), "las unidades");
        assertEquals(List.of("Fecha", "Venta", "Cliente", "Código", "Producto", "Unidades", "Entrega estimada",
                "Vendedor", "Autorizó"), hoja.encabezados());
        assertEquals(pantalla.totalFilas(), hoja.filas().size(), "la tabla completa, sin paginar");

        Row fila = hoja.filas().get(0);
        Fila esperada = pantalla.filas().get(0);
        assertEquals(CellType.NUMERIC, fila.getCell(0).getCellType(), "la fecha es una fecha, no un texto");
        assertTrue(Math.abs(ChronoUnit.SECONDS.between(esperada.fecha(), fila.getCell(0).getLocalDateTimeCellValue())) <= 1,
                "la fecha y la hora de la venta");
        assertEquals(esperada.venta(), texto(fila.getCell(1)));
        assertEquals("=SUMA(1+1)", texto(fila.getCell(2)));
        assertEquals(CellType.STRING, fila.getCell(2).getCellType());
        assertTrue(fila.getCell(2).getCellStyle().getQuotePrefixed(), "el texto no es fórmula");
        assertEquals(esperada.codigo(), texto(fila.getCell(3)));
        assertEquals("Producto C", texto(fila.getCell(4)));
        assertEquals(2, fila.getCell(5).getNumericCellValue(), 0.001);
        assertEquals("#,##0", fila.getCell(5).getCellStyle().getDataFormatString(), "unidades");
        assertEquals(hoy.plusDays(7), fila.getCell(6).getLocalDateTimeCellValue().toLocalDate(), "entrega estimada");
        assertEquals("Prueba", texto(fila.getCell(7)));
        assertEquals("Prueba", texto(fila.getCell(8)));
    }

    @Test
    void elExcelDeLosQueYaLlegaronDiceElEstadoYTraeSusFilas() throws IOException {
        EscenarioDeVentas e = vacio();
        Integer llegado = e.caja.producto("A", 0, "10000");
        VentaRegistrada v = encargo(e, llegado, 2, 7);
        recibir(llegado, 2);
        encargo(e, e.caja.producto("B", 0, "10000"), 1, 7);

        Hoja hoja = leer(excel(EstadoDeReposicion.LLEGO));

        assertEquals("Ya llegó", texto(hoja.porEtiqueta().get("Estado").getCell(1)));
        assertEquals(1, numero(hoja.porEtiqueta(), "Encargos pendientes"), 0.001, "las tarjetas son las de pendientes");
        assertEquals(1, hoja.filas().size());
        assertEquals(v.consecutivo(), texto(hoja.filas().get(0).getCell(1)));
    }

    /** Con más de 100 filas (la ventana de SXSSF) ninguna se pierde ni se cuela una de otra empresa. */
    @Test
    void elExcelTraeTodasLasFilasPropiasConMasDeCien() throws IOException {
        EscenarioDeVentas ajena = vacio();
        encargo(ajena, ajena.caja.producto("A", 0, "10000"), 1, 7);
        EscenarioDeVentas e = vacio();
        encargosEnUnaVenta(e, "X", 130);
        List<Fila> pantalla = pendientes().filas();

        Hoja hoja = leer(excel(EstadoDeReposicion.PENDIENTE));

        assertEquals(130, hoja.filas().size(), "ni una menos ni una más");
        assertEquals(pantalla.stream().map(Fila::producto).toList(),
                hoja.filas().stream().map(f -> texto(f.getCell(4))).toList(), "las mismas, en el mismo orden");
    }

    @Test
    void elExcelCuestaDosConsultasYUnaSolaTransaccion() throws IOException {
        EscenarioDeVentas e = vacio();
        encargosEnUnaVenta(e, "Y", 30);

        long consultas = consultas(() -> {
            try {
                excel(EstadoDeReposicion.PENDIENTE);
            } catch (IOException ex) {
                throw new IllegalStateException(ex);
            }
        });

        assertTrue(consultas <= 2, "totales y cursor: fueron " + consultas);
    }

    @Test
    void elExcelSeLlamaComoElInformeYHoy() {
        assertEquals("informe-pendientes-reposicion-" + hoy + ".xlsx", informe.nombreDeArchivo());
    }
}

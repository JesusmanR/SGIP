package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.CotizacionEnVenta;
import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
import co.com.bspstore.sgip.api.dto.LineaCotizada;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.SolicitudCotizacion;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.logica.ServicioCotizaciones;
import co.com.bspstore.sgip.logica.ServicioDevoluciones;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import co.com.bspstore.sgip.logica.informes.ServicioInformeVentas;
import co.com.bspstore.sgip.util.Hoy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La conciliación de las ventas netas con el kárdex (§5.3 del diseño): las unidades vendidas del informe son
 * las que el kárdex registró como {@code EGRESO} de las ventas del período, y las devueltas las de los
 * {@code DEVOLUCION} de las devoluciones del período, en el total y por producto.
 *
 * El cruce va por documento ({@code movimientos_inventario.documento} = consecutivo de la venta o de la
 * devolución, de la misma empresa) y no por la fecha del kárdex: esa la pone la base y la de la venta, la
 * aplicación. Por vendedor no se concilia: en el kárdex la devolución lleva a quien la registró y en el
 * informe, al vendedor de la venta.
 *
 * El escenario ({@link EscenarioDeVentas}) trae dos vendedores, una devolución parcial, una venta anulada, un
 * descuento sobre toda la compra, un encargo que deja la existencia en negativo y un contra entrega por
 * cobrar, y se arma también para una segunda empresa con los mismos consecutivos.
 */
@Tag("conBase")
@SpringBootTest
class ConciliacionVentasKardexConBaseTest {

    @Autowired ServicioInformeVentas informe;
    @Autowired ServicioVentas ventas;
    @Autowired ServicioDevoluciones devoluciones;
    @Autowired ServicioCotizaciones cotizaciones;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired Clock reloj;
    @Autowired JdbcClient jdbc;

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

    private EscenarioDeVentas escenario(String nombre) {
        CajaDePrueba caja = CajaDePrueba.crear(nombre, jdbc, plataforma, categorias, proveedores, clientes);
        cajasCreadas.add(caja);
        return new EscenarioDeVentas(caja, ventas, devoluciones, reloj).armar();
    }

    /** Unidades por producto de los movimientos de ese tipo cuyo documento es el de una venta del período. */
    private Map<Integer, Long> delKardexDeLasVentas(Integer empresa, Periodo periodo) {
        return porProducto("""
                SELECT m.producto_id AS producto, SUM(m.cantidad) AS unidades
                  FROM movimientos_inventario m
                  JOIN ventas v ON v.empresa_id = m.empresa_id AND v.consecutivo = m.documento
                 WHERE m.empresa_id = :e AND m.tipo = 'EGRESO'
                   AND v.fecha >= :inicio AND v.fecha < :fin
                 GROUP BY m.producto_id
                """, empresa, periodo);
    }

    /** Unidades por producto de los movimientos DEVOLUCION cuyo documento es el de una devolución del período. */
    private Map<Integer, Long> delKardexDeLasDevoluciones(Integer empresa, Periodo periodo) {
        return porProducto("""
                SELECT m.producto_id AS producto, SUM(m.cantidad) AS unidades
                  FROM movimientos_inventario m
                  JOIN devoluciones d ON d.empresa_id = m.empresa_id AND d.consecutivo = m.documento
                 WHERE m.empresa_id = :e AND m.tipo = 'DEVOLUCION'
                   AND d.creado_en >= :inicio AND d.creado_en < :fin
                 GROUP BY m.producto_id
                """, empresa, periodo);
    }

    private Map<Integer, Long> porProducto(String sql, Integer empresa, Periodo periodo) {
        Map<Integer, Long> unidades = new HashMap<>();
        jdbc.sql(sql).param("e", empresa).param("inicio", periodo.inicio()).param("fin", periodo.fin())
                .query((rs, n) -> {
                    unidades.put(rs.getInt("producto"), rs.getLong("unidades"));
                    return null;
                }).list();
        return unidades;
    }

    private static long suma(Map<Integer, Long> unidades) {
        return unidades.values().stream().mapToLong(Long::longValue).sum();
    }

    @Test
    void totalYPorProducto() {
        escenario("Conciliación ajena");   // otra empresa con los mismos consecutivos
        EscenarioDeVentas e = escenario("Conciliación");
        e.caja.entrarComoAdministrador();
        Periodo periodo = new Periodo(hoy, hoy);

        InformeVentas porProducto = informe.pagina(periodo, Agrupacion.PRODUCTO, 0, 200);
        Map<Integer, Long> egresos = delKardexDeLasVentas(e.caja.empresa.empresaId, periodo);
        Map<Integer, Long> devoluciones = delKardexDeLasDevoluciones(e.caja.empresa.empresaId, periodo);

        // El escenario no es vacuo: el kárdex tiene las 11 unidades vendidas (3 del encargo) y las 3 devueltas.
        assertEquals(11, suma(egresos));
        assertEquals(3, suma(devoluciones));
        assertEquals(java.util.Set.of(e.a, e.b, e.c), egresos.keySet());
        assertEquals(java.util.Set.of(e.a, e.b), devoluciones.keySet());
        assertEquals(suma(egresos), porProducto.totales().vendidas(), "vendidas = Σ EGRESO de las ventas del período");
        assertEquals(suma(devoluciones), porProducto.totales().devueltas(),
                "devueltas = Σ DEVOLUCION de las devoluciones del período");
        for (Fila fila : porProducto.filas()) {
            assertEquals(egresos.getOrDefault(fila.id(), 0L), fila.vendidas(), fila.nombre() + ": vendidas");
            assertEquals(devoluciones.getOrDefault(fila.id(), 0L), fila.devueltas(), fila.nombre() + ": devueltas");
        }
        assertEquals(3, porProducto.filas().size());
        // El vendedor da el mismo total, aunque en el kárdex la devolución lleve a quien la registró.
        InformeVentas porVendedor = informe.pagina(periodo, Agrupacion.VENDEDOR, 0, 200);
        assertEquals(porProducto.totales().vendidas(), porVendedor.totales().vendidas());
        assertEquals(porProducto.totales().devueltas(), porVendedor.totales().devueltas());
    }

    /**
     * La venta que se mueve a otro período sale del informe y también del cruce, porque ambos miran la fecha
     * de la venta; el kárdex, con su propia fecha de hoy, no decide nada. Una conciliación por la fecha del
     * kárdex seguiría contando esas unidades.
     */
    @Test
    void elCruceEsPorDocumentoYNoPorLaFechaDelKardex() {
        EscenarioDeVentas e = escenario("Conciliación por documento");
        Integer empresa = e.caja.empresa.empresaId;
        jdbc.sql("UPDATE ventas SET fecha = :f WHERE empresa_id = :e AND venta_id = :v")
                .param("f", hoy.minusDays(40).atTime(9, 0)).param("e", empresa).param("v", e.v3).update();
        Periodo periodo = new Periodo(hoy, hoy);

        InformeVentas resultado = informe.pagina(periodo, Agrupacion.PRODUCTO, 0, 200);
        Map<Integer, Long> egresos = delKardexDeLasVentas(empresa, periodo);

        assertEquals(9, resultado.totales().vendidas(), "sin las 2 unidades de B de V3");
        assertEquals(resultado.totales().vendidas(), suma(egresos));
        long deHoyEnElKardex = jdbc.sql("""
                        SELECT COALESCE(SUM(cantidad), 0) FROM movimientos_inventario
                         WHERE empresa_id = :e AND tipo = 'EGRESO' AND fecha >= :inicio AND fecha < :fin
                        """).param("e", empresa).param("inicio", periodo.inicio()).param("fin", periodo.fin())
                .query(Long.class).single();
        assertTrue(deHoyEnElKardex > resultado.totales().vendidas(), "por la fecha del kárdex se contaría de más");
    }

    /**
     * Una venta que convierte una cotización (diseño de cotizaciones §5.5) es una venta como cualquier otra para
     * los informes: sus líneas salen en el kárdex como EGRESO de su consecutivo y el informe las cuenta una vez,
     * con su total, sin tratamiento aparte por traer {@code cotizacion_id}.
     */
    @Test
    void unaVentaConvertidaDeUnaCotizacionCuentaComoUnaNormal() {
        EscenarioDeVentas e = escenario("Conciliación con cotización");
        Integer empresa = e.caja.empresa.empresaId;
        jdbc.sql("""
                INSERT INTO empresa_config (empresa_id, cotizacion_vigencia_dias) VALUES (:e, 5)
                ON DUPLICATE KEY UPDATE cotizacion_vigencia_dias = 5
                """).param("e", empresa).update();
        CotizacionDetalle cotizacion = cotizaciones.crear(empresa, e.caja.vendedorId,
                new SolicitudCotizacion(e.caja.clienteId, List.of(new LineaCotizada(e.a, 2)), null));
        e.caja.entrarComoVendedor();
        Long convertida = ventas.registrar(new SolicitudVenta(UUID.randomUUID(), e.caja.clienteId,
                List.of(new LineaSolicitada(e.a, null, 2, null, null)), null,
                List.of(new PagoSolicitado(e.caja.efectivoId, new BigDecimal("23800"), null, null)),
                null, null, null, new CotizacionEnVenta(cotizacion.id(), true))).id();
        assertEquals(cotizacion.id(), jdbc.sql("SELECT cotizacion_id FROM ventas WHERE empresa_id = :e AND venta_id = :v")
                .param("e", empresa).param("v", convertida).query(Long.class).single(),
                "la venta de la prueba sí viene de la cotización");

        e.caja.entrarComoAdministrador();
        Periodo periodo = new Periodo(hoy, hoy);
        InformeVentas porProducto = informe.pagina(periodo, Agrupacion.PRODUCTO, 0, 200);
        Map<Integer, Long> egresos = delKardexDeLasVentas(empresa, periodo);

        // El escenario trae 11 unidades; la cotizada suma 2 de A.
        assertEquals(13, suma(egresos));
        assertEquals(suma(egresos), porProducto.totales().vendidas(), "vendidas = Σ EGRESO, la convertida incluida");
        for (Fila fila : porProducto.filas()) {
            assertEquals(egresos.getOrDefault(fila.id(), 0L), fila.vendidas(), fila.nombre() + ": vendidas");
        }
        BigDecimal totalDeLasVentas = jdbc.sql("""
                        SELECT COALESCE(SUM(total), 0) FROM ventas
                         WHERE empresa_id = :e AND fecha >= :inicio AND fecha < :fin
                        """).param("e", empresa).param("inicio", periodo.inicio()).param("fin", periodo.fin())
                .query(BigDecimal.class).single();
        assertEquals(0, new BigDecimal("113050").compareTo(totalDeLasVentas), "89 250 + 23 800");
        assertEquals(0, totalDeLasVentas.compareTo(porProducto.totales().vendido()),
                "vendido = Σ ventas.total, la convertida incluida");
        InformeVentas porVendedor = informe.pagina(periodo, Agrupacion.VENDEDOR, 0, 200);
        assertEquals(0, totalDeLasVentas.compareTo(porVendedor.totales().vendido()));
    }
}

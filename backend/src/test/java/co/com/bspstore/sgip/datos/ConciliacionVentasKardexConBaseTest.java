package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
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

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
}

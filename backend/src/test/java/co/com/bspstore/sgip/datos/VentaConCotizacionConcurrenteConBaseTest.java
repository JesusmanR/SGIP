package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.CotizacionEnVenta;
import co.com.bspstore.sgip.api.dto.LineaCotizada;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.SolicitudCotizacion;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.logica.CotizacionNoAnulableException;
import co.com.bspstore.sgip.logica.CotizacionNoConvertibleException;
import co.com.bspstore.sgip.logica.ResultadoDeVenta;
import co.com.bspstore.sgip.logica.ServicioCotizaciones;
import co.com.bspstore.sgip.logica.ServicioVentas;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Convertir una cotización contra dos hilos: dos cobros con claves distintas dan una venta y un 409; dos con la
 * misma clave dan 201 y 200 con la misma venta; anular y convertir se excluyen. Cada prueba fuerza el cruce: la
 * prueba sostiene la fila de la cotización con {@code FOR UPDATE}, lanza los dos hilos y comprueba con
 * {@code performance_schema} que de verdad la esperan los dos antes de soltarla. Sin esa espera, el segundo hilo
 * podría salir por la comprobación previa de la clave y nunca recorrer el camino con bloqueo.
 *
 * Esperas con tiempo máximo y hilos que se cierran siempre. Crea su empresa y la borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class VentaConCotizacionConcurrenteConBaseTest {

    private static final long ESPERA_MAXIMA_EN_SEGUNDOS = 30;

    @Autowired ServicioVentas ventas;
    @Autowired ServicioCotizaciones cotizaciones;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired PlatformTransactionManager transacciones;
    @Autowired JdbcClient jdbc;

    private CajaDePrueba caja;
    private ExecutorService hilos;

    @BeforeEach
    void prepararDatosPropios() {
        caja = CajaDePrueba.crear("CotizadaConcurrente", jdbc, plataforma, categorias, proveedores, clientes);
        caja.abrirTurno(caja.administradorId);
        caja.abrirTurno(caja.vendedorId);
        jdbc.sql("""
                INSERT INTO empresa_config (empresa_id, cotizacion_vigencia_dias) VALUES (:e, 5)
                ON DUPLICATE KEY UPDATE cotizacion_vigencia_dias = 5
                """).param("e", caja.empresa.empresaId).update();
        hilos = Executors.newFixedThreadPool(4);
    }

    @AfterEach
    void borrarLoQueCreo() throws InterruptedException {
        if (hilos != null) {
            hilos.shutdownNow();
            assertTrue(hilos.awaitTermination(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS), "un hilo de la prueba no terminó");
        }
        SecurityContextHolder.clearContext();
        if (caja != null) {
            caja.borrar();
        }
    }

    // ------------------------------------------------------- ayudas

    private CotizacionDetalle cotizar(Integer producto, int cantidad) {
        return cotizaciones.crear(caja.empresa.empresaId, caja.vendedorId,
                new SolicitudCotizacion(caja.clienteId, List.of(new LineaCotizada(producto, cantidad)), null));
    }

    private SolicitudVenta venta(UUID clave, CotizacionDetalle c, Integer producto, int cantidad, String pago) {
        return new SolicitudVenta(clave, caja.clienteId,
                List.of(new LineaSolicitada(producto, null, cantidad, null, null)), null,
                List.of(new PagoSolicitado(caja.efectivoId, new BigDecimal(pago), null, null)), null, null, null,
                new CotizacionEnVenta(c.id(), true));
    }

    private <T> Future<T> comoAdministrador(Callable<T> trabajo) {
        return como(caja.contextoDe(caja.administradorId, "ADMINISTRADOR"), trabajo);
    }

    private <T> Future<T> comoVendedor(Callable<T> trabajo) {
        return como(caja.contextoDe(caja.vendedorId, "VENDEDOR"), trabajo);
    }

    private <T> Future<T> como(SecurityContext contexto, Callable<T> trabajo) {
        return hilos.submit(() -> {
            SecurityContextHolder.setContext(contexto);
            try {
                return trabajo.call();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    /** Cuántas peticiones esperan hoy un bloqueo sobre filas de esa tabla. */
    private int esperasEn(String tabla) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM performance_schema.data_lock_waits w
                  JOIN performance_schema.data_locks l ON l.engine_lock_id = w.requesting_engine_lock_id
                 WHERE l.object_schema = DATABASE() AND l.object_name = :tabla
                """).param("tabla", tabla).query(Integer.class).single();
    }

    private void esperarAQueEsperen(String tabla, int cuantas, Future<?>... enMarcha) throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(ESPERA_MAXIMA_EN_SEGUNDOS);
        while (System.nanoTime() < limite) {
            if (esperasEn(tabla) >= cuantas) {
                return;
            }
            for (Future<?> f : enMarcha) {
                if (f.isDone()) {
                    fail("Un hilo terminó sin quedarse esperando en " + tabla + ": " + comoTermino(f));
                }
            }
            Thread.sleep(20);
        }
        fail("Nadie esperaba en " + tabla + ": " + esperasEn(tabla) + " de " + cuantas);
    }

    private static String comoTermino(Future<?> f) {
        try {
            f.get(1, TimeUnit.SECONDS);
            return "sin error";
        } catch (Exception e) {
            return String.valueOf(e);
        }
    }

    /** Una transacción abierta desde la prueba que mantiene la fila de la cotización hasta que se la suelte. */
    private final class BloqueoDeLaCotizacion implements AutoCloseable {
        private final CountDownLatch soltar = new CountDownLatch(1);
        private final CountDownLatch tomado = new CountDownLatch(1);
        private final Future<?> transaccion;

        BloqueoDeLaCotizacion(Long cotizacion) {
            transaccion = hilos.submit(() -> new TransactionTemplate(transacciones).execute(estado -> {
                jdbc.sql("""
                        SELECT estado FROM cotizaciones FORCE INDEX (PRIMARY)
                         WHERE empresa_id = :e AND cotizacion_id = :id FOR UPDATE
                        """).param("e", caja.empresa.empresaId).param("id", cotizacion).query(String.class).single();
                tomado.countDown();
                esperar(soltar);
                return null;
            }));
            try {
                long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(ESPERA_MAXIMA_EN_SEGUNDOS);
                while (!tomado.await(20, TimeUnit.MILLISECONDS)) {
                    if (transaccion.isDone() || System.nanoTime() > limite) {
                        fail("no se tomó el bloqueo: " + comoTermino(transaccion));
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }

        @Override
        public void close() throws Exception {
            soltar.countDown();
            transaccion.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
        }
    }

    private static void esperar(CountDownLatch cerrojo) {
        try {
            if (!cerrojo.await(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("nadie soltó al hilo a tiempo");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static <T> T resultado(Future<T> f) throws Exception {
        return f.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
    }

    private String estadoDe(CotizacionDetalle c) {
        return jdbc.sql("SELECT estado FROM cotizaciones WHERE empresa_id = :e AND cotizacion_id = :id")
                .param("e", caja.empresa.empresaId).param("id", c.id()).query(String.class).single();
    }

    // ------------------------------------------------------- las pruebas

    @Test
    void dosClavesDistintas() throws Exception {
        Integer producto = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(producto, 1);
        Future<ResultadoDeVenta> uno;
        Future<ResultadoDeVenta> otro;
        try (BloqueoDeLaCotizacion bloqueo = new BloqueoDeLaCotizacion(c.id())) {
            uno = comoAdministrador(() -> ventas.procesar(venta(UUID.randomUUID(), c, producto, 1, "10000")));
            otro = comoVendedor(() -> ventas.procesar(venta(UUID.randomUUID(), c, producto, 1, "10000")));
            esperarAQueEsperen("cotizaciones", 2, uno, otro);
        }

        int vendidas = 0;
        int conflictos = 0;
        for (Future<ResultadoDeVenta> f : List.of(uno, otro)) {
            try {
                resultado(f);
                vendidas++;
            } catch (ExecutionException e) {
                assertInstanceOf(CotizacionNoConvertibleException.class, e.getCause(), String.valueOf(e.getCause()));
                conflictos++;
            }
        }
        assertEquals(1, vendidas, "una venta");
        assertEquals(1, conflictos, "y un 409");
        assertEquals(1, caja.cuantas("ventas"));
        assertEquals("CONVERTIDA", estadoDe(c));
        assertEquals(9, caja.existencia(producto), "el descuento se hizo una sola vez");
        assertEquals(1, caja.movimientosDe(producto, "EGRESO"));
        assertEquals(1, jdbc.sql("SELECT COUNT(*) FROM ventas WHERE empresa_id = :e AND cotizacion_id = :c")
                .param("e", caja.empresa.empresaId).param("c", c.id()).query(Integer.class).single());
    }

    @Test
    void mismaClaveDosVeces() throws Exception {
        Integer producto = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(producto, 1);
        SolicitudVenta solicitud = venta(UUID.randomUUID(), c, producto, 1, "10000");
        Future<ResultadoDeVenta> uno;
        Future<ResultadoDeVenta> otro;
        try (BloqueoDeLaCotizacion bloqueo = new BloqueoDeLaCotizacion(c.id())) {
            uno = comoAdministrador(() -> ventas.procesar(solicitud));
            otro = comoAdministrador(() -> ventas.procesar(solicitud));
            esperarAQueEsperen("cotizaciones", 2, uno, otro);
        }

        ResultadoDeVenta a = resultado(uno);
        ResultadoDeVenta b = resultado(otro);

        assertNotEquals(a.yaExistia(), b.yaExistia(), "uno recibe el 201 y el otro el 200");
        assertEquals(a.venta().id(), b.venta().id(), "los dos reciben la misma venta");
        assertEquals(1, caja.cuantas("ventas"));
        assertEquals("CONVERTIDA", estadoDe(c));
        assertEquals(9, caja.existencia(producto), "el descuento se hizo una sola vez");
    }

    @Test
    void anularYConvertirSeExcluyenSinInterbloqueo() throws Exception {
        Integer producto = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(producto, 1);
        Future<ResultadoDeVenta> cobro;
        Future<?> anulacion;
        try (BloqueoDeLaCotizacion bloqueo = new BloqueoDeLaCotizacion(c.id())) {
            cobro = comoAdministrador(() -> ventas.procesar(venta(UUID.randomUUID(), c, producto, 1, "10000")));
            anulacion = comoAdministrador(() -> cotizaciones.anular(caja.empresa.empresaId, caja.administradorId, true,
                    c.id(), "Ya no aplica"));
            esperarAQueEsperen("cotizaciones", 2, cobro, anulacion);
        }

        boolean cobrada = true;
        try {
            resultado(cobro);
        } catch (ExecutionException e) {
            cobrada = false;
            assertInstanceOf(CotizacionNoConvertibleException.class, e.getCause(), String.valueOf(e.getCause()));
        }
        boolean anulada = true;
        try {
            resultado(anulacion);
        } catch (ExecutionException e) {
            anulada = false;
            assertInstanceOf(CotizacionNoAnulableException.class, e.getCause(), String.valueOf(e.getCause()));
        }

        assertTrue(cobrada ^ anulada, "gana exactamente una de las dos: cobrada=" + cobrada + ", anulada=" + anulada);
        assertEquals(cobrada ? "CONVERTIDA" : "ANULADA", estadoDe(c));
        assertEquals(cobrada ? 1 : 0, caja.cuantas("ventas"));
        assertEquals(cobrada ? 9 : 10, caja.existencia(producto));
    }
}

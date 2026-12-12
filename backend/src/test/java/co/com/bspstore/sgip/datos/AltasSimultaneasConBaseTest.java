package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.SolicitudPrecio;
import co.com.bspstore.sgip.api.dto.SolicitudProducto;
import co.com.bspstore.sgip.logica.ServicioProducto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Dos o más personas del mismo comercio dan de alta, a la vez, productos DISTINTOS (H-4 del
 * recorrido e2e). Nada de lo que escribe un alta lo lee ni lo escribe la otra, así que todas
 * deben guardarse, cada una con su existencia, su saldo inicial en el kárdex y sus dos
 * reglas de precio (contado y crédito).
 *
 * Antes del arreglo, cada alta buscaba con bloqueo ({@code FOR UPDATE}) las reglas de precio
 * de un producto que acababa de nacer. No hay ninguna, y en REPEATABLE READ esa búsqueda vacía
 * bloquea el hueco del índice {@code uq_reglas_margen_producto} que sigue al último producto
 * de la empresa: el mismo hueco para todas las altas. Después cada una insertaba su regla en
 * ese hueco y esperaba al bloqueo de la otra, y la otra al suyo: interbloqueo, y el motor
 * deshacía todas menos una (409 «Otra persona estaba guardando…»).
 *
 * Crea su empresa y la borra al terminar. Las esperas tienen tiempo máximo y los hilos se
 * cierran siempre.
 */
@Tag("conBase")
@SpringBootTest
class AltasSimultaneasConBaseTest {

    private static final long ESPERA_MAXIMA_EN_SEGUNDOS = 30;
    private static final int ALTAS_A_LA_VEZ = 4;
    private static final int RONDAS = 5;
    private static final int EXISTENCIA_INICIAL = 7;

    @Autowired ServicioProducto servicio;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired PlatformTransactionManager transacciones;
    @Autowired JdbcClient jdbc;

    private EmpresaDePrueba empresa;

    @BeforeEach
    void prepararDatosPropios() {
        empresa = EmpresaDePrueba.crear("Altas", plataforma, jdbc, categorias, proveedores);
        empresa.entrar();
        // Un producto que ya existe con sus reglas: las altas nuevas caen todas detrás de él
        // en el índice de reglas, que es donde se cruzaban.
        servicio.crear(alta("BASE-" + empresa.marca));
    }

    @AfterEach
    void borrarLoQueCreo() {
        empresa.borrar(jdbc);
    }

    /**
     * Cuatro altas que arrancan juntas, cinco rondas: todas se guardan. Antes del arreglo se
     * guardaba una por ronda.
     */
    @Test
    void variasAltasDistintasALaVezSeGuardanTodas() throws Exception {
        List<String> codigos = new ArrayList<>();
        List<String> fallos = new ArrayList<>();
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            List<String> deLaRonda = new ArrayList<>();
            for (int i = 0; i < ALTAS_A_LA_VEZ; i++) {
                deLaRonda.add("R" + ronda + "-" + i + "-" + empresa.marca);
            }
            fallos.addAll(altasALaVez(deLaRonda));
            codigos.addAll(deLaRonda);
        }

        assertEquals(List.of(), fallos, "ninguna alta de productos distintos debe chocar con otra");
        for (String codigo : codigos) {
            comprobarAltaCompleta(codigo);
        }
    }

    /**
     * El cruce sin dejarlo al azar: el primer alta se queda con su transacción abierta y la
     * segunda se hace entera mientras tanto. Si la segunda tiene que esperar a la primera, hay
     * algo que las dos reclaman; dos altas que reclaman lo mismo en distinto orden se
     * interbloquean.
     */
    @Test
    void unAltaNoEsperaAOtraQueSigueAbierta() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch primeroGuardo = new CountDownLatch(1);
        CountDownLatch soltarAlPrimero = new CountDownLatch(1);
        String delPrimero = "ABIERTA-" + empresa.marca;
        String delSegundo = "SEGUNDA-" + empresa.marca;
        try {
            Future<Integer> primero = hilos.submit(() -> {
                empresa.entrar();
                try {
                    return new TransactionTemplate(transacciones).execute(estado -> {
                        Integer id = servicio.crear(alta(delPrimero)).getId();
                        primeroGuardo.countDown();
                        esperar(soltarAlPrimero);
                        return id;
                    });
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            assertTrue(primeroGuardo.await(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS),
                    "el primer alta no llegó a guardarse");

            Future<Integer> segundo = hilos.submit(() -> {
                empresa.entrar();
                try {
                    return servicio.crear(alta(delSegundo)).getId();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            esperarQueTermineSinEsperarAlPrimero(segundo);

            soltarAlPrimero.countDown();
            assertNotNull(primero.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS));
            assertNotNull(segundo.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS));
        } finally {
            soltarAlPrimero.countDown();
            cerrar(hilos);
        }
        comprobarAltaCompleta(delPrimero);
        comprobarAltaCompleta(delSegundo);
    }

    // ------------------------------------------------------- ayudas

    private SolicitudProducto alta(String codigo) {
        return new SolicitudProducto(empresa.categoriaId, empresa.proveedorId, codigo, null, null,
                "Producto " + codigo, null, null, new BigDecimal("1000.00"), EXISTENCIA_INICIAL, null,
                new SolicitudPrecio(new BigDecimal("20"), null), null);
    }

    /** Lanza las altas a la vez y devuelve, en texto, las que fallaron. */
    private List<String> altasALaVez(List<String> codigos) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(codigos.size());
        CyclicBarrier salida = new CyclicBarrier(codigos.size());
        try {
            List<Future<Integer>> altas = new ArrayList<>();
            for (String codigo : codigos) {
                altas.add(hilos.submit(() -> {
                    empresa.entrar();
                    try {
                        salida.await(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
                        return servicio.crear(alta(codigo)).getId();
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            List<String> fallos = new ArrayList<>();
            for (int i = 0; i < altas.size(); i++) {
                try {
                    altas.get(i).get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    fallos.add(codigos.get(i) + ": " + e.getCause());
                }
            }
            return fallos;
        } finally {
            cerrar(hilos);
        }
    }

    /** Existencia, saldo inicial en el kárdex y las dos reglas propias de precio. */
    private void comprobarAltaCompleta(String codigo) {
        Integer productoId = jdbc.sql("""
                        SELECT producto_id FROM productos
                         WHERE empresa_id = :e AND codigo = :c AND existencia = :x
                        """)
                .param("e", empresa.empresaId).param("c", codigo).param("x", EXISTENCIA_INICIAL)
                .query(Integer.class).optional()
                .orElseThrow(() -> new AssertionError("el producto " + codigo
                        + " no quedó guardado con su existencia inicial"));
        Integer movimientos = jdbc.sql("""
                        SELECT COUNT(*) FROM movimientos_inventario
                         WHERE empresa_id = :e AND producto_id = :p AND tipo = 'INGRESO'
                           AND cantidad = :x AND existencia_anterior = 0 AND existencia_posterior = :x
                        """)
                .param("e", empresa.empresaId).param("p", productoId).param("x", EXISTENCIA_INICIAL)
                .query(Integer.class).single();
        assertEquals(1, movimientos, "el kárdex de " + codigo + " debe tener su saldo inicial");
        List<String> formas = jdbc.sql("""
                        SELECT forma_pago FROM reglas_margen
                         WHERE empresa_id = :e AND producto_id = :p AND vigente_hasta IS NULL
                         ORDER BY forma_pago
                        """)
                .param("e", empresa.empresaId).param("p", productoId)
                .query(String.class).list();
        assertEquals(List.of("CONTADO", "CREDITO"), formas,
                "el producto " + codigo + " debe nacer con su precio de contado y de crédito");
    }

    /**
     * El segundo alta debe terminar sola. Si en algún momento queda esperando un bloqueo, la
     * prueba falla en el acto en lugar de esperar al tiempo máximo del motor.
     */
    private void esperarQueTermineSinEsperarAlPrimero(Future<?> segundo) throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(ESPERA_MAXIMA_EN_SEGUNDOS);
        while (System.nanoTime() < limite) {
            if (segundo.isDone()) {
                return;
            }
            String esperado = jdbc.sql("""
                            SELECT CONCAT(object_name, '.', COALESCE(index_name, '-'), ' ',
                                          lock_mode, ' ', COALESCE(lock_data, ''))
                              FROM performance_schema.data_lock_waits w
                              JOIN performance_schema.data_locks l
                                ON l.engine_lock_id = w.blocking_engine_lock_id
                             LIMIT 1
                            """)
                    .query(String.class).optional().orElse(null);
            if (esperado != null) {
                fail("el segundo alta quedó esperando al primero en " + esperado);
            }
            Thread.sleep(20);
        }
        fail("el segundo alta no terminó a tiempo");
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

    /** Cierra los hilos y espera, con tiempo máximo, a que terminen: ninguno queda vivo tras la prueba. */
    private static void cerrar(ExecutorService hilos) throws InterruptedException {
        hilos.shutdownNow();
        assertTrue(hilos.awaitTermination(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS),
                "un hilo de la prueba no terminó");
    }
}

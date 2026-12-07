package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.SolicitudEdicionProducto;
import co.com.bspstore.sgip.api.dto.SolicitudPrecio;
import co.com.bspstore.sgip.logica.ServicioProducto;
import co.com.bspstore.sgip.modelo.Producto;
import co.com.bspstore.sgip.util.Hoy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Dos personas del mismo comercio editan a la vez el precio de productos DISTINTOS. Nada de
 * lo que escribe una edición lo lee ni lo escribe la otra: ninguna debe esperar a la otra ni
 * acabar en 409. Dos ediciones del MISMO producto, en cambio, sí deben hacerse en fila.
 *
 * Antes del arreglo la edición buscaba con bloqueo ({@code FOR UPDATE}) la regla propia
 * vigente del producto. En REPEATABLE READ esa búsqueda bloquea, además de lo que encuentra,
 * el hueco del índice {@code uq_reglas_margen_producto} que la sigue: para un producto sin
 * reglas propias (los de demostración, o los anteriores a las reglas propias) la búsqueda
 * sale vacía y se queda con el hueco donde también cae el producto vecino. Las dos ediciones
 * se quedaban con el mismo hueco, cada una esperaba a la otra para insertar su regla y el
 * motor deshacía una (409 «Otra persona estaba guardando…»).
 *
 * Como en {@code AltasSimultaneasConBaseTest}, el cruce no se deja al azar: la primera
 * edición se hace entera y se queda con su transacción abierta, y la segunda se hace
 * mientras tanto. La transacción que la mantiene abierta se abre con los mismos atributos que
 * declara {@code ServicioProducto.actualizar} (aislamiento incluido): así se prueba lo que
 * hace la aplicación y no lo que decida la prueba.
 *
 * Crea su empresa y la borra al terminar. Las esperas tienen tiempo máximo y los hilos se
 * cierran siempre.
 */
@Tag("conBase")
@SpringBootTest
class EdicionesSimultaneasConBaseTest {

    private static final long ESPERA_MAXIMA_EN_SEGUNDOS = 30;
    private static final BigDecimal COSTO = new BigDecimal("1000.00");
    private static final BigDecimal COSTO_NUEVO = new BigDecimal("1100.00");
    private static final BigDecimal COSTO_OTRO = new BigDecimal("1200.00");

    @Autowired ServicioProducto servicio;
    @Autowired ProductoRepositorio productos;
    @Autowired Clock reloj;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired PlatformTransactionManager transacciones;
    @Autowired JdbcClient jdbc;

    private EmpresaDePrueba empresa;

    @BeforeEach
    void prepararDatosPropios() {
        empresa = EmpresaDePrueba.crear("Ediciones", plataforma, jdbc, categorias, proveedores);
        empresa.entrar();
    }

    @AfterEach
    void borrarLoQueCreo() {
        empresa.borrar(jdbc);
    }

    // ------------------------------------------------ productos distintos

    @Test
    void sinReglasPropiasLaEdicionDelVecinoDeAtrasNoEsperaALaDeAdelante() throws Exception {
        Integer adelante = productoSinReglasPropias("A");
        Integer atras = productoSinReglasPropias("B");

        editarMientrasLaOtraSigueAbierta(adelante, atras, COSTO);

        comprobarPrecioVigente(adelante, "1.3500");
        comprobarPrecioVigente(atras, "1.4500");
    }

    @Test
    void sinReglasPropiasLaEdicionDelVecinoDeAdelanteNoEsperaALaDeAtras() throws Exception {
        Integer adelante = productoSinReglasPropias("A");
        Integer atras = productoSinReglasPropias("B");

        editarMientrasLaOtraSigueAbierta(atras, adelante, COSTO);

        comprobarPrecioVigente(atras, "1.3500");
        comprobarPrecioVigente(adelante, "1.4500");
    }

    @Test
    void conReglasPropiasLaEdicionDelVecinoDeAtrasNoEsperaALaDeAdelante() throws Exception {
        Integer adelante = productoConReglasDeHaceDias("A");
        Integer atras = productoConReglasDeHaceDias("B");

        editarMientrasLaOtraSigueAbierta(adelante, atras, COSTO);

        comprobarPrecioVigenteConHistoria(adelante, "1.3500");
        comprobarPrecioVigenteConHistoria(atras, "1.4500");
    }

    @Test
    void conReglasPropiasLaEdicionDelVecinoDeAdelanteNoEsperaALaDeAtras() throws Exception {
        Integer adelante = productoConReglasDeHaceDias("A");
        Integer atras = productoConReglasDeHaceDias("B");

        editarMientrasLaOtraSigueAbierta(atras, adelante, COSTO);

        comprobarPrecioVigenteConHistoria(atras, "1.3500");
        comprobarPrecioVigenteConHistoria(adelante, "1.4500");
    }

    /**
     * Cambiar el costo escribe además el histórico de costos del producto, con el mismo
     * patrón de cerrar el periodo abierto y abrir el de hoy.
     */
    @Test
    void cambiandoElCostoLaEdicionDelVecinoDeAtrasNoEsperaALaDeAdelante() throws Exception {
        Integer adelante = productoConHistoriaDeHaceDias("A");
        Integer atras = productoConHistoriaDeHaceDias("B");

        editarMientrasLaOtraSigueAbierta(adelante, atras, COSTO_NUEVO);

        comprobarPrecioVigenteConHistoria(adelante, "1.3500");
        comprobarPrecioVigenteConHistoria(atras, "1.4500");
        comprobarCostoConHistoria(adelante);
        comprobarCostoConHistoria(atras);
    }

    @Test
    void cambiandoElCostoLaEdicionDelVecinoDeAdelanteNoEsperaALaDeAtras() throws Exception {
        Integer adelante = productoConHistoriaDeHaceDias("A");
        Integer atras = productoConHistoriaDeHaceDias("B");

        editarMientrasLaOtraSigueAbierta(atras, adelante, COSTO_NUEVO);

        comprobarPrecioVigenteConHistoria(atras, "1.3500");
        comprobarPrecioVigenteConHistoria(adelante, "1.4500");
        comprobarCostoConHistoria(atras);
        comprobarCostoConHistoria(adelante);
    }

    /**
     * El segundo cambio de costo del día de un producto retira el periodo que abrió hoy y vuelve
     * a escribir la misma clave de {@code uq_historico_vigencia}. Mientras tanto el vecino edita
     * su costo y sigue abierto: ninguna de las dos debe esperar a la otra.
     */
    @Test
    void elSegundoCambioDeCostoDelDiaNoEsperaAlVecinoDeAtrasQueSigueAbierto() throws Exception {
        Integer adelante = productoQueYaCambioDeCostoHoy("A");
        Integer atras = productoConHistoriaDeHaceDias("B");

        editarMientrasLaOtraSigueAbierta(atras, COSTO_NUEVO, adelante, COSTO_OTRO);

        comprobarPrecioVigenteConHistoria(atras, "1.3500");
        comprobarPrecioVigenteConHistoria(adelante, "1.4500");
        comprobarCostoConHistoria(atras, COSTO_NUEVO);
        comprobarCostoConHistoria(adelante, COSTO_OTRO);
    }

    @Test
    void elSegundoCambioDeCostoDelDiaNoEsperaAlVecinoDeAdelanteQueSigueAbierto() throws Exception {
        Integer adelante = productoConHistoriaDeHaceDias("A");
        Integer atras = productoQueYaCambioDeCostoHoy("B");

        editarMientrasLaOtraSigueAbierta(adelante, COSTO_NUEVO, atras, COSTO_OTRO);

        comprobarPrecioVigenteConHistoria(adelante, "1.3500");
        comprobarPrecioVigenteConHistoria(atras, "1.4500");
        comprobarCostoConHistoria(adelante, COSTO_NUEVO);
        comprobarCostoConHistoria(atras, COSTO_OTRO);
    }

    /**
     * Y quien cambia el costo por segunda vez en el día con el vecino abierto que también lo
     * cambia por segunda vez.
     */
    @Test
    void dosSegundosCambiosDeCostoDelDiaDeVecinosNoSeEsperan() throws Exception {
        Integer adelante = productoQueYaCambioDeCostoHoy("A");
        Integer atras = productoQueYaCambioDeCostoHoy("B");

        editarMientrasLaOtraSigueAbierta(atras, COSTO_OTRO, adelante, COSTO_OTRO);

        comprobarCostoConHistoria(atras, COSTO_OTRO);
        comprobarCostoConHistoria(adelante, COSTO_OTRO);
    }

    // ------------------------------------------------ el mismo producto

    /**
     * La segunda edición del mismo producto espera a la primera ({@code bloquearProducto}) y,
     * al seguir, lee lo que la primera dejó: «crédito igual al contado» sin escribir contado
     * copia el contado que la primera acaba de guardar, no el de antes.
     */
    @Test
    void dosEdicionesDelMismoProductoSeHacenEnFilaYLaSegundaVeLoDeLaPrimera() throws Exception {
        Integer producto = productoConReglasDeHaceDias("M");
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch primeraGuardo = new CountDownLatch(1);
        CountDownLatch soltarALaPrimera = new CountDownLatch(1);
        try {
            SolicitudEdicionProducto primeraEdicion = edicion("M", version(producto),
                    COSTO, porcentaje("30"), porcentaje("60"), null);
            Future<?> primera = hilos.submit(() -> editarYQuedarseAbierta(
                    producto, primeraEdicion, primeraGuardo, soltarALaPrimera));
            assertTrue(primeraGuardo.await(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS),
                    "la primera edición no llegó a guardarse");

            SolicitudEdicionProducto segundaEdicion = edicion("M", version(producto), COSTO, null, null, true);
            Future<?> segunda = hilos.submit(() -> editar(producto, segundaEdicion));
            String esperando = esperarAQueQuedeEsperando(segunda);
            assertTrue(esperando.startsWith("productos.PRIMARY"),
                    "la segunda edición debe esperar en la fila del producto, y esperó en " + esperando);
            assertFalse(segunda.isDone(), "la segunda edición no debe terminar antes que la primera");

            soltarALaPrimera.countDown();
            primera.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
            segunda.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
        } finally {
            soltarALaPrimera.countDown();
            cerrar(hilos);
        }

        assertEquals(List.of("CONTADO 1.3000", "CREDITO 1.3000"), reglasAbiertas(producto),
                "el crédito debe copiar el contado que guardó la primera edición");
        comprobarHistoria(producto);
    }

    // ------------------------------------------------------- ayudas

    /**
     * La primera edición se hace entera y queda abierta; la segunda, de otro producto, se
     * hace mientras tanto y no debe esperar ningún bloqueo. Después se suelta la primera y
     * las dos deben haber terminado bien.
     */
    private void editarMientrasLaOtraSigueAbierta(Integer abierta, Integer segunda, BigDecimal costo)
            throws Exception {
        editarMientrasLaOtraSigueAbierta(abierta, costo, segunda, costo);
    }

    private void editarMientrasLaOtraSigueAbierta(Integer abierta, BigDecimal costoDeLaAbierta,
                                                  Integer segunda, BigDecimal costoDeLaSegunda)
            throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch primeraGuardo = new CountDownLatch(1);
        CountDownLatch soltarALaPrimera = new CountDownLatch(1);
        try {
            SolicitudEdicionProducto primeraEdicion = edicion(codigoDe(abierta), version(abierta),
                    costoDeLaAbierta, porcentaje("35"), null, null);
            Future<?> primera = hilos.submit(() -> editarYQuedarseAbierta(
                    abierta, primeraEdicion, primeraGuardo, soltarALaPrimera));
            assertTrue(primeraGuardo.await(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS),
                    "la primera edición no llegó a guardarse");

            SolicitudEdicionProducto segundaEdicion = edicion(codigoDe(segunda), version(segunda),
                    costoDeLaSegunda, porcentaje("45"), null, null);
            Future<?> otra = hilos.submit(() -> editar(segunda, segundaEdicion));
            esperarQueTermineSinEsperarALaPrimera(otra);

            soltarALaPrimera.countDown();
            primera.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
            otra.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
        } finally {
            soltarALaPrimera.countDown();
            cerrar(hilos);
        }
    }

    /**
     * Abre la transacción con los atributos de {@code ServicioProducto.actualizar} y la deja
     * abierta, con todo lo de la edición ya escrito, hasta que la prueba la suelte.
     */
    private Object editarYQuedarseAbierta(Integer productoId, SolicitudEdicionProducto s,
                                          CountDownLatch guardo, CountDownLatch soltar) {
        empresa.entrar();
        try {
            return new TransactionTemplate(transacciones, atributosDeLaEdicion()).execute(estado -> {
                assertTrue(servicio.actualizar(productoId, s).isPresent());
                guardo.countDown();
                esperar(soltar);
                return null;
            });
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Object editar(Integer productoId, SolicitudEdicionProducto s) {
        empresa.entrar();
        try {
            assertTrue(servicio.actualizar(productoId, s).isPresent());
            return null;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static TransactionDefinition atributosDeLaEdicion() {
        try {
            TransactionDefinition atributos = new AnnotationTransactionAttributeSource()
                    .getTransactionAttribute(ServicioProducto.class.getMethod("actualizar",
                            Integer.class, SolicitudEdicionProducto.class), ServicioProducto.class);
            assertNotNull(atributos, "ServicioProducto.actualizar debe declarar su transacción");
            return atributos;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Un producto como los de demostración (V8) o los anteriores a las reglas propias: sin
     * reglas propias, rige la general.
     *
     * Se guarda la fila del producto sin pasar por el alta, que ya le escribiría reglas. Darlo
     * de alta y borrarle después las reglas no vale: las entradas borradas quedan marcadas en
     * el índice hasta que el motor las purga, justo en las claves de hoy que la edición va a
     * insertar, y la comprobación de clave repetida bloquearía por ellas.
     */
    private Integer productoSinReglasPropias(String letra) {
        String codigo = codigo(letra);
        return productos.save(new Producto(empresa.empresaId, empresa.categoriaId, empresa.proveedorId,
                codigo, codigo, "Producto " + codigo, COSTO)).getId();
    }

    /**
     * Un producto con sus reglas propias de hace días: la edición cierra ayer la vigente y
     * abre otra desde hoy, en vez de corregir la de hoy. Las reglas se escriben ya con su
     * fecha, por lo mismo que arriba: nada borrado ni movido en las claves de hoy.
     */
    private Integer productoConReglasDeHaceDias(String letra) {
        Integer id = productoSinReglasPropias(letra);
        for (String forma : List.of("CONTADO", "CREDITO")) {
            jdbc.sql("""
                            INSERT INTO reglas_margen
                                   (empresa_id, producto_id, forma_pago, forma_calculo,
                                    factor, precio_fijo, vigente_desde)
                            VALUES (:e, :p, :f, 'SOBRE_COSTO', 1.2000, NULL, :desde)
                            """)
                    .param("e", empresa.empresaId).param("p", id).param("f", forma)
                    .param("desde", Hoy.de(reloj).minusDays(10))
                    .update();
        }
        return id;
    }

    /** Los mismos datos con que se guardó: solo cambian el precio y, si se pide, el costo. */
    private SolicitudEdicionProducto edicion(String letraOCodigo, int version, BigDecimal costo,
                                             SolicitudPrecio contado, SolicitudPrecio credito,
                                             Boolean creditoIgualAlContado) {
        String codigo = letraOCodigo.length() == 1 ? codigo(letraOCodigo) : letraOCodigo;
        return new SolicitudEdicionProducto(empresa.categoriaId, empresa.proveedorId, codigo, null, null,
                "Producto " + codigo, null, null, costo, null, contado, credito,
                creditoIgualAlContado, version);
    }

    /** Con reglas propias y con su periodo de costo abiertos desde hace días. */
    private Integer productoConHistoriaDeHaceDias(String letra) {
        Integer id = productoConReglasDeHaceDias(letra);
        jdbc.sql("""
                        INSERT INTO historico_costos (empresa_id, producto_id, costo, vigente_desde, carga_id)
                        VALUES (:e, :p, :costo, :desde, NULL)
                        """)
                .param("e", empresa.empresaId).param("p", id).param("costo", COSTO)
                .param("desde", Hoy.de(reloj).minusDays(10))
                .update();
        return id;
    }

    /**
     * Como {@link #productoConHistoriaDeHaceDias}, y además ya cambió hoy de costo (y de
     * precio) en una edición confirmada: tiene abierto el periodo de costo de hoy.
     */
    private Integer productoQueYaCambioDeCostoHoy(String letra) {
        Integer id = productoConHistoriaDeHaceDias(letra);
        assertTrue(servicio.actualizar(id, edicion(letra, version(id), COSTO_NUEVO,
                porcentaje("25"), null, null)).isPresent());
        comprobarCostoConHistoria(id, COSTO_NUEVO);
        return id;
    }

    private void comprobarCostoConHistoria(Integer productoId) {
        comprobarCostoConHistoria(productoId, COSTO_NUEVO);
    }

    /** El periodo de costo de hace días cerrado ayer y uno solo abierto desde hoy, con este costo. */
    private void comprobarCostoConHistoria(Integer productoId, BigDecimal costoDeHoy) {
        LocalDate hoy = Hoy.de(reloj);
        List<String> periodos = jdbc.sql("""
                        SELECT CONCAT(costo, ' ', vigente_desde, '..', COALESCE(vigente_hasta, ''))
                          FROM historico_costos
                         WHERE empresa_id = :e AND producto_id = :p
                         ORDER BY vigente_desde
                        """)
                .param("e", empresa.empresaId).param("p", productoId)
                .query(String.class).list();
        assertEquals(List.of(COSTO + " " + hoy.minusDays(10) + ".." + hoy.minusDays(1),
                        costoDeHoy + " " + hoy + ".."), periodos,
                "el histórico de costos de " + productoId);
    }

    private String codigo(String letra) {
        return letra + "-" + empresa.marca;
    }

    private String codigoDe(Integer productoId) {
        return jdbc.sql("SELECT codigo FROM productos WHERE empresa_id = :e AND producto_id = :p")
                .param("e", empresa.empresaId).param("p", productoId)
                .query(String.class).single();
    }

    private int version(Integer productoId) {
        return jdbc.sql("SELECT version FROM productos WHERE empresa_id = :e AND producto_id = :p")
                .param("e", empresa.empresaId).param("p", productoId)
                .query(Integer.class).single();
    }

    private static SolicitudPrecio porcentaje(String valor) {
        return new SolicitudPrecio(new BigDecimal(valor), null);
    }

    /** Forma de pago y factor de las reglas propias abiertas, en orden. */
    private List<String> reglasAbiertas(Integer productoId) {
        return jdbc.sql("""
                        SELECT CONCAT(forma_pago, ' ', factor) FROM reglas_margen
                         WHERE empresa_id = :e AND producto_id = :p AND vigente_hasta IS NULL
                         ORDER BY forma_pago, vigente_desde
                        """)
                .param("e", empresa.empresaId).param("p", productoId)
                .query(String.class).list();
    }

    /** La edición dejó contado y crédito con el porcentaje escrito, una regla abierta por forma. */
    private void comprobarPrecioVigente(Integer productoId, String factor) {
        assertEquals(List.of("CONTADO " + factor, "CREDITO " + factor), reglasAbiertas(productoId),
                "el producto " + productoId + " debe quedar con el precio que se escribió");
    }

    private void comprobarPrecioVigenteConHistoria(Integer productoId, String factor) {
        comprobarPrecioVigente(productoId, factor);
        comprobarHistoria(productoId);
    }

    /**
     * Por forma de pago: la regla de hace días cerrada ayer y una sola abierta desde hoy. Nada
     * duplicado ni pisado.
     */
    private void comprobarHistoria(Integer productoId) {
        for (String forma : List.of("CONTADO", "CREDITO")) {
            List<String> filas = jdbc.sql("""
                            SELECT CONCAT(vigente_desde, '..', COALESCE(vigente_hasta, '')) FROM reglas_margen
                             WHERE empresa_id = :e AND producto_id = :p AND forma_pago = :f
                             ORDER BY vigente_desde
                            """)
                    .param("e", empresa.empresaId).param("p", productoId).param("f", forma)
                    .query(String.class).list();
            assertEquals(2, filas.size(), forma + " de " + productoId + ": " + filas);
            LocalDate hoy = LocalDate.parse(filas.get(1).substring(0, 10));
            assertEquals(hoy.minusDays(10) + ".." + hoy.minusDays(1), filas.get(0),
                    forma + " de " + productoId + ": la de antes debe cerrarse ayer");
            assertEquals(hoy + "..", filas.get(1),
                    forma + " de " + productoId + ": la nueva debe regir desde hoy");
        }
    }

    /**
     * El bloqueo que la otra transacción tiene y alguien espera, o nulo si nadie espera. Solo
     * cuenta lo que se espera en las tablas que escribe la edición y en esta base: lo que haga
     * otro cliente del mismo servidor no es de esta prueba. Una espera en otra tabla no pasa
     * desapercibida: la segunda edición no termina a tiempo.
     */
    private String bloqueoEsperado() {
        return jdbc.sql("""
                        SELECT CONCAT(l.object_name, '.', COALESCE(l.index_name, '-'), ' ',
                                      l.lock_mode, ' ', COALESCE(l.lock_data, ''),
                                      ' (pide ', p.lock_mode, ' en: ',
                                      COALESCE(REGEXP_REPLACE(s.sql_text, '[[:space:]]+', ' '), '?'), ')')
                          FROM performance_schema.data_lock_waits w
                          JOIN performance_schema.data_locks l
                            ON l.engine_lock_id = w.blocking_engine_lock_id
                          JOIN performance_schema.data_locks p
                            ON p.engine_lock_id = w.requesting_engine_lock_id
                          LEFT JOIN performance_schema.events_statements_current s
                            ON s.thread_id = w.requesting_thread_id
                         WHERE p.object_schema = DATABASE()
                           AND p.object_name IN ('productos', 'reglas_margen', 'historico_costos')
                         LIMIT 1
                        """)
                .query(String.class).optional().orElse(null);
    }

    /**
     * La segunda edición debe terminar sola. Si en algún momento queda esperando un bloqueo,
     * la prueba falla en el acto en lugar de esperar al tiempo máximo del motor.
     */
    private void esperarQueTermineSinEsperarALaPrimera(Future<?> segunda) throws InterruptedException {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(ESPERA_MAXIMA_EN_SEGUNDOS);
        while (System.nanoTime() < limite) {
            if (segunda.isDone()) {
                return;
            }
            String esperado = bloqueoEsperado();
            if (esperado != null) {
                fail("la segunda edición quedó esperando a la primera en " + esperado);
            }
            Thread.sleep(20);
        }
        fail("la segunda edición no terminó a tiempo");
    }

    /** Devuelve el bloqueo en que la segunda edición quedó esperando. */
    private String esperarAQueQuedeEsperando(Future<?> segunda) throws Exception {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(ESPERA_MAXIMA_EN_SEGUNDOS);
        while (System.nanoTime() < limite) {
            if (segunda.isDone()) {
                segunda.get();
                fail("la segunda edición del mismo producto terminó sin esperar a la primera");
            }
            String esperado = bloqueoEsperado();
            if (esperado != null) {
                return esperado;
            }
            Thread.sleep(20);
        }
        fail("la segunda edición no llegó a esperar a la primera");
        return null;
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

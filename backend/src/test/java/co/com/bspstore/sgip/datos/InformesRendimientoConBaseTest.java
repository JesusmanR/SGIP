package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.EstadoDeReposicion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import co.com.bspstore.sgip.logica.informes.ServicioInformeInventario;
import co.com.bspstore.sgip.logica.informes.ServicioInformePendientes;
import co.com.bspstore.sgip.logica.informes.ServicioInformeSinMovimiento;
import co.com.bspstore.sgip.logica.informes.ServicioInformeVentas;
import co.com.bspstore.sgip.util.Hoy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El presupuesto de rendimiento de los cuatro informes (spec §5.6): con 10 000 referencias por empresa y unas
 * 20 000 líneas de venta en 90 días, la primera página con sus totales de cada informe responde en menos de
 * 5 s, como la mediana de 5 ejecuciones. Imprime la mediana de cada uno y el {@code EXPLAIN} de cada consulta.
 *
 * ## La siembra
 *
 * Dos empresas con el mismo volumen, para que el filtro {@code empresa_id} cuente: las consultas que miran el
 * kárdex o las ventas sin ese filtro en el índice leerían también las filas de la otra. Se siembra con
 * sentencias {@code INSERT ... SELECT} por lotes (nada fila por fila) y se borra al terminar.
 *
 * Por empresa: 10 000 productos (2 % inactivos, 4 % en negativo, algunos en cero, 90 % con regla de precio),
 * 10 000 ventas de dos líneas en los últimos 90 días (20 000 líneas con su {@code EGRESO} en el kárdex),
 * 2 000 ventas más antiguas de una línea (para que la «última venta» de los productos quietos exista), un
 * ingreso inicial por producto, unas 300 devoluciones parciales, 50 ventas devueltas por completo (ANULADA) y
 * unos 1 600 encargos, la mitad de productos en negativo (pendientes) y la mitad de productos que ya llegaron.
 * Nueve vendedores se reparten las ventas.
 */
@Tag("conBase")
@SpringBootTest
class InformesRendimientoConBaseTest {

    private static final int PRODUCTOS = 10_000;
    private static final int VENTAS_RECIENTES = 10_000;
    private static final int VENTAS_ANTIGUAS = 2_000;
    /** Los productos 1..6000 se venden en el período; del 6001 en adelante, no. */
    private static final int PRODUCTOS_VENDIDOS = 6_000;
    private static final int VENDEDORES = 8;
    private static final long DIAS_DEL_PERIODO = 90;
    private static final long PRESUPUESTO_MS = 5_000;
    private static final int EJECUCIONES = 5;
    /** El índice de la V53, que este informe necesita en el kárdex. */
    private static final String INDICE_DEL_KARDEX = "ix_movimientos_empresa_tipo_producto_fecha";

    @Autowired ServicioInformeInventario inventario;
    @Autowired ServicioInformeSinMovimiento sinMovimiento;
    @Autowired ServicioInformeVentas ventas;
    @Autowired ServicioInformePendientes pendientes;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired Clock reloj;
    @MockitoSpyBean JdbcClient jdbc;

    private final List<EmpresaDePrueba> empresas = new ArrayList<>();
    private EmpresaDePrueba empresa;

    @BeforeEach
    void sembrarDosEmpresas() {
        empresa = nuevaEmpresa("Rendimiento A");
        EmpresaDePrueba otra = nuevaEmpresa("Rendimiento B");
        sembrar(empresa);
        sembrar(otra);
        actualizarEstadisticas();
        empresa.entrar();
    }

    @AfterEach
    void borrar() {
        for (EmpresaDePrueba creada : empresas) {
            creada.borrar(jdbc);
        }
    }

    /**
     * Las estadísticas de lo recién sembrado: sin esto el optimizador decide con las del momento en que las
     * tablas estaban casi vacías, y el EXPLAIN (y los tiempos) dependerían de cuándo las recalcule el motor.
     */
    private void actualizarEstadisticas() {
        for (String tabla : List.of("productos", "reglas_margen", "usuarios", "clientes", "ventas", "venta_items",
                "movimientos_inventario", "devoluciones", "devolucion_items")) {
            jdbc.sql("ANALYZE TABLE " + tabla).query().listOfRows();
        }
    }

    private EmpresaDePrueba nuevaEmpresa(String nombre) {
        EmpresaDePrueba creada = EmpresaDePrueba.crear(nombre, plataforma, jdbc, categorias, proveedores);
        empresas.add(creada);
        return creada;
    }

    // ------------------------------------------------------------------------------------ la prueba

    @Test
    void cadaInformeEnMenosDeCincoSegundos() throws IOException {
        LocalDate hoy = Hoy.de(reloj);
        Periodo periodo = new Periodo(hoy.minusDays(DIAS_DEL_PERIODO), hoy);
        Periodo sinMovimientoPorOmision = sinMovimiento.periodo(null, null);

        Map<String, Runnable> paginas = new LinkedHashMap<>();
        paginas.put("inventario valorizado", () -> inventario.pagina(null, null, 0, 200));
        paginas.put("sin movimiento", () -> sinMovimiento.pagina(sinMovimientoPorOmision, null, 0, 200));
        paginas.put("ventas netas por producto", () -> ventas.pagina(periodo, Agrupacion.PRODUCTO, 0, 200));
        paginas.put("ventas netas por vendedor", () -> ventas.pagina(periodo, Agrupacion.VENDEDOR, 0, 200));
        paginas.put("pendientes (pendiente)", () -> pendientes.pagina(EstadoDeReposicion.PENDIENTE, 0, 200));
        paginas.put("pendientes (llegó)", () -> pendientes.pagina(EstadoDeReposicion.LLEGO, 0, 200));

        // Que la siembra sea la que se quiso: cada informe tiene algo real que medir.
        assertTrue(inventario.pagina(null, null, 0, 200).totalFilas() > 9_000, "el inventario tiene miles de filas");
        assertTrue(sinMovimiento.pagina(sinMovimientoPorOmision, null, 0, 200).totalFilas() > 3_000,
                "los productos sin vender salen en «sin movimiento»");
        assertTrue(ventas.pagina(periodo, Agrupacion.PRODUCTO, 0, 200).totales().devueltas() > 0,
                "hay devoluciones que restar");
        assertEquals(9, ventas.pagina(periodo, Agrupacion.VENDEDOR, 0, 200).totalFilas(), "nueve vendedores");
        assertTrue(pendientes.pagina(EstadoDeReposicion.PENDIENTE, 0, 200).totalFilas() > 500, "hay encargos");
        assertTrue(pendientes.pagina(EstadoDeReposicion.LLEGO, 0, 200).totalFilas() > 500, "y los hay que llegaron");

        Map<String, Long> medianas = new LinkedHashMap<>();
        paginas.forEach((nombre, informe) -> medianas.put(nombre, mediana(informe)));
        medianas.forEach((nombre, ms) -> System.out.printf("RENDIMIENTO página 0 con totales, %s: mediana %d ms%n",
                nombre, ms));

        // El Excel recorre todo con un cursor: no es parte del presupuesto, pero se mide para el informe.
        Map<String, Long> excels = new LinkedHashMap<>();
        excels.put("inventario valorizado", mediana(() -> {
            try {
                inventario.escribirExcel(null, null, OutputStream.nullOutputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }));
        excels.put("sin movimiento", mediana(() -> {
            try {
                sinMovimiento.escribirExcel(sinMovimientoPorOmision, null, OutputStream.nullOutputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }));
        excels.put("ventas netas por producto", mediana(() -> {
            try {
                ventas.escribirExcel(periodo, Agrupacion.PRODUCTO, OutputStream.nullOutputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }));
        excels.put("pendientes", mediana(() -> {
            try {
                pendientes.escribirExcel(EstadoDeReposicion.PENDIENTE, OutputStream.nullOutputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }));
        excels.forEach((nombre, ms) -> System.out.printf("RENDIMIENTO Excel completo, %s: mediana %d ms%n",
                nombre, ms));

        Map<String, Runnable> paraExplicar = new LinkedHashMap<>(paginas);
        paraExplicar.put("sin movimiento (Excel)", () -> {
            try {
                sinMovimiento.escribirExcel(sinMovimientoPorOmision, null, OutputStream.nullOutputStream());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        });
        List<Explicada> explicadas = explicarCadaConsulta(paraExplicar, Map.of(
                "empresa", empresa.empresaId,
                "inicio", periodo.inicio(),
                "fin", periodo.fin(),
                "tamano", 200,
                "desplazamiento", 0L,
                "llego", false,
                "categoria", empresa.categoriaId,
                "patron", "%a%",
                "ids", idsDePrimerosProductos()));

        // El índice del kárdex (V53) está protegido: sin él, el NOT EXISTS recorre los egresos de todos los
        // productos de la empresa por (empresa_id, producto_id) y la «última venta» agrupada del Excel lee por
        // (tipo, fecha) los egresos de TODAS las empresas y descarta las ajenas.
        // Se cuentan las comprobaciones que de verdad se hacen: si el SQL cambia de texto y ya no se reconoce, la
        // prueba no puede quedar verde sin mirar nada.
        int antijoinsDelInforme = 0;
        int agrupadasDelExcel = 0;
        for (Explicada e : explicadas) {
            if (e.informe().equals("sin movimiento") && e.sql().contains("NOT EXISTS")) {
                antijoinsDelInforme++;
                assertTrue(e.arbol().contains(INDICE_DEL_KARDEX),
                        "el NOT EXISTS de «sin movimiento» debe usar " + INDICE_DEL_KARDEX + ": " + e.arbol());
            }
            if (e.informe().equals("sin movimiento (Excel)") && e.sql().contains("GROUP BY producto_id")) {
                agrupadasDelExcel++;
                assertTrue(e.arbol().split(INDICE_DEL_KARDEX, -1).length - 1 >= 2,
                        "el antijoin y la última venta agrupada del Excel deben usar " + INDICE_DEL_KARDEX
                                + ": " + e.arbol());
            }
        }
        assertEquals(2, antijoinsDelInforme, "los totales y la página de «sin movimiento» llevan el NOT EXISTS");
        assertEquals(1, agrupadasDelExcel, "el Excel de «sin movimiento» lleva la última venta agrupada");

        medianas.forEach((nombre, ms) ->
                assertTrue(ms < PRESUPUESTO_MS, nombre + ": mediana " + ms + " ms, el presupuesto es " + PRESUPUESTO_MS));
        excels.forEach((nombre, ms) ->
                assertTrue(ms < PRESUPUESTO_MS, "Excel de " + nombre + ": mediana " + ms + " ms"));
    }

    /** Una ejecución de calentamiento y la mediana de cinco; imprime la primera (en frío) también. */
    private long mediana(Runnable informe) {
        long inicio = System.nanoTime();
        informe.run();
        long enFrio = (System.nanoTime() - inicio) / 1_000_000;
        long[] tiempos = new long[EJECUCIONES];
        for (int i = 0; i < EJECUCIONES; i++) {
            long t0 = System.nanoTime();
            informe.run();
            tiempos[i] = (System.nanoTime() - t0) / 1_000_000;
        }
        Arrays.sort(tiempos);
        System.out.printf("RENDIMIENTO   (primera, en frío: %d ms; las cinco: %s)%n", enFrio, Arrays.toString(tiempos));
        return tiempos[EJECUCIONES / 2];
    }

    // ------------------------------------------------------------------------------------ EXPLAIN

    private List<Integer> idsDePrimerosProductos() {
        return jdbc.sql("SELECT producto_id FROM productos WHERE empresa_id = :e ORDER BY producto_id LIMIT 50")
                .param("e", empresa.empresaId).query(Integer.class).list();
    }

    private record Explicada(String informe, String sql, String arbol) {
    }

    /**
     * Captura el SQL de cada informe (lo que pasa por {@code JdbcClient.sql}), lo explica con sus parámetros y lo
     * imprime; devuelve cada árbol para que la prueba afirme sobre él.
     */
    private List<Explicada> explicarCadaConsulta(Map<String, Runnable> paginas, Map<String, Object> parametros) {
        List<Explicada> explicadas = new ArrayList<>();
        for (Map.Entry<String, Runnable> informe : paginas.entrySet()) {
            Mockito.clearInvocations(jdbc);
            informe.getValue().run();
            Set<String> consultas = new LinkedHashSet<>();
            for (Invocation llamada : Mockito.mockingDetails(jdbc).getInvocations()) {
                if (llamada.getMethod().getName().equals("sql") && llamada.getArguments().length == 1
                        && llamada.getArgument(0) instanceof String sql) {
                    consultas.add(sql);
                }
            }
            int n = 0;
            for (String sql : consultas) {
                n++;
                Mockito.clearInvocations(jdbc);
                var explain = jdbc.sql("EXPLAIN FORMAT=TREE " + sql);
                for (Map.Entry<String, Object> p : parametros.entrySet()) {
                    if (sql.contains(":" + p.getKey())) {
                        explain = explain.param(p.getKey(), p.getValue());
                    }
                }
                System.out.println("EXPLAIN " + informe.getKey() + " #" + n + ":");
                for (Map<String, Object> fila : explain.query().listOfRows()) {
                    String arbol = String.valueOf(fila.get("EXPLAIN"));
                    System.out.println("EXPLAIN   " + arbol);
                    explicadas.add(new Explicada(informe.getKey(), sql, arbol));
                }
            }
        }
        return explicadas;
    }

    // ------------------------------------------------------------------------------------ la siembra

    /** Los números 1..{@code hasta} como una tabla derivada: nada de CTE recursivas ni de tablas auxiliares. */
    private static String numeros(int hasta) {
        String digitos = "(SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL "
                + "SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 "
                + "UNION ALL SELECT 9)";
        return "(SELECT x.n FROM (SELECT a.d + 10 * b.d + 100 * c.d + 1000 * e.d + 10000 * f.d + 1 AS n FROM "
                + digitos + " a, " + digitos + " b, " + digitos + " c, " + digitos + " e, " + digitos + " f) x "
                + "WHERE x.n <= " + hasta + ")";
    }

    private void sembrar(EmpresaDePrueba de) {
        LocalDateTime ahora = Hoy.ahora(reloj);
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("e", de.empresaId);
        p.put("marca", de.marca);
        p.put("ahora", ahora);
        p.put("admin", de.usuarioId);
        p.put("categoria", de.categoriaId);
        p.put("proveedor", de.proveedorId);

        ejecutar("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash, cambio_clave_req)
                SELECT :e, (SELECT rol_id FROM roles WHERE nombre = 'VENDEDOR'), CONCAT('Vendedor ', n),
                       CONCAT('v', n, '-', :marca, '@ejemplo.co'), 'no-sirve-para-ingresar', 0
                  FROM %s s
                """.formatted(numeros(VENDEDORES)), p);
        List<Integer> usuarios = new ArrayList<>(
                jdbc.sql("SELECT usuario_id FROM usuarios WHERE empresa_id = :e ORDER BY usuario_id")
                        .param("e", de.empresaId).query(Integer.class).list());
        // ELT(1 + MOD(n, 9), id1, ..., id9): cada venta le toca a uno de los nueve (el administrador y los ocho).
        String vendedor = "ELT(1 + MOD(s.n, " + usuarios.size() + "), "
                + usuarios.stream().map(String::valueOf).collect(Collectors.joining(", ")) + ")";
        ejecutar("""
                INSERT INTO clientes (empresa_id, razon_social, tipo_documento, nit, ciudad, consumidor_final)
                VALUES (:e, 'Consumidor final', 'CC', '222222222222', 'Cali', 1)
                """, p);
        p.put("cliente", jdbc.sql("SELECT cliente_id FROM clientes WHERE empresa_id = :e")
                .param("e", de.empresaId).query(Integer.class).single());

        // Productos: 2 % inactivos (la mitad de ellos en negativo), 4 % en negativo, 5 % en cero.
        ejecutar("""
                INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku, nombre, costo,
                                       existencia, existencia_minima, activo)
                SELECT :e, :categoria, :proveedor, %1$s, %1$s, CONCAT('Producto ', s.n),
                       1000 + MOD(s.n * 37, 9000),
                       CASE WHEN MOD(s.n, 25) = 0 THEN -(1 + MOD(s.n, 5))
                            WHEN MOD(s.n, 20) = 3 THEN 0
                            ELSE 1 + MOD(s.n * 13, 200) END,
                       5, MOD(s.n, 50) <> 25
                  FROM %2$s s
                """.formatted(codigoDeProducto("s.n"), numeros(PRODUCTOS)), p);
        // Reglas de precio de contado y de crédito para el 90 %; una de cada siete, sobre precio.
        for (String forma : List.of("CONTADO", "CREDITO")) {
            p.put("forma", forma);
            ejecutar("""
                    INSERT INTO reglas_margen (empresa_id, producto_id, forma_pago, forma_calculo, factor,
                                               vigente_desde)
                    SELECT :e, producto_id, :forma,
                           IF(MOD(producto_id, 7) = 0, 'SOBRE_PRECIO', 'SOBRE_COSTO'),
                           1.2 + MOD(producto_id, 5) / 10, '2026-01-01'
                      FROM productos
                     WHERE empresa_id = :e AND MOD(producto_id, 10) <> 4
                    """, p);
        }
        // El ingreso inicial de lo que hay en bodega, hace 100 días.
        ejecutar("""
                INSERT INTO movimientos_inventario (empresa_id, producto_id, usuario_id, tipo, cantidad,
                                                    existencia_anterior, existencia_posterior, fecha, motivo)
                SELECT :e, producto_id, :admin, 'INGRESO', existencia, 0, existencia,
                       :ahora - INTERVAL 100 DAY, 'Saldo inicial del producto'
                  FROM productos
                 WHERE empresa_id = :e AND existencia > 0
                """, p);

        // Ventas de dos líneas en los últimos 90 días y ventas antiguas de una línea de los productos quietos.
        sembrarVentas(p, vendedor, "V", VENTAS_RECIENTES, 1, PRODUCTOS_VENDIDOS, true, 0, DIAS_DEL_PERIODO * 86_400);
        sembrarVentas(p, vendedor, "O", VENTAS_ANTIGUAS, PRODUCTOS_VENDIDOS + 1, 2_000, false,
                100L * 86_400, 150L * 86_400);

        // Lo cobrado: el subtotal y el IVA de cada venta salen de sus líneas.
        ejecutar("""
                UPDATE ventas v
                  JOIN (SELECT venta_id, SUM(subtotal) AS subtotal, SUM(valor_iva) AS iva
                          FROM venta_items WHERE empresa_id = :e GROUP BY venta_id) t ON t.venta_id = v.venta_id
                   SET v.subtotal = t.subtotal, v.iva = t.iva
                 WHERE v.empresa_id = :e
                """, p);
        // Una venta con un encargo es una venta sin existencia, autorizada.
        ejecutar("""
                UPDATE ventas v
                   SET v.sin_existencia = 1, v.autorizada_por = :admin, v.motivo_sin_existencia = 'Encargo',
                       v.reposicion_pendiente = 1
                 WHERE v.empresa_id = :e
                   AND EXISTS (SELECT 1 FROM venta_items i
                                WHERE i.empresa_id = :e AND i.venta_id = v.venta_id AND i.cantidad_encargo > 0)
                """, p);
        // El kárdex de cada línea vendida: un EGRESO con la fecha de la venta.
        ejecutar("""
                INSERT INTO movimientos_inventario (empresa_id, producto_id, usuario_id, tipo, cantidad,
                                                    existencia_anterior, existencia_posterior, documento, fecha)
                SELECT :e, i.producto_id, v.usuario_id, 'EGRESO', i.cantidad, 100, 100 - i.cantidad,
                       v.consecutivo, v.fecha
                  FROM venta_items i
                  JOIN ventas v ON v.empresa_id = i.empresa_id AND v.venta_id = i.venta_id
                 WHERE i.empresa_id = :e AND v.empresa_id = :e
                """, p);

        // Devoluciones parciales (una de cada 33 ventas recientes, una unidad de su primera línea).
        ejecutar("""
                INSERT INTO devoluciones (empresa_id, consecutivo, venta_id, motivo, autorizado_por, registrado_por,
                                          creado_en, clave_idempotencia, huella_carga, estado_resultante,
                                          saldo_por_cobrar)
                SELECT :e, CONCAT('D', SUBSTRING(v.consecutivo, 2)), v.venta_id, 'Prueba', :admin, :admin,
                       LEAST(v.fecha + INTERVAL 1 HOUR, :ahora), UUID(), REPEAT('0', 64), 'DEVUELTA_PARCIAL', 0
                  FROM ventas v
                 WHERE v.empresa_id = :e AND v.consecutivo LIKE 'V%'
                   AND MOD(CAST(SUBSTRING(v.consecutivo, 2) AS UNSIGNED), 33) = 0
                """, p);
        ejecutar("""
                INSERT INTO devolucion_items (devolucion_id, empresa_id, producto_id, cantidad, valor)
                SELECT d.devolucion_id, d.empresa_id, i.producto_id, 1,
                       ROUND((i.subtotal + i.valor_iva) / i.cantidad, 2)
                  FROM devoluciones d
                  JOIN venta_items i ON i.empresa_id = d.empresa_id AND i.venta_id = d.venta_id
                 WHERE d.empresa_id = :e AND d.consecutivo LIKE 'D%'
                   AND i.item_id = (SELECT MIN(m.item_id) FROM venta_items m
                                     WHERE m.empresa_id = :e AND m.venta_id = d.venta_id)
                """, p);
        // Ventas devueltas por completo (una de cada 200): quedan ANULADA y sus dos líneas se devuelven.
        ejecutar("""
                INSERT INTO devoluciones (empresa_id, consecutivo, venta_id, motivo, autorizado_por, registrado_por,
                                          creado_en, clave_idempotencia, huella_carga, estado_resultante,
                                          saldo_por_cobrar)
                SELECT :e, CONCAT('A', SUBSTRING(v.consecutivo, 2)), v.venta_id, 'Prueba', :admin, :admin,
                       LEAST(v.fecha + INTERVAL 1 HOUR, :ahora), UUID(), REPEAT('0', 64), 'ANULADA', 0
                  FROM ventas v
                 WHERE v.empresa_id = :e AND v.consecutivo LIKE 'V%'
                   AND MOD(CAST(SUBSTRING(v.consecutivo, 2) AS UNSIGNED), 200) = 1
                """, p);
        ejecutar("""
                INSERT INTO devolucion_items (devolucion_id, empresa_id, producto_id, cantidad, valor)
                SELECT d.devolucion_id, d.empresa_id, i.producto_id, i.cantidad, i.subtotal + i.valor_iva
                  FROM devoluciones d
                  JOIN venta_items i ON i.empresa_id = d.empresa_id AND i.venta_id = d.venta_id
                 WHERE d.empresa_id = :e AND d.consecutivo LIKE 'A%'
                """, p);
        ejecutar("""
                UPDATE ventas v JOIN devoluciones d ON d.empresa_id = v.empresa_id AND d.venta_id = v.venta_id
                   SET v.estado = 'ANULADA', v.estado_pago = 'ANULADA'
                 WHERE v.empresa_id = :e AND d.empresa_id = :e AND d.consecutivo LIKE 'A%'
                """, p);
    }

    /** {@code P00042-<marca>}: el código del producto número {@code n}, para unirlo sin guardar sus ids. */
    private static String codigoDeProducto(String n) {
        return "CONCAT('P', LPAD(" + n + ", 5, '0'), '-', :marca)";
    }

    /**
     * {@code cuantas} ventas {@code prefijo + n}, con una línea (o dos: la segunda, medio rango después, para
     * que no repita el producto). El producto de la venta {@code n} es {@code primero + MOD(n * 7919, rango)}:
     * 7919 es primo y no divide los rangos, así que todos los productos del rango se venden. La fecha cae entre
     * {@code minimoSegundos} y {@code minimoSegundos + rangoSegundos} antes de ahora. Los productos de número
     * 25k y 25k + 1 de las ventas recientes salen como encargo (los primeros están en negativo; los segundos,
     * ya llegaron).
     */
    private void sembrarVentas(Map<String, Object> p, String vendedor, String prefijo, int cuantas, int primero,
                               int rango, boolean dosLineas, long minimoSegundos, long rangoSegundos) {
        Map<String, Object> q = new LinkedHashMap<>(p);
        q.put("prefijo", prefijo);
        q.put("minimo", minimoSegundos);
        q.put("rango", rangoSegundos);
        ejecutar("""
                INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, fecha, forma_pago, estado_pago)
                SELECT :e, CONCAT(:prefijo, s.n), :cliente, %s,
                       :ahora - INTERVAL (:minimo + MOD(s.n * 7919, :rango)) SECOND, 'CONTADO', 'PAGADA'
                  FROM %s s
                """.formatted(vendedor, numeros(cuantas)), q);
        for (int linea = 0; linea < (dosLineas ? 2 : 1); linea++) {
            // La segunda línea cae medio rango después, módulo el rango: nunca el mismo producto que la primera.
            String numeroDeProducto = primero + " + MOD(s.n * 7919 + " + (linea * rango / 2) + ", " + rango + ")";
            ejecutar("""
                    INSERT INTO venta_items (venta_id, empresa_id, producto_id, cantidad, precio_unitario,
                                             costo_unitario, tarifa_iva, tratamiento_iva, subtotal, valor_iva,
                                             utilidad, descuento, cantidad_encargo, entrega_estimada)
                    SELECT v.venta_id, :e, pr.producto_id, 1 + MOD(s.n, 3), ROUND(pr.costo * 1.3),
                           pr.costo, 0.19, 'GRAVADO',
                           (1 + MOD(s.n, 3)) * ROUND(pr.costo * 1.3),
                           ROUND((1 + MOD(s.n, 3)) * ROUND(pr.costo * 1.3) * 0.19, 2),
                           (1 + MOD(s.n, 3)) * (ROUND(pr.costo * 1.3) - pr.costo), 0,
                           IF(:encargos AND MOD(s.pn, 25) IN (0, 1), 1 + MOD(s.n, 3), 0),
                           IF(:encargos AND MOD(s.pn, 25) IN (0, 1), CAST(:ahora AS DATE) + INTERVAL 7 DAY, NULL)
                      FROM (SELECT n, %s AS pn FROM %s t) s
                      JOIN ventas v ON v.empresa_id = :e AND v.consecutivo = CONCAT(:prefijo, s.n)
                      JOIN productos pr ON pr.empresa_id = :e AND pr.codigo = %s
                    """.formatted(numeroDeProducto.replace("s.n", "n"), numeros(cuantas),
                    codigoDeProducto("s.pn")), conEncargos(q, dosLineas));
        }
    }

    private static Map<String, Object> conEncargos(Map<String, Object> q, boolean encargos) {
        Map<String, Object> copia = new LinkedHashMap<>(q);
        copia.put("encargos", encargos);
        return copia;
    }

    private void ejecutar(String sql, Map<String, Object> parametros) {
        var s = jdbc.sql(sql);
        for (Map.Entry<String, Object> p : parametros.entrySet()) {
            if (sql.contains(":" + p.getKey())) {
                s = s.param(p.getKey(), p.getValue());
            }
        }
        s.update();
    }
}

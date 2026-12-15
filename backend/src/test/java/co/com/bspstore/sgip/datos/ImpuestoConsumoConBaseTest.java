package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.Cliente;
import co.com.bspstore.sgip.modelo.TipoDocumento;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El impuesto nacional al consumo (INC 8 %) en el esquema y en la vista (V57), contra la base real.
 *
 * La tabla de la sección 5.2 del diseño, fila por fila: qué impuesto, qué tarifa y qué total le da
 * `v_precios_producto` a un producto según los dos interruptores de la empresa (`responsable_iva`,
 * `responsable_inc`) y la regla que rige. Cada producto tiene un precio de contado fijo de 10 000 para que
 * el total se lea a simple vista: 10 800 con el INC, 11 900 con el IVA del 19 %, 10 000 sin impuesto.
 *
 * Además: la fila `INC_8` sembrada, las columnas nuevas con su valor por defecto, las restricciones
 * `ck_ventas_inc` y `ck_cotizaciones_inc`, y que el total y el neto de una venta no cambian de fórmula.
 *
 * Crea sus empresas y las borra al terminar. La única prueba que toca el catálogo de la plataforma
 * (desactivar `INC_8`) lo hace dentro de una transacción que se deshace.
 */
@Tag("conBase")
@SpringBootTest
class ImpuestoConsumoConBaseTest {

    private static final String PRECIO = "10000";

    @Autowired JdbcClient jdbc;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired RepositorioClientes clientes;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired PlatformTransactionManager transacciones;

    private final List<EmpresaDePrueba> empresas = new ArrayList<>();
    private int productosCreados;

    @AfterEach
    void borrarLoQueCreo() {
        for (EmpresaDePrueba creada : empresas) {
            creada.borrar(jdbc);
        }
        empresas.clear();
    }

    // ------------------------------------------------------------ ayudas

    /** Lo que la vista dice del producto: lo que la caja copia a la línea. */
    private record Fila(String tratamiento, BigDecimal tarifa, String clase, int sinConfigurar, BigDecimal total) {
    }

    /** Una empresa con los dos interruptores como se pidan. */
    private EmpresaDePrueba empresa(boolean responsableIva, boolean responsableInc) {
        EmpresaDePrueba creada = EmpresaDePrueba.crear("Impuesto al consumo", plataforma, jdbc, categorias, proveedores);
        empresas.add(creada);
        jdbc.sql("""
                INSERT INTO empresa_config (empresa_id, responsable_iva, responsable_inc)
                VALUES (:e, :iva, :inc)
                ON DUPLICATE KEY UPDATE responsable_iva = :iva, responsable_inc = :inc
                """).param("e", creada.empresaId).param("iva", responsableIva).param("inc", responsableInc).update();
        return creada;
    }

    /** Un producto de la categoría de la empresa con precio de contado fijo de 10 000. */
    private Integer producto(EmpresaDePrueba de) {
        KeyHolder llave = new GeneratedKeyHolder();
        String codigo = "INC" + (++productosCreados) + "-" + de.marca;
        jdbc.sql("""
                INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku, nombre, costo)
                VALUES (:e, :cat, :prov, :codigo, :codigo, 'Producto de prueba', 5000)
                """).param("e", de.empresaId).param("cat", de.categoriaId).param("prov", de.proveedorId)
                .param("codigo", codigo).update(llave);
        Integer id = llave.getKeyAs(Number.class).intValue();
        jdbc.sql("""
                INSERT INTO reglas_margen (empresa_id, producto_id, forma_pago, forma_calculo, factor, precio_fijo,
                                           vigente_desde)
                VALUES (:e, :p, 'CONTADO', 'SOBRE_COSTO', NULL, :precio, CURDATE() - INTERVAL 1 MONTH)
                """).param("e", de.empresaId).param("p", id).param("precio", new BigDecimal(PRECIO)).update();
        return id;
    }

    private void reglaGeneral(EmpresaDePrueba de, String codigo) {
        regla(de, null, null, codigo);
    }

    private void reglaDeCategoria(EmpresaDePrueba de, String codigo) {
        regla(de, de.categoriaId, null, codigo);
    }

    private void reglaDeProducto(EmpresaDePrueba de, Integer productoId, String codigo) {
        regla(de, null, productoId, codigo);
    }

    private void regla(EmpresaDePrueba de, Integer categoriaId, Integer productoId, String codigo) {
        jdbc.sql("""
                INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
                SELECT :e, :cat, :p, t.tipo_impuesto_id, CURDATE() - INTERVAL 1 MONTH
                  FROM tipos_impuesto t WHERE t.codigo = :codigo
                """).param("e", de.empresaId).param("cat", categoriaId).param("p", productoId)
                .param("codigo", codigo).update();
    }

    /** El regla_iva_id que eligió v_regla_iva para el producto; nulo si no ganó ninguna regla real. */
    private Integer reglaGanadora(EmpresaDePrueba de, Integer productoId) {
        // list() y no single(): la fila existe siempre, pero su regla_iva_id puede ser NULL.
        List<Integer> filas = jdbc.sql(
                        "SELECT regla_iva_id FROM v_regla_iva WHERE empresa_id = :e AND producto_id = :p")
                .param("e", de.empresaId).param("p", productoId)
                .query((rs, n) -> rs.getObject(1, Integer.class)).list();
        assertEquals(1, filas.size(), "v_regla_iva da una sola fila por producto");
        return filas.get(0);
    }

    /** El id de la única regla de la empresa con ese alcance (categoría y producto nulos: la general). */
    private Integer idDeRegla(EmpresaDePrueba de, Integer categoriaId, Integer productoId) {
        return jdbc.sql("""
                SELECT regla_iva_id FROM reglas_iva
                 WHERE empresa_id = :e AND categoria_id <=> :cat AND producto_id <=> :p
                """).param("e", de.empresaId).param("cat", categoriaId).param("p", productoId)
                .query(Integer.class).single();
    }

    private Fila fila(EmpresaDePrueba de, Integer productoId) {
        return jdbc.sql("""
                SELECT tratamiento_iva, tarifa_contado, clase_impuesto, tributacion_sin_configurar, total_contado
                  FROM v_precios_producto WHERE empresa_id = :e AND producto_id = :p
                """).param("e", de.empresaId).param("p", productoId)
                .query((rs, n) -> new Fila(rs.getString(1), rs.getBigDecimal(2), rs.getString(3), rs.getInt(4),
                        rs.getBigDecimal(5)))
                .single();
    }

    private static void esperar(Fila fila, String tratamiento, String tarifa, String clase, int sinConfigurar,
                                String total) {
        assertEquals(tratamiento, fila.tratamiento(), "tratamiento_iva");
        assertEquals(0, new BigDecimal(tarifa).compareTo(fila.tarifa()),
                "tarifa_contado: se esperaba " + tarifa + " y fue " + fila.tarifa());
        assertEquals(clase, fila.clase(), "clase_impuesto");
        assertEquals(sinConfigurar, fila.sinConfigurar(), "tributacion_sin_configurar");
        assertEquals(0, new BigDecimal(total).compareTo(fila.total()),
                "total_contado: se esperaba " + total + " y fue " + fila.total());
    }

    private String columna(String tabla, String columna, String dato) {
        return jdbc.sql("""
                SELECT %s FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = :t AND column_name = :c
                """.formatted(dato)).param("t", tabla).param("c", columna).query(String.class).optional().orElse(null);
    }

    private List<String> columnas(String vista) {
        return jdbc.sql("""
                SELECT column_name FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = :t
                 ORDER BY ordinal_position
                """).param("t", vista).query(String.class).list();
    }

    // ------------------------------------------------------------ la tabla de la sección 5.2

    /**
     * Fila 1: con el INC apagado, las cuatro filas del ADR-0024 quedan idénticas a hoy, y la clase es IVA.
     */
    @Test
    void conElIncApagadoLasCuatroFilasDelAdr0024NoCambian() {
        EmpresaDePrueba noResponsable = empresa(false, false);
        esperar(fila(noResponsable, producto(noResponsable)), "NO_GRAVADO", "0", "IVA", 0, PRECIO);

        EmpresaDePrueba responsable = empresa(true, false);
        esperar(fila(responsable, producto(responsable)), null, "0", "IVA", 1, PRECIO);

        EmpresaDePrueba conGeneral = empresa(true, false);
        reglaGeneral(conGeneral, "IVA_19");
        esperar(fila(conGeneral, producto(conGeneral)), "GRAVADO", "0.1900", "IVA", 0, "11900");

        EmpresaDePrueba dejaDeSerResponsable = empresa(false, false);
        reglaGeneral(dejaDeSerResponsable, "IVA_19");
        esperar(fila(dejaDeSerResponsable, producto(dejaDeSerResponsable)), "NO_GRAVADO", "0", "IVA", 0, PRECIO);
    }

    /** Fila 2: la empresa no responsable de IVA que activa el INC cobra 8 % en los productos sin regla. */
    @Test
    void noResponsableDeIvaConIncYSinReglaCobraElOcho() {
        EmpresaDePrueba e = empresa(false, true);
        Integer p = producto(e);

        esperar(fila(e, p), "GRAVADO", "0.0800", "INC", 0, "10800");
        var regla = jdbc.sql("""
                SELECT codigo_impuesto, regla_iva_id, responsable_inc, clase_impuesto
                  FROM v_regla_iva WHERE empresa_id = :e AND producto_id = :p
                """).param("e", e.empresaId).param("p", p)
                .query((rs, n) -> new Object[] {rs.getString(1), rs.getObject(2), rs.getInt(3), rs.getString(4)})
                .single();
        assertEquals("INC_8", regla[0], "la fila virtual apunta a INC_8");
        assertNull(regla[1], "la fila virtual no tiene regla_iva_id: no se inserta en reglas_iva");
        assertEquals(1, regla[2], "v_regla_iva expone responsable_inc");
        assertEquals("INC", regla[3]);
        assertEquals(0, jdbc.sql("SELECT COUNT(*) FROM reglas_iva WHERE empresa_id = :e")
                .param("e", e.empresaId).query(Integer.class).single(), "el interruptor no crea reglas");
    }

    /** Fila 3: el INC por defecto gana a la regla general de IVA. */
    @Test
    void elIncPorDefectoGanaALaReglaGeneral() {
        EmpresaDePrueba e = empresa(true, true);
        reglaGeneral(e, "IVA_19");

        esperar(fila(e, producto(e)), "GRAVADO", "0.0800", "INC", 0, "10800");
    }

    /** Fila 4: la regla de categoría gana al INC por defecto. */
    @Test
    void laReglaDeCategoriaGanaAlIncPorDefecto() {
        EmpresaDePrueba e = empresa(true, true);
        reglaDeCategoria(e, "IVA_19");

        esperar(fila(e, producto(e)), "GRAVADO", "0.1900", "IVA", 0, "11900");
    }

    /** Fila 5: el IVA de la categoría no se cobra si la empresa no es responsable de IVA, aunque tenga el INC. */
    @Test
    void laCategoriaConIvaDeUnaNoResponsableDeIvaNoCobra() {
        EmpresaDePrueba e = empresa(false, true);
        reglaDeCategoria(e, "IVA_19");

        esperar(fila(e, producto(e)), "NO_GRAVADO", "0", "IVA", 0, PRECIO);
    }

    /** Fila 6: la regla de producto EXCLUIDO gana al INC por defecto. */
    @Test
    void elProductoExcluidoGanaAlIncPorDefecto() {
        EmpresaDePrueba e = empresa(true, true);
        Integer p = producto(e);
        reglaDeProducto(e, p, "EXCLUIDO");

        esperar(fila(e, p), "EXCLUIDO", "0", "IVA", 0, PRECIO);
    }

    /**
     * Fila 7: con el INC apagado, una regla de INC no cuenta: la LATERAL la ignora y el producto cae en la
     * regla que sigue (la de categoría, después la general), como si la de INC no existiera. Así una regla
     * de INC creada con el interruptor apagado no le quita el IVA a nadie.
     */
    @Test
    void conElIncApagadoLaReglaDeProductoIncNoCuentaYRigeLaGeneral() {
        EmpresaDePrueba e = empresa(true, false);
        reglaGeneral(e, "IVA_19");
        Integer p = producto(e);
        reglaDeProducto(e, p, "INC_8");

        esperar(fila(e, p), "GRAVADO", "0.1900", "IVA", 0, "11900");
        assertEquals(idDeRegla(e, null, null), reglaGanadora(e, p), "gana la regla general, no la de INC");
    }

    /** Fila 7: responsable de IVA, solo la regla de producto INC_8 y el INC apagado: como si no hubiera regla. */
    @Test
    void conElIncApagadoLaUnicaReglaIncNoCuentaYQuedaSinConfigurar() {
        EmpresaDePrueba e = empresa(true, false);
        Integer p = producto(e);
        reglaDeProducto(e, p, "INC_8");

        esperar(fila(e, p), null, "0", "IVA", 1, PRECIO);
        assertNull(reglaGanadora(e, p), "ninguna regla gana");
    }

    /**
     * Fila 7: no responsable de IVA, solo la regla INC_8 y el INC apagado: NO_GRAVADO y 0 %, como antes. La
     * clase ya no es INC: ninguna regla gana, así que es la de «sin tipo», IVA.
     */
    @Test
    void conElIncApagadoLaReglaIncDeUnaNoResponsableNoCobra() {
        EmpresaDePrueba e = empresa(false, false);
        Integer p = producto(e);
        reglaDeProducto(e, p, "INC_8");

        esperar(fila(e, p), "NO_GRAVADO", "0", "IVA", 0, PRECIO);
        assertNull(reglaGanadora(e, p), "ninguna regla gana");
    }

    /**
     * La categoría con INC_8 y la general con IVA_19: con el INC apagado, la de categoría no cuenta y rige la
     * general (IVA 19 %); encendido, rige la de categoría (INC 8 %), con su regla_iva_id: no es la fila virtual.
     */
    @Test
    void laCategoriaConIncSoloRigeConElIncEncendido() {
        EmpresaDePrueba apagado = empresa(true, false);
        reglaGeneral(apagado, "IVA_19");
        reglaDeCategoria(apagado, "INC_8");
        Integer p1 = producto(apagado);
        esperar(fila(apagado, p1), "GRAVADO", "0.1900", "IVA", 0, "11900");
        assertEquals(idDeRegla(apagado, null, null), reglaGanadora(apagado, p1), "gana la regla general");

        EmpresaDePrueba encendido = empresa(true, true);
        reglaGeneral(encendido, "IVA_19");
        reglaDeCategoria(encendido, "INC_8");
        Integer p2 = producto(encendido);
        esperar(fila(encendido, p2), "GRAVADO", "0.0800", "INC", 0, "10800");
        assertEquals(idDeRegla(encendido, encendido.categoriaId, null), reglaGanadora(encendido, p2),
                "gana la regla de categoría");
    }

    /** Fila 8: con el INC encendido, la regla de producto INC_8 cobra el 8 %. */
    @Test
    void conElIncEncendidoLaReglaDeProductoIncCobraElOcho() {
        EmpresaDePrueba e = empresa(true, true);
        reglaGeneral(e, "IVA_19");
        Integer p = producto(e);
        reglaDeProducto(e, p, "INC_8");

        esperar(fila(e, p), "GRAVADO", "0.0800", "INC", 0, "10800");
        assertTrue(jdbc.sql("SELECT regla_iva_id FROM v_regla_iva WHERE empresa_id = :e AND producto_id = :p")
                .param("e", e.empresaId).param("p", p).query(Integer.class).optional().isPresent(),
                "la regla real del producto conserva su regla_iva_id");
    }

    /**
     * Fila 9: si la plataforma desactiva INC_8, el interruptor no tiene efecto (como si estuviera apagado).
     * Toca el catálogo de la plataforma, así que va en una transacción que se deshace.
     */
    @Test
    void conIncOchoInactivoElInterruptorNoTieneEfecto() {
        EmpresaDePrueba e = empresa(false, true);
        Integer p = producto(e);

        TransactionTemplate transaccion = new TransactionTemplate(transacciones);
        Fila leida = transaccion.execute(estado -> {
            estado.setRollbackOnly();
            jdbc.sql("UPDATE tipos_impuesto SET activo = FALSE WHERE codigo = 'INC_8'").update();
            return fila(e, p);
        });

        esperar(leida, "NO_GRAVADO", "0", "IVA", 0, PRECIO);
        assertEquals(Boolean.TRUE, jdbc.sql("SELECT activo FROM tipos_impuesto WHERE codigo = 'INC_8'")
                .query(Boolean.class).single(), "INC_8 vuelve a quedar activo");
    }

    /** Fila 10: responsable de IVA con INC y sin regla: INC 8 % y sin aviso de tributación sin configurar. */
    @Test
    void responsableDeIvaConIncYSinReglaCobraElOchoSinAviso() {
        EmpresaDePrueba e = empresa(true, true);

        esperar(fila(e, producto(e)), "GRAVADO", "0.0800", "INC", 0, "10800");
    }

    /** Fila 11: responsable de IVA sin INC y sin regla: como hoy, vacío, 0 % y con aviso. */
    @Test
    void responsableDeIvaSinIncYSinReglaQuedaComoHoy() {
        EmpresaDePrueba e = empresa(true, false);

        esperar(fila(e, producto(e)), null, "0", "IVA", 1, PRECIO);
    }

    // ------------------------------------------------------------ el esquema

    @Test
    void incOchoEstaSembradoConLosValoresDelDiseno() {
        var inc = jdbc.sql("""
                SELECT nombre, clase, tratamiento, tarifa, umbral_uvt, fundamento, activo, vigente_desde,
                       (SELECT vigente_desde FROM tipos_impuesto WHERE codigo = 'IVA_19')
                  FROM tipos_impuesto WHERE codigo = 'INC_8'
                """).query((rs, n) -> new Object[] {rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getBigDecimal(4), rs.getObject(5), rs.getString(6), rs.getBoolean(7), rs.getString(8),
                        rs.getString(9)})
                .single();
        assertEquals("Impuesto al consumo 8 %", inc[0]);
        assertEquals("INC", inc[1]);
        assertEquals("GRAVADO", inc[2]);
        assertEquals(0, new BigDecimal("0.0800").compareTo((BigDecimal) inc[3]));
        assertNull(inc[4], "sin umbral");
        assertEquals("Arts. 512-1 num. 3 y 512-9 E.T.", inc[5]);
        assertEquals(true, inc[6], "activo");
        assertEquals(inc[8], inc[7], "la misma vigencia que los tipos existentes");

        assertEquals(List.of(), jdbc.sql("""
                SELECT codigo FROM tipos_impuesto
                 WHERE codigo IN ('IVA_19','IVA_5','EXENTO','EXCLUIDO','NO_GRAVADO','EXCL_UMBRAL_PC','EXCL_UMBRAL_MOV')
                   AND clase <> 'IVA'
                """).query(String.class).list(), "los siete tipos existentes quedan en IVA");
        assertEquals("enum('IVA','INC')", columna("tipos_impuesto", "clase", "column_type"));
        assertEquals("IVA", columna("tipos_impuesto", "clase", "column_default"));
        assertEquals("NO", columna("tipos_impuesto", "clase", "is_nullable"));
    }

    @Test
    void lasColumnasNuevasTienenSuValorPorDefecto() {
        EmpresaDePrueba e = EmpresaDePrueba.crear("Impuesto al consumo", plataforma, jdbc, categorias, proveedores);
        empresas.add(e);
        jdbc.sql("DELETE FROM empresa_config WHERE empresa_id = :e").param("e", e.empresaId).update();
        plataforma.insertarConfiguracion(e.empresaId);

        assertEquals(Boolean.FALSE, jdbc.sql("SELECT responsable_inc FROM empresa_config WHERE empresa_id = :e")
                .param("e", e.empresaId).query(Boolean.class).single(), "el INC arranca apagado");
        assertEquals("NO", columna("empresa_config", "responsable_inc", "is_nullable"));
        for (String tabla : List.of("venta_items", "cotizacion_items")) {
            assertEquals("enum('IVA','INC')", columna(tabla, "clase_impuesto", "column_type"), tabla);
            assertEquals("IVA", columna(tabla, "clase_impuesto", "column_default"), tabla);
            assertEquals("NO", columna(tabla, "clase_impuesto", "is_nullable"), tabla);
        }
        for (String tabla : List.of("ventas", "cotizaciones")) {
            assertEquals("decimal(14,2)", columna(tabla, "inc", "column_type"), tabla);
            assertEquals("0.00", columna(tabla, "inc", "column_default"), tabla);
            assertEquals("NO", columna(tabla, "inc", "is_nullable"), tabla);
        }
    }

    @Test
    void lasVistasConservanSusColumnasYAgreganLasNuevasAlFinal() {
        assertEquals(List.of("producto_id", "empresa_id", "tipo_impuesto_id", "codigo_impuesto", "tratamiento",
                "umbral_uvt", "tarifa", "regla_iva_id", "responsable_iva", "clase_impuesto", "responsable_inc"),
                columnas("v_regla_iva"));
        assertEquals(List.of("producto_id", "empresa_id", "codigo", "sku", "nombre", "presentacion", "descripcion",
                "codigo_barras", "categoria_id", "categoria", "proveedor_id", "proveedor", "costo", "existencia",
                "existencia_minima", "estado_stock", "precio_contado", "precio_credito", "base_contado",
                "base_credito", "factor_contado", "factor_credito", "codigo_impuesto", "tratamiento_iva",
                "umbral_uvt", "umbral_pesos", "tributacion_sin_configurar", "tarifa_contado", "tarifa_credito",
                "total_contado", "total_credito", "cerca_umbral", "cerca_umbral_credito", "cruza_umbral_en_credito",
                "imagen_principal", "margen_contado", "margen_credito", "precio_fijo_contado", "precio_fijo_credito",
                "porcentaje_contado", "porcentaje_credito", "regla_propia_contado", "regla_propia_credito",
                "clase_impuesto"),
                columnas("v_precios_producto"));
    }

    // ------------------------------------------------------------ la cabecera de la venta y la cotización

    private Integer cliente(EmpresaDePrueba de) {
        return clientes.insertar(de.empresaId,
                new Cliente(null, "Cliente " + de.marca, TipoDocumento.CC, "9" + de.marca, null, null, null, "Cali", false),
                LocalDateTime.of(2026, 12, 1, 8, 0), "CAJA");
    }

    private Long turno(EmpresaDePrueba de) {
        KeyHolder llave = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO cierres_caja (empresa_id, usuario_id, apertura, base_efectivo)
                VALUES (:e, :u, '2026-12-14 08:00:00', 0)
                """).param("e", de.empresaId).param("u", de.usuarioId).update(llave);
        return llave.getKeyAs(Number.class).longValue();
    }

    /** La venta del caso numérico compartido: subtotal 20 000, descuento 2 000, impuestos 2 430. */
    private Long venta(EmpresaDePrueba de, Integer cliente, Long turno, String consecutivo) {
        KeyHolder llave = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, fecha, forma_pago,
                                    cierre_id, subtotal, descuento, iva)
                VALUES (:e, :consecutivo, :cliente, :usuario, '2026-12-14 09:00:00', 'CONTADO',
                        :turno, 20000, 2000, 2430)
                """)
                .param("e", de.empresaId).param("consecutivo", consecutivo).param("cliente", cliente)
                .param("usuario", de.usuarioId).param("turno", turno)
                .update(llave);
        return llave.getKeyAs(Number.class).longValue();
    }

    private static void violaLaRestriccion(String restriccion, Runnable accion, String mensaje) {
        DataAccessException error = assertThrows(DataAccessException.class, accion::run, mensaje);
        assertTrue(error.getMessage().contains(restriccion),
                mensaje + ": debía violar " + restriccion + " y fue " + error.getMessage());
    }

    @Test
    void elIncDeLaVentaNoPuedeSerNegativoNiMayorQueElImpuesto() {
        EmpresaDePrueba e = empresa(true, true);
        Long id = venta(e, cliente(e), turno(e), "V-INC-0001");
        String actualizar = "UPDATE ventas SET inc = :inc WHERE empresa_id = :e AND venta_id = :id";

        violaLaRestriccion("ck_ventas_inc", () -> jdbc.sql(actualizar).param("inc", new BigDecimal("2430.01"))
                .param("e", e.empresaId).param("id", id).update(), "el INC mayor que el impuesto de la venta");
        violaLaRestriccion("ck_ventas_inc", () -> jdbc.sql(actualizar).param("inc", new BigDecimal("-1"))
                .param("e", e.empresaId).param("id", id).update(), "el INC negativo");
        jdbc.sql(actualizar).param("inc", new BigDecimal("2430")).param("e", e.empresaId).param("id", id).update();
        jdbc.sql(actualizar).param("inc", new BigDecimal("720")).param("e", e.empresaId).param("id", id).update();
    }

    @Test
    void elIncDeLaCotizacionNoPuedeSerNegativoNiMayorQueElImpuesto() {
        EmpresaDePrueba e = empresa(true, true);
        KeyHolder llave = new GeneratedKeyHolder();
        jdbc.sql("""
                INSERT INTO cotizaciones (empresa_id, consecutivo, cliente_id, usuario_id, estado,
                                          fecha_emision, fecha_vencimiento, subtotal, descuento, iva)
                VALUES (:e, 'C-INC-0001', :cliente, :usuario, 'VIGENTE', '2026-12-14', '2026-12-19', 20000, 2000, 2430)
                """).param("e", e.empresaId).param("cliente", cliente(e)).param("usuario", e.usuarioId).update(llave);
        Long id = llave.getKeyAs(Number.class).longValue();
        String actualizar = "UPDATE cotizaciones SET inc = :inc WHERE empresa_id = :e AND cotizacion_id = :id";

        violaLaRestriccion("ck_cotizaciones_inc", () -> jdbc.sql(actualizar).param("inc", new BigDecimal("2430.01"))
                .param("e", e.empresaId).param("id", id).update(), "el INC mayor que el impuesto de la cotización");
        violaLaRestriccion("ck_cotizaciones_inc", () -> jdbc.sql(actualizar).param("inc", new BigDecimal("-1"))
                .param("e", e.empresaId).param("id", id).update(), "el INC negativo");
        jdbc.sql(actualizar).param("inc", new BigDecimal("720")).param("e", e.empresaId).param("id", id).update();
        assertEquals(0, new BigDecimal("20430").compareTo(jdbc.sql(
                        "SELECT total FROM cotizaciones WHERE empresa_id = :e AND cotizacion_id = :id")
                .param("e", e.empresaId).param("id", id).query(BigDecimal.class).single()),
                "el total de la cotización ya incluye el INC dentro de iva");
    }

    /**
     * `iva` de la cabecera es el impuesto de todas las líneas e `inc` es la parte INC: el total y el neto no
     * cambian de fórmula, y una venta sin INC (como todas las anteriores a la V57) queda en cero.
     */
    @Test
    void elTotalYElNetoDeLaVentaNoCambianDeFormula() {
        EmpresaDePrueba e = empresa(true, true);
        Long id = venta(e, cliente(e), turno(e), "V-INC-0002");
        String leer = "SELECT inc, total, neto_a_recibir FROM ventas WHERE empresa_id = :e AND venta_id = :id";

        var antes = jdbc.sql(leer).param("e", e.empresaId).param("id", id)
                .query((rs, n) -> List.of(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3))).single();
        assertEquals(0, BigDecimal.ZERO.compareTo(antes.get(0)), "una venta sin INC queda en cero");
        assertEquals(0, new BigDecimal("20430").compareTo(antes.get(1)), "total = subtotal - descuento + iva");
        assertEquals(0, new BigDecimal("20430").compareTo(antes.get(2)), "neto_a_recibir = total - retención");

        jdbc.sql("UPDATE ventas SET inc = 720 WHERE empresa_id = :e AND venta_id = :id")
                .param("e", e.empresaId).param("id", id).update();
        var despues = jdbc.sql(leer).param("e", e.empresaId).param("id", id)
                .query((rs, n) -> List.of(rs.getBigDecimal(1), rs.getBigDecimal(2), rs.getBigDecimal(3))).single();
        assertEquals(0, new BigDecimal("720").compareTo(despues.get(0)));
        assertEquals(0, new BigDecimal("20430").compareTo(despues.get(1)), "el INC ya está dentro de iva");
        assertEquals(0, new BigDecimal("20430").compareTo(despues.get(2)));

        for (String[] generada : new String[][] {{"ventas", "total"}, {"ventas", "neto_a_recibir"},
                {"cotizaciones", "total"}}) {
            String expresion = columna(generada[0], generada[1], "generation_expression");
            assertFalse(expresion == null || expresion.isBlank(), generada[0] + "." + generada[1] + " sigue generada");
            assertFalse(expresion.contains("`inc`"),
                    generada[0] + "." + generada[1] + " no depende de inc: " + expresion);
        }
    }
}

package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CruceDeUmbral;
import co.com.bspstore.sgip.api.dto.FilaDeCarga;
import co.com.bspstore.sgip.logica.CabeceraCarga;
import co.com.bspstore.sgip.logica.ProductoDePlantilla;
import co.com.bspstore.sgip.logica.ProductoDelCatalogo;
import co.com.bspstore.sgip.logica.ProveedorDePlantilla;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Las cargas de listas de precios (RF-24, RF-26, RF-27).
 *
 * Todas las consultas filtran por empresa, y las escrituras además
 * declaran la empresa en la fila. No es redundante: la V28 puso claves
 * compuestas en estas cuatro tablas justamente porque antes una carga
 * de un comercio podía apuntar al catálogo de otro y reescribirle los
 * costos. La columna repetida es lo que hace que el motor pueda
 * negarse, en vez de depender de que esta clase se acuerde.
 */
@Repository
public class RepositorioImportacion {

    private final JdbcClient jdbc;

    /**
     * Para el envío por lotes, que {@link JdbcClient} no ofrece.
     *
     * Es el mismo origen de datos y la misma transacción: `JdbcClient`
     * es una fachada sobre esto, de modo que no hay dos conexiones ni
     * dos transacciones en juego.
     */
    private final JdbcTemplate plantilla;

    public RepositorioImportacion(JdbcClient jdbc, JdbcTemplate plantilla) {
        this.jdbc = jdbc;
        this.plantilla = plantilla;
    }

    /** Si el proveedor existe y es de la empresa. */
    public boolean proveedorPropio(Integer empresaId, Integer proveedorId) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM proveedores
                         WHERE empresa_id = :empresa AND proveedor_id = :proveedor
                        """)
                .param("empresa", empresaId)
                .param("proveedor", proveedorId)
                .query(Integer.class)
                .single() > 0;
    }

    /**
     * El catálogo de la empresa indexado por cómo lo nombra el proveedor.
     *
     * Una sola consulta y no una por fila. Con el tope de veinte mil
     * filas que admite el RF-24, preguntar por cada una sería veinte mil
     * viajes a la base y el RF-27 pide cinco mil registros en menos de
     * un minuto.
     *
     * Se indexa por código y también por SKU porque el proveedor nombra
     * sus productos como quiere, y en este catálogo el SKU se copia del
     * código salvo que alguien lo cambie. Si los dos apuntan a productos
     * distintos manda el código: es el identificador que el RF-15 trata
     * como propio del comercio.
     */
    public Map<String, ProductoDelCatalogo> catalogoPorReferencia(Integer empresaId) {
        List<ProductoDelCatalogo> filas = jdbc.sql("""
                        SELECT producto_id, codigo, sku, costo, proveedor_id
                          FROM productos
                         WHERE empresa_id = :empresa AND activo = TRUE
                        """)
                .param("empresa", empresaId)
                .query(ProductoDelCatalogo.class)
                .list();

        Map<String, ProductoDelCatalogo> indice = new HashMap<>(filas.size() * 2);
        for (ProductoDelCatalogo p : filas) {
            if (p.sku() != null) {
                indice.putIfAbsent(normalizar(p.sku()), p);
            }
        }
        // El código se mete después y pisando: manda sobre el SKU.
        for (ProductoDelCatalogo p : filas) {
            indice.put(normalizar(p.codigo()), p);
        }
        return indice;
    }

    /**
     * El nombre y el NIT de un proveedor de esta empresa, para la plantilla de precios.
     *
     * Una consulta aparte y terminada antes de recorrer los productos: un resultado que se
     * está leyendo con cursor ocupa la conexión, y nada más puede pasar por ella mientras tanto.
     */
    public Optional<ProveedorDePlantilla> proveedorParaPlantilla(Integer empresaId, Integer proveedorId) {
        return jdbc.sql("""
                        SELECT razon_social AS nombre, nit
                          FROM proveedores
                         WHERE empresa_id = :empresa AND proveedor_id = :proveedor
                        """)
                .param("empresa", empresaId)
                .param("proveedor", proveedorId)
                .query(ProveedorDePlantilla.class)
                .optional();
    }

    /**
     * Entrega, de una en una y por código, las filas de la plantilla: los productos activos del
     * proveedor con su costo actual.
     *
     * Es un cursor y no una lista a propósito. Con el tope de veinte mil filas de una carga,
     * juntar el catálogo del proveedor para escribirlo después sería memoria que crece con el
     * volumen. El tamaño de lote de `Integer.MIN_VALUE` es la forma que tiene el conector de
     * MySQL de pedir el resultado fila a fila en vez de traerlo entero al cliente.
     */
    public void recorrerProductosActivosDelProveedor(Integer empresaId, Integer proveedorId,
                                                     Consumer<ProductoDePlantilla> alVer) {
        jdbc.sql("""
                        SELECT codigo, nombre, costo
                          FROM productos
                         WHERE empresa_id = :empresa AND proveedor_id = :proveedor AND activo = TRUE
                         ORDER BY codigo
                        """)
                .withFetchSize(Integer.MIN_VALUE)
                .param("empresa", empresaId)
                .param("proveedor", proveedorId)
                .query((RowCallbackHandler) fila -> alVer.accept(new ProductoDePlantilla(
                        fila.getString("codigo"), fila.getString("nombre"), fila.getBigDecimal("costo"))));
    }

    /** Cómo se cotejan las referencias: sin espacios y en mayúsculas. */
    public static String normalizar(String referencia) {
        return referencia == null ? "" : referencia.trim().toUpperCase(Locale.ROOT);
    }

    /** Inserta la cabecera de una carga de precios (origen ARCHIVO) con sus conteos y devuelve su identificador. */
    public Long insertarCarga(Integer empresaId, Integer proveedorId, Integer usuarioId,
                              String nombreArchivo, int leidos, int aceptados, int rechazados) {
        jdbc.sql("""
                        INSERT INTO cargas_precios
                               (empresa_id, proveedor_id, usuario_id, origen, nombre_archivo,
                                estado, registros_leidos, registros_aceptados,
                                registros_rechazados)
                        VALUES (:empresa, :proveedor, :usuario, 'ARCHIVO', :archivo,
                                'VALIDADA', :leidos, :aceptados, :rechazados)
                        """)
                .param("empresa", empresaId)
                .param("proveedor", proveedorId)
                .param("usuario", usuarioId)
                .param("archivo", nombreArchivo)
                .param("leidos", leidos)
                .param("aceptados", aceptados)
                .param("rechazados", rechazados)
                .update();
        return jdbc.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
    }

    /**
     * La sentencia de una fila de detalle.
     *
     * Es una constante y no un texto armado al vuelo a propósito. La
     * primera versión de esto construía un INSERT de quinientos
     * paréntesis con un StringBuilder, y `verificar_sql_del_backend.py`
     * la dejó en rojo con el motivo exacto: una sentencia que el
     * analizador no puede reconstruir es una sentencia que nadie mira.
     * Escrita así, el analizador la pasa por PREPARE como a las demás.
     */
    private static final String INSERTAR_DETALLE = """
            INSERT INTO detalle_carga_precios
                   (empresa_id, carga_id, numero_fila, producto_id,
                    referencia_origen, descripcion_origen, costo,
                    costo_anterior, aceptado, motivo_rechazo, motivo_codigo)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /**
     * Guarda el detalle en lotes.
     *
     * Una ida y vuelta por fila son veinte mil viajes a la base con el
     * tope del RF-24. `batchUpdate` manda el lote entero en una sola
     * ida, con la sentencia preparada una vez, que es lo que hace que
     * los cinco mil registros del RF-27 quepan en el minuto.
     */
    public void insertarDetalles(Integer empresaId, Long cargaId, List<FilaDeCarga> filas) {
        final int TAMANO_LOTE = 500;
        for (int desde = 0; desde < filas.size(); desde += TAMANO_LOTE) {
            List<FilaDeCarga> lote = filas.subList(
                    desde, Math.min(desde + TAMANO_LOTE, filas.size()));
            List<Object[]> valores = new ArrayList<>(lote.size());
            for (FilaDeCarga f : lote) {
                valores.add(new Object[]{
                        empresaId, cargaId, f.numeroFila(), f.productoId(),
                        f.referencia(), f.descripcion(), f.costo(),
                        f.costoAnterior(), f.aceptado(), f.motivoRechazo(),
                        f.motivoCodigo()});
            }
            plantilla.batchUpdate(INSERTAR_DETALLE, valores);
        }
    }

    /** La cabecera de una carga de la empresa con el nombre del proveedor; vacía si no existe o es de otra empresa. */
    public Optional<CabeceraCarga> buscarCarga(Integer empresaId, Long cargaId) {
        return jdbc.sql("""
                        SELECT c.carga_id, c.proveedor_id, p.razon_social AS proveedor,
                               c.nombre_archivo, c.estado, c.fecha, c.fecha_aplicacion,
                               c.registros_leidos   AS leidos,
                               c.registros_aceptados AS aceptados,
                               c.registros_rechazados AS rechazados
                          FROM cargas_precios c
                          JOIN proveedores p
                            ON p.empresa_id = c.empresa_id
                           AND p.proveedor_id = c.proveedor_id
                         WHERE c.empresa_id = :empresa AND c.carga_id = :carga
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .query(CabeceraCarga.class)
                .optional();
    }

    /**
     * Las filas registradas de una carga.
     *
     * Los rechazos van primero: son lo que hay que mirar, y en una lista
     * de veinte mil referencias la vista previa del RF-24 se queda corta
     * si se llena de filas correctas.
     */
    public List<FilaDeCarga> detallesDe(Integer empresaId, Long cargaId, int limite) {
        return jdbc.sql("""
                        SELECT numero_fila, producto_id, referencia_origen AS referencia,
                               descripcion_origen AS descripcion, costo, costo_anterior,
                               aceptado, motivo_rechazo, motivo_codigo
                          FROM detalle_carga_precios
                         WHERE empresa_id = :empresa AND carga_id = :carga
                         ORDER BY aceptado ASC, numero_fila ASC
                         LIMIT :limite
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .param("limite", limite)
                .query(FilaDeCarga.class)
                .list();
    }

    /** Las filas aceptadas de una carga (las que se aplicarán), en el orden del archivo. */
    public List<FilaDeCarga> aceptadosDe(Integer empresaId, Long cargaId) {
        return jdbc.sql("""
                        SELECT numero_fila, producto_id, referencia_origen AS referencia,
                               descripcion_origen AS descripcion, costo, costo_anterior,
                               aceptado, motivo_rechazo, motivo_codigo
                          FROM detalle_carga_precios
                         WHERE empresa_id = :empresa AND carga_id = :carga
                           AND aceptado = TRUE
                         ORDER BY numero_fila ASC
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .query(FilaDeCarga.class)
                .list();
    }

    // ------------------------------------------------------------ aplicar

    /**
     * La cabecera de la carga, leída con bloqueo, para aplicarla.
     *
     * Es lo primero que bloquea {@code ServicioImportacion.aplicar}: carga, luego
     * productos, luego histórico. Dos aplicaciones de la misma carga leen las dos
     * «validada» si la lectura no bloquea; con el bloqueo la segunda espera a que la
     * primera confirme y, al volver a comprobar el estado ya con la carga bloqueada,
     * ve «aplicada». {@code FOR UPDATE OF c} bloquea solo la fila de la carga y no la
     * del proveedor. Acotada por empresa.
     */
    public Optional<CabeceraCarga> bloquearCarga(Integer empresaId, Long cargaId) {
        return jdbc.sql("""
                        SELECT c.carga_id, c.proveedor_id, p.razon_social AS proveedor,
                               c.nombre_archivo, c.estado, c.fecha, c.fecha_aplicacion,
                               c.registros_leidos   AS leidos,
                               c.registros_aceptados AS aceptados,
                               c.registros_rechazados AS rechazados
                          FROM cargas_precios c
                          JOIN proveedores p
                            ON p.empresa_id = c.empresa_id
                           AND p.proveedor_id = c.proveedor_id
                         WHERE c.empresa_id = :empresa AND c.carga_id = :carga
                           FOR UPDATE OF c
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .query(CabeceraCarga.class)
                .optional();
    }

    /** Cuántos identificadores se bloquean por sentencia: un tope razonable para el IN. */
    private static final int PRODUCTOS_POR_BLOQUEO = 1_000;

    /**
     * Bloquea las filas de {@code productos} que la carga va a cambiar, antes de tocar
     * {@code historico_costos}.
     *
     * Orden de bloqueos: carga, productos y luego historico_costos, en la importación y
     * en la edición de un producto ({@code ServicioProducto.actualizar}). Escribir en
     * {@code historico_costos} toma bloqueos (el compartido de la clave foránea sobre el
     * producto y los de hueco de sus DELETE y UPDATE) y el UPDATE de {@code productos} pide
     * después el exclusivo: dos escritores que lleguen por caminos distintos se esperarían
     * entre sí. Con el producto bloqueado primero, el que llega segundo espera antes de
     * tocar nada.
     *
     * Dos pasos y no un JOIN. Un {@code SELECT ... JOIN ... ORDER BY ... FOR UPDATE}
     * no fija el orden en que se bloquean las filas: InnoDB las bloquea según las recorre,
     * y con un {@code filesort} las recorre en el orden del índice del detalle, que es el
     * orden de las filas del archivo. Dos cargas con los mismos productos en distinto
     * orden se interbloquearían. Aquí se leen sin bloquear los identificadores aceptados,
     * se ordenan, y se bloquean con una sola tabla y un rango por la clave
     * ({@code WHERE producto_id IN (...) AND empresa_id = ? ORDER BY producto_id} con la clave primaria forzada), de modo
     * que el orden de bloqueo es el del índice, el mismo para todas las cargas; si hay
     * más de {@value #PRODUCTOS_POR_BLOQUEO}, en tandas consecutivas de ese orden. No
     * hace consulta si no hay nada que bloquear. Acotado por empresa como toda consulta.
     */
    public List<Integer> bloquearProductosDeLaCarga(Integer empresaId, Long cargaId) {
        List<Integer> ids = jdbc.sql("""
                        SELECT producto_id
                          FROM detalle_carga_precios
                         WHERE empresa_id = :empresa AND carga_id = :carga
                           AND aceptado = TRUE
                         ORDER BY producto_id
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .query(Integer.class)
                .list();
        List<Integer> bloqueados = new ArrayList<>(ids.size());
        for (int desde = 0; desde < ids.size(); desde += PRODUCTOS_POR_BLOQUEO) {
            List<Integer> tanda = ids.subList(desde, Math.min(desde + PRODUCTOS_POR_BLOQUEO, ids.size()));
            bloqueados.addAll(jdbc.sql(SQL_BLOQUEAR_PRODUCTOS)
                    .param("empresa", empresaId)
                    .param("ids", tanda)
                    .query(Integer.class)
                    .list());
        }
        return bloqueados;
    }

    /**
     * {@code FORCE INDEX (PRIMARY)}: con una tabla pequeña o una lista corta el
     * optimizador elige a veces otro índice (el de la categoría, por ejemplo) y ordena
     * después; las filas se bloquearían en el orden de ese índice y no en el de la
     * clave primaria, y dos cargas con planes distintos podrían tomarlas en órdenes
     * distintos. Forzada la clave primaria, el rango se recorre por producto_id, sin
     * ordenar. El filtro por empresa se mantiene por si un identificador no fuera de la
     * empresa: esa fila no cumple la condición.
     */
    static final String SQL_BLOQUEAR_PRODUCTOS = """
            SELECT producto_id
              FROM productos FORCE INDEX (PRIMARY)
             WHERE producto_id IN (:ids) AND empresa_id = :empresa
             ORDER BY producto_id
               FOR UPDATE
            """;

    /**
     * Cierra ayer el periodo de costo que venía rigiendo (RF-28).
     *
     * «Hoy» es el que pasa quien llama, tomado del reloj de la aplicación
     * ({@code Hoy.de}) y no el {@code CURDATE()} del motor, en esta sentencia y en
     * las dos siguientes (M5). Una edición de costo escribe el mismo histórico
     * con el mismo día ({@link RepositorioCostos}).
     *
     * Solo los que empezaron antes de hoy. Un periodo abierto hoy mismo
     * no se puede cerrar ayer: `ck_historico_rango` exige que el fin no
     * sea anterior al comienzo, y además no significaría nada.
     */
    public int cerrarCostoVigente(Integer empresaId, Long cargaId, LocalDate hoy) {
        return jdbc.sql("""
                        UPDATE historico_costos h
                          JOIN detalle_carga_precios d
                            ON d.empresa_id = h.empresa_id
                           AND d.producto_id = h.producto_id
                           SET h.vigente_hasta = :ayer
                         WHERE d.empresa_id = :empresa AND d.carga_id = :carga
                           AND d.aceptado = TRUE
                           AND h.vigente_hasta IS NULL
                           AND h.vigente_desde < :hoy
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .param("hoy", hoy)
                .param("ayer", hoy.minusDays(1))
                .update();
    }

    /**
     * Retira el periodo que empezó hoy, si lo hay.
     *
     * Dos listas del mismo proveedor aplicadas el mismo día chocarían
     * contra `uq_historico_vigencia`, que es única por producto y fecha
     * de comienzo. La segunda sustituye a la primera, que es lo que
     * significa: el costo que rige hoy es el último que se aplicó hoy.
     *
     * Se hace así y no con ON DUPLICATE KEY porque esa forma, sobre un
     * INSERT ... SELECT, obliga a nombrar la tabla de origen dentro de
     * la cláusula de actualización, y eso está mal documentado y cambia
     * entre versiones de MySQL. Esto se entiende leyéndolo y funciona
     * igual en todas.
     */
    public int retirarCostoDeHoy(Integer empresaId, Long cargaId, LocalDate hoy) {
        return jdbc.sql("""
                        DELETE h FROM historico_costos h
                          JOIN detalle_carga_precios d
                            ON d.empresa_id = h.empresa_id
                           AND d.producto_id = h.producto_id
                         WHERE d.empresa_id = :empresa AND d.carga_id = :carga
                           AND d.aceptado = TRUE
                           AND h.vigente_desde = :hoy
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .param("hoy", hoy)
                .update();
    }

    /** Abre el periodo que empieza hoy con el costo de la carga. */
    public int abrirCostoDeHoy(Integer empresaId, Long cargaId, LocalDate hoy) {
        return jdbc.sql("""
                        INSERT INTO historico_costos
                               (empresa_id, producto_id, costo, vigente_desde, carga_id)
                        SELECT d.empresa_id, d.producto_id, d.costo, :hoy, d.carga_id
                          FROM detalle_carga_precios d
                         WHERE d.empresa_id = :empresa AND d.carga_id = :carga
                           AND d.aceptado = TRUE
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .param("hoy", hoy)
                .update();
    }

    /**
     * Aplica los costos aceptados de la carga (RF-27).
     *
     * Una sola sentencia para toda la lista, no una por fila. Con cinco
     * mil registros, cinco mil idas y vueltas no caben en el minuto que
     * el requisito concede, y además cada una sería una oportunidad de
     * quedarse a medias: así el motor aplica todo o nada dentro de la
     * transacción.
     *
     * Apaga {@code costo_provisional}: el costo de una lista de precios es el real, y el producto
     * que nació dentro de una venta con costo 1,00 deja de estar marcado (RF-42).
     *
     * Suma uno a {@code version} porque esta sentencia cambia el costo por
     * fuera de JPA. Es lo que permite que una edición abierta antes de aplicar la
     * carga se rechace: el formulario devuelve la versión que traía al abrirse
     * y {@code ServicioProducto.actualizar} la compara con la de ahora (I1). La
     * versión sola no bastaba, porque {@code @Version} solo protege los
     * milisegundos entre la lectura y la escritura de una misma transacción.
     *
     * El enlace va por empresa y producto, que es la pareja que la V28
     * convirtió en clave: una carga no puede alcanzar el catálogo de
     * otro comercio ni aunque esta consulta se escribiera mal.
     */
    public int aplicarCostos(Integer empresaId, Long cargaId) {
        return jdbc.sql("""
                        UPDATE productos p
                          JOIN detalle_carga_precios d
                            ON d.empresa_id = p.empresa_id
                           AND d.producto_id = p.producto_id
                           SET p.costo = d.costo,
                               p.costo_provisional = FALSE,
                               p.version = p.version + 1
                         WHERE d.empresa_id = :empresa AND d.carga_id = :carga
                           AND d.aceptado = TRUE
                        """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .update();
    }

    /** Pasa la carga a APLICADA y anota la fecha de aplicación. */
    public void marcarAplicada(Integer empresaId, Long cargaId) {
        jdbc.sql("""
                 UPDATE cargas_precios
                    SET estado = 'APLICADA', fecha_aplicacion = NOW()
                  WHERE empresa_id = :empresa AND carga_id = :carga
                 """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .update();
    }

    /**
     * El precio que daría cada referencia con el costo que trae la
     * carga, usando su propia regla vigente.
     *
     * La fórmula no se escribe aquí: se toma de
     * {@link RepositorioPrecios#PRECIO}, que es la misma que usa la
     * simulación del RF-35. El ADR-0021 dejó encargado reutilizarla
     * cuando existiera este módulo, y literalmente no se podía —aquella
     * simula una regla nueva sobre el costo actual, y esta un costo
     * nuevo sobre la regla actual— de modo que lo que se comparte es la
     * fórmula, que es lo que se habría duplicado por tercera vez.
     *
     * Un precio fijo se conserva al aplicar la lista (ADR-0025): lo que cambia
     * es su margen. Su factor es nulo, de modo que sin el COALESCE el precio
     * de después saldría vacío y la comparación contra el umbral no lo vería.
     * Un producto con porcentaje propio sí cambia de precio, por la misma
     * fórmula que cualquier otro.
     */
    private static final String PRECIO_CON_COSTO_NUEVO = """
            COALESCE(v.precio_fijo_contado, %1$s)""".formatted(
            RepositorioPrecios.PRECIO.formatted(
                    "d.costo", "v.factor_contado", "v.base_contado"));

    /**
     * Qué referencias de la carga cambiarían de tratamiento tributario
     * al aplicarla (RF-35 sobre RF-27).
     *
     * Aplicar una lista sube o baja costos, y el umbral del artículo 424
     * se mide contra el precio de venta: un costo que sube lo justo
     * convierte una referencia excluida en gravada, y el cliente ve un
     * 19 % que ayer no estaba. El requisito pide avisar antes de
     * aplicar, y aquí «antes» es posible porque validar y aplicar son
     * dos pasos.
     *
     * Solo miran al umbral las referencias cuyo tratamiento lo usa; para
     * las demás `umbral_pesos` es nulo, la comparación da nulo y la fila
     * no entra. Sin cruces, lista vacía.
     */
    public List<CruceDeUmbral> cruzarianAlAplicar(Integer empresaId, Long cargaId) {
        return jdbc.sql("""
                        SELECT v.producto_id, v.codigo, v.nombre, v.costo,
                               v.precio_contado                        AS precio_antes,
                               %1$s                                    AS precio_despues,
                               v.umbral_pesos                          AS umbral,
                               CASE WHEN v.tarifa_contado > 0
                                    THEN 'GRAVADO' ELSE 'EXCLUIDO' END AS tratamiento_antes,
                               CASE WHEN %1$s > v.umbral_pesos
                                    THEN 'GRAVADO' ELSE 'EXCLUIDO' END AS tratamiento_despues
                          FROM detalle_carga_precios d
                          JOIN v_precios_producto v
                            ON v.empresa_id = d.empresa_id
                           AND v.producto_id = d.producto_id
                         WHERE d.empresa_id = :empresa AND d.carga_id = :carga
                           AND v.empresa_id = :empresa
                           AND d.aceptado = TRUE
                           AND v.tratamiento_iva = 'EXCLUIDO_HASTA_UMBRAL'
                           AND (v.tarifa_contado > 0) <> (%1$s > v.umbral_pesos)
                         ORDER BY v.codigo
                        """.formatted(PRECIO_CON_COSTO_NUEVO))
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .query(CruceDeUmbral.class)
                .list();
    }

    /**
     * Marca la carga como descartada sin tocar su detalle.
     *
     * `fecha_aplicacion` se queda nula, que es coherente con
     * `ck_cargas_aplicacion`: esa restricción solo exige la fecha cuando
     * el estado es APLICADA.
     *
     * Solo cambia una carga validada, y devuelve cuántas filas cambió: una carga que ya
     * se aplicó no puede pasar a rechazada ni aunque quien llame no haya comprobado el
     * estado con la cabecera bloqueada.
     */
    public int marcarRechazada(Integer empresaId, Long cargaId) {
        return jdbc.sql("""
                 UPDATE cargas_precios
                    SET estado = 'RECHAZADA'
                  WHERE empresa_id = :empresa AND carga_id = :carga
                    AND estado = 'VALIDADA'
                 """)
                .param("empresa", empresaId)
                .param("carga", cargaId)
                .update();
    }

    /** El costo vigente de un producto de la empresa. */
    public BigDecimal costoActual(Integer empresaId, Integer productoId) {
        return jdbc.sql("""
                        SELECT costo FROM productos
                         WHERE empresa_id = :empresa AND producto_id = :producto
                        """)
                .param("empresa", empresaId)
                .param("producto", productoId)
                .query(BigDecimal.class)
                .single();
    }
}

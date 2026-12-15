package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.ProductoEnCatalogo;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Lectura del catálogo contra la vista v_precios_producto.
 *
 * No es una entidad JPA a propósito. La vista no es un agregado que se
 * guarde: es el resultado de cruzar el producto con la regla de margen y
 * la regla de impuesto vigentes, y mapearla como entidad obligaría a
 * declarar como columnas cosas que el motor calcula en cada consulta.
 * Además, la aplicación arranca con ddl-auto en validate, y mapear una
 * vista como tabla invita a que la validación se queje de tipos que
 * nadie va a escribir nunca.
 *
 * Todas las consultas filtran por empresa. La vista expone empresa_id
 * justamente para que ese filtro exista en un solo sitio (RN-16).
 */
@Repository
public class ConsultaCatalogo {

    /**
     * El identificador de la imagen principal, no su ruta.
     *
     * Va aquí y no en la vista porque es lo único que el catálogo
     * necesita para armar una dirección que no mienta: antes pedía «la
     * imagen principal del producto 6», que nombra un papel y no un
     * archivo, y una dirección así devuelve cosas distintas en momentos
     * distintos. Con el identificador la dirección cambia cuando cambia
     * la principal.
     *
     * La subconsulta repite el filtro de empresa a propósito, como la de
     * código de barras más abajo: así ninguna de las dos mitades depende
     * de que la otra acote bien. La vista traía una subconsulta parecida
     * para imagen_principal que no lo repetía; la migración V15 la
     * corrigió, y verificar_aislamiento.sh comprueba en cada entrega que
     * siga acotando.
     */
    private static final String IMAGEN_PRINCIPAL = """
            (SELECT i.imagen_id FROM producto_imagenes i
              WHERE i.empresa_id = v.empresa_id
                AND i.producto_id = v.producto_id
                AND i.principal = TRUE)
            """;

    /**
     * La versión del producto, para que la edición pueda detectar datos viejos
     * (I1). Está en `productos` y no en la vista, y rehacer `v_precios_producto`
     * para sumarla tocaría un plan que `EscalaDeReglasPropiasTest` vigila. Es una
     * subconsulta por clave primaria, de una fila por cada fila que se devuelve,
     * y repite el filtro de empresa por la misma razón que la de arriba.
     */
    private static final String VERSION = """
            (SELECT p.version FROM productos p
              WHERE p.empresa_id = v.empresa_id
                AND p.producto_id = v.producto_id)
            """;

    /**
     * Si el costo del producto es el provisional con que nació dentro de una venta (RF-42). Está en
     * `productos` y no en la vista, por la misma razón que la versión: rehacer `v_precios_producto`
     * tocaría un plan que `EscalaDeReglasPropiasTest` vigila. Subconsulta por clave primaria, con el
     * filtro de empresa repetido. La caja y quien vende no lo reciben: solo el administrador.
     */
    private static final String COSTO_PROVISIONAL = """
            (SELECT p.costo_provisional FROM productos p
              WHERE p.empresa_id = v.empresa_id
                AND p.producto_id = v.producto_id)
            """;

    private static final String COLUMNAS = """
            producto_id, codigo, sku, nombre, presentacion,
            descripcion, codigo_barras,
            categoria_id, categoria, proveedor_id, proveedor,
            costo, existencia, existencia_minima, estado_stock,
            precio_contado, precio_credito, tratamiento_iva, tarifa_contado,
            total_contado, total_credito, base_contado, base_credito,
            tributacion_sin_configurar, cerca_umbral, cerca_umbral_credito,
            cruza_umbral_en_credito,
            %1$s AS imagen_principal_id,
            %1$s IS NOT NULL AS tiene_imagen,
            margen_contado, margen_credito,
            precio_fijo_contado, precio_fijo_credito,
            porcentaje_contado, porcentaje_credito,
            %2$s AS version,
            %3$s AS costo_provisional,
            clase_impuesto
            """.formatted(IMAGEN_PRINCIPAL, VERSION, COSTO_PROVISIONAL);

    private final JdbcClient jdbc;

    public ConsultaCatalogo(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Los cuatro filtros opcionales del catálogo (RF-16), tal como los comparten la lista corta, la página y el
     * total: así los tres cuentan siempre lo mismo.
     *
     * Cada uno se anula a sí mismo cuando llega nulo, con el patrón «:x IS NULL OR …». Eso deja una sola sentencia
     * en lugar de una por combinación, y una sentencia que el motor puede preparar una vez.
     *
     * Los identificadores se comparan contra columnas de `productos`, que la vista expone con el mismo nombre.
     * Filtrar por el nombre de la categoría habría obligado a comparar cadenas, que se rompe con un acento o con un
     * cambio de nombre.
     */
    private static final String FILTROS = """
            WHERE empresa_id = :empresa
              AND (:patron IS NULL
                   OR nombre LIKE :patron
                   OR codigo LIKE :patron
                   OR sku    LIKE :patron)
              AND (:categoria IS NULL OR categoria_id = :categoria)
              AND (:proveedor IS NULL OR proveedor_id = :proveedor)
              AND (:estado    IS NULL OR estado_stock = :estado)
            """;

    /**
     * Los mismos filtros leídos de `productos` y no de la vista, para la página y el total: la vista solo muestra
     * productos activos, de modo que se añade {@code activo = 1}. Los joins de la vista con `categorias` y
     * `proveedores` no descartan nada: las claves foráneas compuestas de la V11 (empresa y categoría, empresa y
     * proveedor) garantizan que existen. Si alguna vez dejaran de hacerlo, la página y el total diferirían de la
     * lista corta; {@code CatalogoPaginadoConBaseTest} compara los tres.
     */
    private static final String FILTROS_SOBRE_PRODUCTOS = FILTROS + "  AND activo = 1 ";

    /**
     * La página del catálogo, a la vista de las pruebas: el {@code EXPLAIN} de rendimiento examina esta misma
     * sentencia y no una copia que pudiera dejar de parecérsele.
     *
     * Ordena y corta primero sobre `productos`, por el índice (empresa_id, nombre, producto_id) de la V54, y solo
     * después se une a la vista de precios para esas veinticinco filas. Ordenar sobre la vista dejaba al motor
     * elegir por dónde entrar (entraba por `categorias`) y calcular el precio de todos los productos de la empresa
     * antes de cortar. La columna de la subconsulta no se llama {@code producto_id} para no chocar con la de la
     * vista en la lista de columnas.
     *
     * El desempate por {@code producto_id} no es decoración: con nombres iguales el motor puede devolver las filas
     * empatadas en otro orden en cada consulta, y un producto se repetiría en una página y faltaría en la
     * siguiente.
     */
    static final String SQL_PAGINA = """
            SELECT %s FROM (
                SELECT pg.producto_id AS id_de_la_pagina FROM productos pg
                %s ORDER BY nombre, producto_id
                 LIMIT :tamano OFFSET :desde
            ) AS pagina
            JOIN v_precios_producto v ON v.producto_id = pagina.id_de_la_pagina
             AND v.empresa_id = :empresa
            ORDER BY v.nombre, v.producto_id
            """.formatted(COLUMNAS, FILTROS_SOBRE_PRODUCTOS);

    /**
     * La lista inicial de la caja, a la vista de las pruebas: el {@code EXPLAIN} la examina tal cual.
     *
     * Es el patrón de {@link #SQL_PAGINA}: elige primero los candidatos en `productos`, por el índice
     * (empresa_id, nombre, producto_id) de la V54, y solo después los une a la vista de precios, que es lo único
     * que sabe si un producto es vendible. Ordenar y cortar sobre la vista calcularía el precio de todos los
     * productos de la empresa cada vez que se abre la caja. {@code :candidatos} es un margen sobre lo que se
     * pide (véase {@link #MARGEN_DE_CANDIDATOS}), porque algunos candidatos pueden no tener precio y no entrar.
     * Los criterios de «vendible» son los de {@link #listarVendibles}.
     */
    static final String SQL_LISTA_INICIAL = """
            SELECT %s FROM (
                SELECT pg.producto_id AS id_de_la_pagina FROM productos pg
                 WHERE pg.empresa_id = :empresa AND pg.activo = 1
                 ORDER BY pg.nombre, pg.producto_id
                 LIMIT :candidatos
            ) AS pagina
            JOIN v_precios_producto v ON v.producto_id = pagina.id_de_la_pagina
             AND v.empresa_id = :empresa
            WHERE v.precio_contado >= 0.5
              AND v.precio_contado < 999999999999.5
            ORDER BY v.nombre, v.producto_id
             LIMIT :limite
            """.formatted(COLUMNAS);

    /** Cuántas veces lo pedido se toma como candidatos en {@link #SQL_LISTA_INICIAL}: 48 para los 12 de la caja. */
    static final int MARGEN_DE_CANDIDATOS = 4;

    /** La lista inicial recorriendo la vista entera: la salida de {@link #listarVendibles} cuando el margen no alcanza. */
    private static final String SQL_VENDIBLES_COMPLETA = """
            SELECT %s FROM v_precios_producto v
             WHERE empresa_id = :empresa
               AND precio_contado >= 0.5
               AND precio_contado < 999999999999.5
             ORDER BY nombre, producto_id
             LIMIT :limite
            """.formatted(COLUMNAS);

    private static final String SQL_CONTAR = """
            SELECT COUNT(*) FROM productos
            %s""".formatted(FILTROS_SOBRE_PRODUCTOS);

    /**
     * El catálogo con sus filtros (RF-16), en una sola sentencia y en el mismo orden que la página: nombre y, a
     * igual nombre, identificador.
     */
    public List<ProductoEnCatalogo> listar(Integer empresaId, String busqueda,
                                           Integer categoriaId, Integer proveedorId,
                                           String estadoStock, int limite) {
        return jdbc.sql("""
                        SELECT %s FROM v_precios_producto v
                        %s ORDER BY nombre, producto_id
                         LIMIT :limite
                        """.formatted(COLUMNAS, FILTROS))
                .param("empresa", empresaId)
                .param("patron", patronDe(busqueda))
                .param("categoria", categoriaId)
                .param("proveedor", proveedorId)
                .param("estado", estadoStock)
                .param("limite", limite)
                .query(ProductoEnCatalogo.class)
                .list();
    }

    /**
     * La lista inicial de la caja, sin texto que buscar: los primeros productos vendibles de la empresa, por nombre
     * y, a igual nombre, identificador. «Vendible» es lo mismo que decide {@code ServicioCajaProductos}: el precio
     * de contado, redondeado a pesos, es mayor que cero y cabe en una venta (hasta 12 cifras enteras). Redondear a
     * pesos con medios hacia arriba equivale a pedir al menos 0,5 y menos de 999999999999,5; sin precio (nulo) la
     * comparación falla y el producto no entra. La vista solo muestra productos activos.
     *
     * Se abre cada vez que se entra a la caja, así que lo normal cuesta una sola sentencia, {@link
     * #SQL_LISTA_INICIAL}: toma por el índice de `productos` los primeros {@value #MARGEN_DE_CANDIDATOS} veces lo
     * pedido por nombre y de ellos deja los vendibles. Si de ese margen salen menos de los pedidos (muchos
     * productos sin precio al principio del orden alfabético, o un catálogo corto) se repite con la consulta
     * completa sobre la vista, que sí recorre todo el catálogo pero solo en ese caso raro, y garantiza que salgan
     * los pedidos si existen. Un catálogo corto paga esa segunda sentencia, que es barata por ser corto.
     */
    public List<ProductoEnCatalogo> listarVendibles(Integer empresaId, int limite) {
        List<ProductoEnCatalogo> rapida = jdbc.sql(SQL_LISTA_INICIAL)
                .param("empresa", empresaId)
                .param("candidatos", limite * MARGEN_DE_CANDIDATOS)
                .param("limite", limite)
                .query(ProductoEnCatalogo.class)
                .list();
        if (rapida.size() >= limite) {
            return rapida;
        }
        return jdbc.sql(SQL_VENDIBLES_COMPLETA)
                .param("empresa", empresaId)
                .param("limite", limite)
                .query(ProductoEnCatalogo.class)
                .list();
    }

    /**
     * Una página del catálogo con los mismos filtros que {@link #listar}: {@code desde} filas saltadas y a lo sumo
     * {@code tamano} devueltas. Pasada la última fila no devuelve nada; no es un error.
     */
    public List<ProductoEnCatalogo> pagina(Integer empresaId, String busqueda, Integer categoriaId,
                                           Integer proveedorId, String estadoStock, long desde, int tamano) {
        return jdbc.sql(SQL_PAGINA)
                .param("empresa", empresaId)
                .param("patron", patronDe(busqueda))
                .param("categoria", categoriaId)
                .param("proveedor", proveedorId)
                .param("estado", estadoStock)
                .param("desde", desde)
                .param("tamano", tamano)
                .query(ProductoEnCatalogo.class)
                .list();
    }

    /** Cuántos productos cumplen los filtros, sin importar la página. */
    public long contar(Integer empresaId, String busqueda, Integer categoriaId, Integer proveedorId,
                       String estadoStock) {
        return jdbc.sql(SQL_CONTAR)
                .param("empresa", empresaId)
                .param("patron", patronDe(busqueda))
                .param("categoria", categoriaId)
                .param("proveedor", proveedorId)
                .param("estado", estadoStock)
                .query(Long.class)
                .single();
    }

    /**
     * El comodín se arma aquí y se pasa como parámetro, no se concatena dentro de la sentencia: el texto lo escribe
     * quien usa la pantalla.
     */
    private static String patronDe(String busqueda) {
        return (busqueda == null || busqueda.isBlank()) ? null : "%" + busqueda.trim() + "%";
    }

    /**
     * Un producto de la empresa con sus precios, leído de la vista; vacío si no existe, está inactivo o es de otra
     * empresa.
     */
    public Optional<ProductoEnCatalogo> buscar(Integer empresaId, Integer productoId) {
        return jdbc.sql("""
                        SELECT %s FROM v_precios_producto v
                         WHERE empresa_id = :empresa AND producto_id = :producto
                        """.formatted(COLUMNAS))
                .param("empresa", empresaId)
                .param("producto", productoId)
                .query(ProductoEnCatalogo.class)
                .optional();
    }

    /** Lo que la pantalla P-10 necesita tras leer un código de barras. */
    public Optional<ProductoEnCatalogo> porCodigoBarras(Integer empresaId, String codigoBarras) {
        // Esta consulta localizaba el producto con una subconsulta contra
        // `productos`, porque cuando se escribió la vista no exponía
        // codigo_barras. La V17 se lo añadió y el rodeo quedó sin motivo,
        // pero el comentario siguió afirmando lo contrario. Comprobado
        // sobre MySQL 8: las dos formas devuelven la misma fila. Queda la
        // directa, que no obliga a verificar que las dos mitades acoten
        // igual por empresa.
        return jdbc.sql("""
                        SELECT %s FROM v_precios_producto v
                         WHERE empresa_id = :empresa
                           AND codigo_barras = :barras
                        """.formatted(COLUMNAS))
                .param("empresa", empresaId)
                .param("barras", codigoBarras)
                .query(ProductoEnCatalogo.class)
                .optional();
    }

    /**
     * El producto de la empresa con ese código interno, para la caja. Va por la vista y con el
     * filtro de empresa, igual que {@link #porCodigoBarras}: la vista solo muestra productos
     * activos, y {@code (empresa_id, codigo)} es único (V10), así que hay a lo sumo una fila.
     * La comparación usa la intercalación de la columna, que no distingue mayúsculas: lo que se
     * teclea en el mostrador no tiene que coincidir con cómo se guardó.
     */
    public Optional<ProductoEnCatalogo> porCodigo(Integer empresaId, String codigo) {
        return jdbc.sql("""
                        SELECT %s FROM v_precios_producto v
                         WHERE empresa_id = :empresa
                           AND codigo = :codigo
                        """.formatted(COLUMNAS))
                .param("empresa", empresaId)
                .param("codigo", codigo)
                .query(ProductoEnCatalogo.class)
                .optional();
    }
}

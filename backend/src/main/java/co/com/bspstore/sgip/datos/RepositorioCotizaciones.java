package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CotizacionEnLista;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Las cotizaciones (RF-37) en la base. Toda consulta lleva la empresa: una cotización de otra empresa no existe
 * para quien pregunta.
 *
 * {@code VENCIDA} nunca se escribe: la lectura la calcula con el día que recibe ({@code hoy}, el de Bogotá según
 * el reloj de la aplicación, no el {@code CURDATE()} del motor): una cotización {@code VIGENTE} con la fecha de
 * vencimiento anterior a ese día se lee como {@code VENCIDA}.
 *
 * Las líneas guardan {@code subtotal} y {@code valor_iva} calculados por {@code CalculoDeVenta}, los mismos de la
 * venta en que se convierta (V50).
 */
@Repository
public class RepositorioCotizaciones {

    private final JdbcClient jdbc;
    private final JdbcTemplate plantilla;

    public RepositorioCotizaciones(JdbcClient jdbc, JdbcTemplate plantilla) {
        this.jdbc = jdbc;
        this.plantilla = plantilla;
    }

    /**
     * La cabecera por guardar. Se guarda siempre {@code VIGENTE}, sin descuento ni envío. {@code iva} es todo el
     * impuesto de las líneas e {@code inc} la parte que es impuesto al consumo.
     */
    public record NuevaCotizacion(Integer empresaId, String consecutivo, Integer clienteId, Integer usuarioId,
                                  LocalDate fechaEmision, LocalDate fechaVencimiento, int vigenciaDias,
                                  BigDecimal subtotal, BigDecimal iva, BigDecimal inc, String observaciones) {}

    /** Una línea por guardar, con lo congelado (precio, tarifa, tratamiento, clase) y los importes del cálculo. */
    public record NuevaLinea(Integer productoId, int cantidad, BigDecimal precioUnitario, BigDecimal tarifaIva,
                             String tratamientoIva, String claseImpuesto, BigDecimal subtotal, BigDecimal valorIva) {}

    /**
     * La cabecera leída, con el estado ya calculado para el día dado. {@code iva} es todo el impuesto de las líneas
     * e {@code inc} la parte que es impuesto al consumo; quien arma el detalle los separa.
     */
    public record Cabecera(Long id, String numero, String estado, LocalDate fechaEmision, LocalDate fechaVencimiento,
                           int vigenciaDias, Integer clienteId, String clienteNombre, String clienteIdentificacion,
                           Integer usuarioId, String creadaPor, BigDecimal subtotal, BigDecimal iva,
                           BigDecimal inc, BigDecimal total, String observaciones, Long ventaId, String ventaNumero,
                           String motivoAnulacion, boolean consumidorFinal) {}

    /**
     * Una línea leída, con el nombre y el código del producto y si el producto sigue activo. {@code claseHoy} sale
     * de la vista como {@code tarifaHoy}: nula si el producto ya no está activo.
     */
    public record Linea(Integer productoId, String codigo, String nombre, boolean activo, int cantidad,
                        BigDecimal precioUnitario, BigDecimal tarifaIva, String tratamientoIva, BigDecimal subtotal,
                        BigDecimal valorIva, Integer existenciaHoy, BigDecimal precioHoy, BigDecimal tarifaHoy,
                        String tratamientoHoy, String claseImpuesto, String claseHoy) {}

    /**
     * Lo que pide la lista: el estado (uno de {@code VIGENTE}, {@code VENCIDA}, {@code CONVERTIDA},
     * {@code ANULADA}, o nulo para todos) y la búsqueda ya preparada: el número exacto con que se escribió (si lo
     * parece) y los patrones de {@code LIKE} para la identificación y el nombre del cliente. Sin búsqueda, los
     * tres van nulos.
     */
    public record Filtro(String estado, String numero, String prefijo, String contiene) {}

    /** El estado que ve quien lee: {@code VENCIDA} se calcula, no se guarda. */
    private static final String ESTADO_CALCULADO = """
            CASE WHEN c.estado = 'VIGENTE' AND c.fecha_vencimiento < :hoy THEN 'VENCIDA' ELSE c.estado END""";

    /**
     * De dónde salen las filas y qué las filtra, siempre con la empresa. Es una sola sentencia fija, con los
     * filtros como parámetros nulos cuando no se piden (como la lista de clientes): nada de lo que escribe quien
     * consulta entra en el texto de la sentencia. El orden {@code cotizacion_id DESC} sale de
     * {@code uq_cotizaciones_empresa}; qué índice conviene con muchas cotizaciones lo decide el motor y se mide
     * con {@code EXPLAIN} sobre datos reales (hoy no hay una medida que justifique más).
     */
    private static final String DESDE_Y_FILTRO = """
              FROM cotizaciones c
              JOIN clientes cl ON cl.empresa_id = c.empresa_id AND cl.cliente_id = c.cliente_id
             WHERE c.empresa_id = :empresa
               AND (:estado IS NULL
                    OR (:estado = 'VIGENTE' AND c.estado = 'VIGENTE' AND c.fecha_vencimiento >= :hoy)
                    OR (:estado = 'VENCIDA' AND c.estado = 'VIGENTE' AND c.fecha_vencimiento < :hoy)
                    OR (:estado IN ('CONVERTIDA', 'ANULADA') AND c.estado = :estado))
               AND (:prefijo IS NULL
                    OR c.consecutivo = :numero
                    OR cl.nit LIKE :prefijo
                    OR cl.razon_social LIKE :contiene)
            """;

    /**
     * Una página de las cotizaciones de la empresa, la más reciente primero ({@code cotizacion_id DESC} sobre
     * {@code uq_cotizaciones_empresa}), con su estado calculado para {@code hoy}. Una sola consulta, con el cliente
     * unido, sea cual sea el tamaño de la página.
     */
    public List<CotizacionEnLista> listar(Integer empresaId, LocalDate hoy, Filtro filtro, int limite,
                                          long desplazamiento) {
        return jdbc.sql("""
                        SELECT c.cotizacion_id AS id, c.consecutivo AS numero, c.fecha_emision AS fechaEmision,
                               cl.razon_social AS clienteNombre, c.total, c.fecha_vencimiento AS fechaVencimiento,
                               """ + ESTADO_CALCULADO + """
                         AS estado
                        """ + DESDE_Y_FILTRO + """
                         ORDER BY c.cotizacion_id DESC
                         LIMIT :limite OFFSET :desplazamiento
                        """)
                .param("empresa", empresaId)
                .param("hoy", hoy)
                .param("estado", filtro.estado())
                .param("numero", filtro.numero())
                .param("prefijo", filtro.prefijo())
                .param("contiene", filtro.contiene())
                .param("limite", limite)
                .param("desplazamiento", desplazamiento)
                .query(CotizacionEnLista.class)
                .list();
    }

    /** Cuántas cotizaciones de la empresa cumplen el mismo filtro que {@link #listar}. */
    public long contar(Integer empresaId, LocalDate hoy, Filtro filtro) {
        return jdbc.sql("""
                        SELECT COUNT(*)
                        """ + DESDE_Y_FILTRO)
                .param("empresa", empresaId)
                .param("hoy", hoy)
                .param("estado", filtro.estado())
                .param("numero", filtro.numero())
                .param("prefijo", filtro.prefijo())
                .param("contiene", filtro.contiene())
                .query(Long.class)
                .single();
    }

    /** El identificador de la cotización de la empresa con ese número exacto ({@code COT-00000012}). */
    public Optional<Long> idPorNumero(Integer empresaId, String numero) {
        return jdbc.sql("""
                        SELECT cotizacion_id FROM cotizaciones
                         WHERE empresa_id = :empresa AND consecutivo = :numero
                        """)
                .param("empresa", empresaId)
                .param("numero", numero)
                .query(Long.class)
                .optional();
    }

    /** Lo mínimo de una cotización tomada para anularla: su estado guardado y quién la creó. */
    public record Tomada(String estado, Integer usuarioId) {}

    /**
     * Toma la fila de la cotización de la empresa con {@code FOR UPDATE}: quien la anula (o la convierte en
     * venta) espera a que el otro confirme y ve el estado ya confirmado. Vacía si no existe o es de otra empresa.
     * Solo vale dentro de una transacción.
     *
     * Entra por {@code PRIMARY} a propósito, igual que {@link #bloquear}: el INSERT de una venta con
     * {@code cotizacion_id} comprueba la clave foránea compuesta y toma un bloqueo compartido sobre la entrada de
     * {@code uq_cotizaciones_empresa}. Si una de las dos puntas tomara la fila por ese índice y la otra por la clave
     * primaria, se esperarían mutuamente (el mismo caso de {@code uq_cierres_empresa}, véase {@code ServicioTurnos}).
     */
    public Optional<Tomada> tomar(Integer empresaId, Long id) {
        return jdbc.sql("""
                        SELECT estado, usuario_id AS usuarioId FROM cotizaciones FORCE INDEX (PRIMARY)
                         WHERE empresa_id = :empresa AND cotizacion_id = :id
                           FOR UPDATE
                        """)
                .param("empresa", empresaId)
                .param("id", id)
                .query(Tomada.class)
                .optional();
    }

    /**
     * Una línea congelada de la cotización: lo que se ofreció, para cobrarlo igual mientras siga vigente, con la
     * clase del impuesto que tenía al cotizar.
     */
    public record LineaCongelada(int cantidad, BigDecimal precioUnitario, BigDecimal tarifaIva,
                                 String tratamientoIva, String claseImpuesto) {}

    /**
     * La cotización tomada para convertirla en venta: su estado GUARDADO (una vencida sigue {@code VIGENTE}; quien
     * decide si venció es quien la lee, con su día), su vencimiento, su cliente y sus líneas por producto.
     */
    public record CotizacionBloqueada(Long id, String numero, String estado, LocalDate fechaVencimiento,
                                      Integer clienteId, Map<Integer, LineaCongelada> lineas) {}

    private record CabeceraBloqueada(Long id, String numero, String estado, LocalDate fechaVencimiento,
                                     Integer clienteId) {}

    private record LineaDeProducto(Integer productoId, int cantidad, BigDecimal precioUnitario, BigDecimal tarifaIva,
                                   String tratamientoIva, String claseImpuesto) {}

    /**
     * Toma la fila de la cotización de la empresa con {@code FOR UPDATE}, por {@code PRIMARY} (véase
     * {@link #tomar}), y lee sus líneas congeladas. Vacía si no existe o es de otra empresa. Solo vale dentro de la
     * transacción de la venta, en READ COMMITTED: ve el estado que el otro confirmó mientras se esperaba.
     */
    public Optional<CotizacionBloqueada> bloquear(Integer empresaId, Long id) {
        Optional<CabeceraBloqueada> cabecera = jdbc.sql("""
                        SELECT cotizacion_id AS id, consecutivo AS numero, estado,
                               fecha_vencimiento AS fechaVencimiento, cliente_id AS clienteId
                          FROM cotizaciones FORCE INDEX (PRIMARY)
                         WHERE empresa_id = :empresa AND cotizacion_id = :id
                           FOR UPDATE
                        """)
                .param("empresa", empresaId)
                .param("id", id)
                .query(CabeceraBloqueada.class)
                .optional();
        return cabecera.map(c -> {
            Map<Integer, LineaCongelada> lineas = new LinkedHashMap<>();
            for (LineaDeProducto l : jdbc.sql("""
                            SELECT producto_id AS productoId, cantidad, precio_unitario AS precioUnitario,
                                   tarifa_iva AS tarifaIva, tratamiento_iva AS tratamientoIva,
                                   clase_impuesto AS claseImpuesto
                              FROM cotizacion_items
                             WHERE empresa_id = :empresa AND cotizacion_id = :id
                             ORDER BY producto_id
                            """)
                    .param("empresa", empresaId)
                    .param("id", id)
                    .query(LineaDeProducto.class)
                    .list()) {
                lineas.put(l.productoId(), new LineaCongelada(l.cantidad(), l.precioUnitario(), l.tarifaIva(),
                        l.tratamientoIva(), l.claseImpuesto()));
            }
            return new CotizacionBloqueada(c.id(), c.numero(), c.estado(), c.fechaVencimiento(), c.clienteId(),
                    Map.copyOf(lineas));
        });
    }

    /**
     * Pasa la cotización a {@code CONVERTIDA}. Ya se tomó con {@link #bloquear} y era vigente, así que tiene que
     * cambiar exactamente una fila; otra cosa es un error de programación y revierte la venta.
     */
    public void marcarConvertida(Integer empresaId, Long id) {
        int filas = jdbc.sql("""
                        UPDATE cotizaciones SET estado = 'CONVERTIDA'
                         WHERE empresa_id = :empresa AND cotizacion_id = :id AND estado = 'VIGENTE'
                        """)
                .param("empresa", empresaId)
                .param("id", id)
                .update();
        if (filas != 1) {
            throw new IllegalStateException("La cotización " + id + " no estaba vigente al marcarla convertida.");
        }
    }

    /** Deja la cotización anulada, con quién, cuándo y por qué. Ya se tomó con {@link #tomar} y era vigente. */
    public void anular(Integer empresaId, Long id, Integer usuarioId, LocalDateTime cuando, String motivo) {
        int filas = jdbc.sql("""
                        UPDATE cotizaciones
                           SET estado = 'ANULADA', anulada_por = :usuario, anulada_en = :cuando,
                               motivo_anulacion = :motivo
                         WHERE empresa_id = :empresa AND cotizacion_id = :id AND estado IN ('VIGENTE')
                        """)
                .param("usuario", usuarioId)
                .param("cuando", cuando)
                .param("motivo", motivo)
                .param("empresa", empresaId)
                .param("id", id)
                .update();
        // Una vencida se guarda VIGENTE (el vencimiento se calcula al leer) y también se anula; una convertida o
        // ya anulada no: el servicio lo decidió con la fila tomada, y otra cosa es un error de programación.
        if (filas != 1) {
            throw new IllegalStateException("La cotización " + id + " no estaba vigente al anularla.");
        }
    }

    /** Cuáles de esos productos existen en la empresa, estén activos o no. */
    public Set<Integer> productosDeLaEmpresa(Integer empresaId, Collection<Integer> ids) {
        return new HashSet<>(jdbc.sql("""
                        SELECT producto_id FROM productos
                         WHERE empresa_id = :empresa AND producto_id IN (:ids)
                        """)
                .param("empresa", empresaId)
                .param("ids", ids)
                .query(Integer.class)
                .list());
    }

    /** Inserta la cabecera de una cotización VIGENTE con sus totales y devuelve su identificador. */
    public Long insertarCabecera(NuevaCotizacion c) {
        KeyHolder llaves = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO cotizaciones (empresa_id, consecutivo, cliente_id, usuario_id, estado,
                                                  fecha_emision, vigencia_dias, fecha_vencimiento, subtotal,
                                                  descuento, iva, inc, envio, observaciones)
                        VALUES (:empresa, :consecutivo, :cliente, :usuario, 'VIGENTE',
                                :emision, :vigencia, :vencimiento, :subtotal, 0, :iva, :inc, 0, :observaciones)
                        """)
                .param("empresa", c.empresaId())
                .param("consecutivo", c.consecutivo())
                .param("cliente", c.clienteId())
                .param("usuario", c.usuarioId())
                .param("emision", c.fechaEmision())
                .param("vigencia", c.vigenciaDias())
                .param("vencimiento", c.fechaVencimiento())
                .param("subtotal", c.subtotal())
                .param("iva", c.iva())
                .param("inc", c.inc())
                .param("observaciones", c.observaciones())
                .update(llaves);
        return llaves.getKeyAs(Number.class).longValue();
    }

    private static final String INSERTAR_LINEA = """
            INSERT INTO cotizacion_items (cotizacion_id, empresa_id, producto_id, cantidad, precio_unitario,
                                          tarifa_iva, tratamiento_iva, clase_impuesto, subtotal, valor_iva)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /** Las líneas de la cotización, en un solo lote. */
    public void insertarLineas(Integer empresaId, Long cotizacionId, List<NuevaLinea> lineas) {
        List<Object[]> valores = new ArrayList<>(lineas.size());
        for (NuevaLinea l : lineas) {
            valores.add(new Object[]{cotizacionId, empresaId, l.productoId(), l.cantidad(), l.precioUnitario(),
                    l.tarifaIva(), l.tratamientoIva(), l.claseImpuesto(), l.subtotal(), l.valorIva()});
        }
        plantilla.batchUpdate(INSERTAR_LINEA, valores);
    }

    /**
     * La cabecera de la cotización de la empresa, con su cliente y quien la creó, y su estado calculado para
     * {@code hoy}. Vacía si no existe o es de otra empresa.
     */
    public Optional<Cabecera> cabecera(Integer empresaId, Long id, LocalDate hoy) {
        return jdbc.sql("""
                        SELECT c.cotizacion_id AS id, c.consecutivo AS numero,
                               %s AS estado,
                               c.fecha_emision AS fechaEmision, c.fecha_vencimiento AS fechaVencimiento,
                               c.vigencia_dias AS vigenciaDias, c.cliente_id AS clienteId,
                               cl.razon_social AS clienteNombre, cl.nit AS clienteIdentificacion,
                               c.usuario_id AS usuarioId, u.nombre AS creadaPor,
                               c.subtotal, c.iva, c.inc, c.total, c.observaciones,
                               v.venta_id AS ventaId, v.consecutivo AS ventaNumero,
                               c.motivo_anulacion AS motivoAnulacion,
                               cl.consumidor_final = 1 AS consumidorFinal
                          FROM cotizaciones c
                          JOIN clientes cl ON cl.empresa_id = c.empresa_id AND cl.cliente_id = c.cliente_id
                          JOIN usuarios u ON u.empresa_id = c.empresa_id AND u.usuario_id = c.usuario_id
                          LEFT JOIN ventas v ON v.empresa_id = c.empresa_id AND v.cotizacion_id = c.cotizacion_id
                         WHERE c.empresa_id = :empresa AND c.cotizacion_id = :id
                        """.formatted(ESTADO_CALCULADO))
                .param("hoy", hoy)
                .param("empresa", empresaId)
                .param("id", id)
                .query(Cabecera.class)
                .optional();
    }

    /**
     * Las líneas de la cotización, por producto, con lo de hoy de cada producto (la vista de precios, que solo trae
     * productos activos: sin fila, los valores de hoy van nulos). Es la misma consulta de las líneas: no cuesta
     * una más ni depende de cuántas líneas haya.
     */
    public List<Linea> lineas(Integer empresaId, Long cotizacionId) {
        return jdbc.sql("""
                        SELECT i.producto_id AS productoId, p.codigo, p.nombre, p.activo, i.cantidad,
                               i.precio_unitario AS precioUnitario, i.tarifa_iva AS tarifaIva,
                               i.tratamiento_iva AS tratamientoIva, i.subtotal, i.valor_iva AS valorIva,
                               h.existencia AS existenciaHoy, h.precio_contado AS precioHoy,
                               h.tarifa_contado AS tarifaHoy, h.tratamiento_iva AS tratamientoHoy,
                               i.clase_impuesto AS claseImpuesto, h.clase_impuesto AS claseHoy
                          FROM cotizacion_items i
                          JOIN productos p ON p.empresa_id = i.empresa_id AND p.producto_id = i.producto_id
                          LEFT JOIN v_precios_producto h ON h.empresa_id = i.empresa_id AND h.producto_id = i.producto_id
                         WHERE i.empresa_id = :empresa AND i.cotizacion_id = :id
                         ORDER BY i.producto_id
                        """)
                .param("empresa", empresaId)
                .param("id", cotizacionId)
                .query(Linea.class)
                .list();
    }
}

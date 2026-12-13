package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.ProductoEnCatalogo;
import co.com.bspstore.sgip.api.dto.SolicitudEdicionProducto;
import co.com.bspstore.sgip.api.dto.SolicitudProducto;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.CategoriaRepositorio;
import co.com.bspstore.sgip.datos.ConsultaCatalogo;
import co.com.bspstore.sgip.datos.ProductoRepositorio;
import co.com.bspstore.sgip.datos.ProveedorRepositorio;
import co.com.bspstore.sgip.datos.RepositorioCostos;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.util.Hoy;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.Producto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

@Service
public class ServicioProducto {

    /** El código de barras lo tiene un producto que ya no se vende (M12). */
    static final String CODIGO_DE_BARRAS_DE_UN_INACTIVO =
            "Ese código de barras ya lo usa un producto inactivo de tu empresa.";

    /** Dos altas o ediciones simultáneas reclamaron el mismo código de barras (M13). */
    static final String CODIGO_DE_BARRAS_REPETIDO_AL_GUARDAR =
            "Ya existe un producto con ese código de barras.";

    /** El código de error de MySQL para «entrada duplicada en una clave única». */
    private static final int MYSQL_ENTRADA_DUPLICADA = 1062;

    /**
     * La clave violada, tal como la nombra el motor al final de su mensaje
     * ({@code Duplicate entry '8-770…' for key 'productos.uq_productos_barras'}; antes de MySQL 8
     * sin el prefijo de la tabla). Va anclada al final porque el mensaje repite el valor, que lo
     * escribe quien da el alta, y un valor que nombrara la clave no debe engañar a la traducción.
     */
    private static final Pattern CLAVE_DE_BARRAS =
            Pattern.compile("for key '(?:[^'.]*\\.)?uq_productos_barras'$");

    /** Un listado sin tope puede traer el inventario entero a la memoria. */
    private static final int LIMITE_MAXIMO = 200;

    /** El tamaño máximo de una página del catálogo (RF-16); uno mayor se rechaza, no se recorta. */
    static final int TAMANO_MAXIMO_DE_PAGINA = 100;

    /**
     * Una página del catálogo ya leída: los productos completos (la forma por rol la decide quien responde),
     * la página y el tamaño aplicados, y cuántos productos cumplen los filtros en total.
     */
    public record PaginaDelCatalogo(List<ProductoEnCatalogo> elementos, int pagina, int tamano, long total) {}

    private final ProductoRepositorio productos;
    private final CategoriaRepositorio categorias;
    private final ProveedorRepositorio proveedores;
    private final ConsultaCatalogo catalogo;
    private final ServicioInventario inventario;
    private final ServicioPrecios precios;
    private final RepositorioCostos costos;
    private final RepositorioPlataforma plataforma;
    private final ServicioPlan planes;
    private final Clock reloj;

    public ServicioProducto(ProductoRepositorio productos,
                            CategoriaRepositorio categorias,
                            ProveedorRepositorio proveedores,
                            ConsultaCatalogo catalogo,
                            ServicioInventario inventario,
                            ServicioPrecios precios,
                            RepositorioCostos costos,
                            RepositorioPlataforma plataforma,
                            ServicioPlan planes,
                            Clock reloj) {
        this.productos = productos;
        this.categorias = categorias;
        this.proveedores = proveedores;
        this.catalogo = catalogo;
        this.inventario = inventario;
        this.precios = precios;
        this.costos = costos;
        this.plataforma = plataforma;
        this.planes = planes;
        this.reloj = reloj;
    }

    /** Los estados que la columna generada estado_stock puede tomar. */
    private static final Set<String> ESTADOS = Set.of("ACTIVO", "CRITICO", "AGOTADO");

    /** Una página del catálogo de la empresa de la sesión, con filtros opcionales; el tope por omisión es 50 y nunca pasa del máximo. */
    @Transactional(readOnly = true)
    public List<ProductoEnCatalogo> listar(String busqueda, Integer categoriaId,
                                           Integer proveedorId, String estadoStock,
                                           Integer limite) {
        int tope = (limite == null || limite <= 0) ? 50 : Math.min(limite, LIMITE_MAXIMO);
        return catalogo.listar(ContextoEmpresa.empresaActual(), busqueda,
                categoriaId, proveedorId, normalizarEstado(estadoStock), tope);
    }

    /**
     * Una página del catálogo de la empresa de la sesión, con los mismos filtros que {@link #listar} y su total (RF-16).
     *
     * A diferencia de clientes y cotizaciones, que recortan un tamaño excesivo, aquí el RF-16 manda un 400 para «una
     * petición mayor», y también para uno menor que 1 o una página negativa. Una página más allá del final no es un
     * error: viene vacía con el total real.
     */
    @Transactional(readOnly = true)
    public PaginaDelCatalogo pagina(String busqueda, Integer categoriaId, Integer proveedorId,
                                    String estadoStock, int pagina, int tamano) {
        if (tamano < 1 || tamano > TAMANO_MAXIMO_DE_PAGINA) {
            throw new FiltroInvalidoException("El tamaño de página va de 1 a " + TAMANO_MAXIMO_DE_PAGINA + ".");
        }
        if (pagina < 0) {
            throw new FiltroInvalidoException("La página no puede ser negativa.");
        }
        Integer empresa = ContextoEmpresa.empresaActual();
        String estado = normalizarEstado(estadoStock);
        // En long: una página muy lejana por un tamaño de 100 se saldría del entero.
        long desde = (long) pagina * tamano;
        // Dos lecturas dentro de la misma transacción de solo lectura: el total y la página ven los mismos datos.
        List<ProductoEnCatalogo> elementos =
                catalogo.pagina(empresa, busqueda, categoriaId, proveedorId, estado, desde, tamano);
        long total = catalogo.contar(empresa, busqueda, categoriaId, proveedorId, estado);
        return new PaginaDelCatalogo(elementos, pagina, tamano, total);
    }

    /**
     * Un estado que no existe se rechaza en vez de ignorarse.
     *
     * Ignorarlo devolvería el catálogo entero, y quien escribió
     * «AGOTADOS» en lugar de «AGOTADO» leería esa respuesta como que no
     * hay productos agotados. Un filtro que falla en silencio miente.
     */
    private static String normalizarEstado(String estadoStock) {
        if (estadoStock == null || estadoStock.isBlank()) {
            return null;
        }
        String limpio = estadoStock.trim().toUpperCase(Locale.ROOT);
        if (!ESTADOS.contains(limpio)) {
            throw new FiltroInvalidoException(
                    "El estado de existencia «" + estadoStock.trim() + "» no existe. "
                            + "Los valores admitidos son ACTIVO, CRITICO y AGOTADO.");
        }
        return limpio;
    }

    /** Un producto del catálogo de la empresa de la sesión; vacío si no existe o es de otra empresa. */
    @Transactional(readOnly = true)
    public Optional<ProductoEnCatalogo> buscar(Integer productoId) {
        return catalogo.buscar(ContextoEmpresa.empresaActual(), productoId);
    }

    /** El producto de la empresa con ese código de barras (el que lee la pistola en la caja); vacío si no hay. */
    @Transactional(readOnly = true)
    public Optional<ProductoEnCatalogo> porCodigoBarras(String codigoBarras) {
        if (codigoBarras == null || codigoBarras.isBlank()) {
            return Optional.empty();
        }
        return catalogo.porCodigoBarras(ContextoEmpresa.empresaActual(), codigoBarras.trim());
    }

    /**
     * Crea un producto en el catálogo de la empresa de la sesión (RF-14): valida sus referencias y duplicados,
     * lo guarda, escribe sus reglas de precio y, si trae existencia inicial, la sube por el kárdex, todo en una
     * sola transacción.
     *
     * @return el producto guardado
     * @throws ReferenciaAjenaException si la categoría o el proveedor no son de la empresa
     * @throws NombreRepetidoException  si el código, el SKU o el código de barras ya existen
     * Va en READ COMMITTED: el plan se lee antes de esperar el turno de la suscripción, y con el REPEATABLE READ de
     * la base esa lectura fijaría la «foto» y el conteo no vería lo que otra alta confirmó mientras se esperaba.
     * Con READ COMMITTED cada lectura ve lo ya confirmado (como en {@code ServicioRecuperacion}). Un plan sin tope
     * no toma el turno, de modo que sus altas siguen sin esperarse entre sí.
     *
     * @throws LimitePlanException      si el plan de la empresa ya tiene todos los productos activos que permite
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Producto crear(SolicitudProducto s) {
        Integer empresa = ContextoEmpresa.empresaActual();

        // 0. El tope del plan, primero y con el turno de la suscripción tomado antes de contar: dos altas a la
        // vez con un solo cupo se ordenan ahí. El turno se sostiene hasta el final de esta transacción.
        exigirCupo(empresa);

        // 1. La categoría y el proveedor deben ser de la empresa de la sesión.
        // La categoría se comprueba contra la empresa del contexto, no
        // contra su sola existencia: si bastara con que existiera, un
        // comercio podría colgar sus productos de la categoría de otro y
        // la clave foránea compuesta de la V11 rechazaría la fila con un
        // error de motor en vez de con un mensaje entendible.
        categorias.findByEmpresaIdAndId(empresa, s.categoriaId())
                .orElseThrow(() -> new ReferenciaAjenaException(
                        "La categoría indicada no existe en esta empresa."));

        // El proveedor se comprueba igual que la categoría. Quedó fuera en
        // la primera versión de este servicio, de modo que un producto
        // podía nacer apuntando al proveedor de otro comercio y el único
        // que lo frenaba era fk_productos_proveedor_emp, con un error de
        // motor en lugar de un mensaje.
        proveedores.findByEmpresaIdAndId(empresa, s.proveedorId())
                .orElseThrow(() -> new ReferenciaAjenaException(
                        "El proveedor indicado no existe en esta empresa."));

        // 2. El código interno se normaliza (mayúsculas, sin espacios al borde); si no dan SKU, el SKU es el código.
        String codigo = normalizar(s.codigo());
        // Si no dan SKU, se usa el código. Es lo mismo que hizo la V10 con
        // las filas que ya existían cuando la columna pasó a obligatoria.
        String sku = (s.sku() == null || s.sku().isBlank()) ? codigo : normalizar(s.sku());

        // 3. Ni el código, ni el SKU, ni el código de barras pueden estar ya en otro producto de la empresa.
        if (productos.existsByEmpresaIdAndCodigo(empresa, codigo)) {
            throw new NombreRepetidoException("Ya existe un producto con el código " + codigo + ".");
        }
        if (productos.existsByEmpresaIdAndSku(empresa, sku)) {
            throw new NombreRepetidoException("Ya existe un producto con el SKU " + sku + ".");
        }
        String barras = normalizarCodigoBarras(s.codigoBarras());
        if (barras != null && productos.existsByEmpresaIdAndCodigoBarras(empresa, barras)) {
            throw codigoDeBarrasRepetido(barras,
                    productos.existsByEmpresaIdAndCodigoBarrasAndActivoFalse(empresa, barras));
        }
        // 4. El alta exige el precio de contado: se valida antes de guardar para no dejar el producto a medias.
        precios.exigirPrecioDeAlta(s.costo(), s.contado(), s.credito());

        // 5. Se arma el producto (existencia mínima 5 si no se indicó) y se guarda; un choque de código de barras
        //    de última hora se traduce al mismo 409.
        Producto p = new Producto(empresa, s.categoriaId(), s.proveedorId(),
                codigo, sku, s.nombre(), s.costo());
        p.describir(s.presentacion(), s.descripcion(), barras);
        p.fijarExistenciaMinima(s.existenciaMinima() == null ? 5 : s.existenciaMinima());
        Producto guardado = traduciendoElChoqueDelCodigoDeBarras(() -> productos.save(p));
        // 6. Se escriben sus reglas de precio de contado y de crédito.
        precios.escribirPreciosDeAlta(empresa, guardado.getId(), s.costo(), s.contado(), s.credito());

        // El producto nace en cero y el kárdex lo sube, dentro de esta misma
        // transacción: si el movimiento falla, el alta se deshace entera
        // (RF-49: no hay existencia sin su movimiento).
        // 7. La existencia inicial entra por el kárdex.
        int inicial = s.existencia() == null ? 0 : s.existencia();
        if (inicial > 0) {
            inventario.registrarSaldoInicial(guardado.getId(), inicial)
                    .orElseThrow(() -> new IllegalStateException(
                            "El producto " + guardado.getId()
                                    + " no se encontró justo después de guardarlo."));
        }
        return guardado;
    }

    /**
     * Falla si un producto activo más pasaría el tope del plan que rige hoy (el efectivo: con la prueba vigente,
     * Pro). Un plan sin tope (Pro) ni toma el turno ni cuenta: no hay nada que proteger y no se serializan las altas.
     */
    private void exigirCupo(Integer empresa) {
        Plan plan = planes.planEfectivo(empresa);
        if (plan.maxProductos().isEmpty()) {
            return;
        }
        plataforma.bloquearSuscripcion(empresa);
        if (productos.countByEmpresaIdAndActivoTrue(empresa) >= plan.maxProductos().getAsInt()) {
            throw LimitePlanException.deProductos(plan);
        }
    }

    /**
     * Edita un producto registrado (RF-15).
     *
     * Repite las comprobaciones de la creación porque la edición puede
     * mover el producto a otra categoría o a otro proveedor, y nada
     * impide que el identificador que llegue sea de otro comercio. Un
     * servicio que solo valida al crear deja abierta por la puerta de
     * atrás la misma fuga que cerró por la de delante.
     *
     * La existencia no se toca: la solicitud de edición ni siquiera la
     * trae, y el motivo está en Producto.reemplazarDatos.
     *
     * La solicitud lleva la versión que el formulario traía al abrirse. Si el
     * producto ya cambió (una carga de precios que subió el costo, otra edición)
     * se rechaza con el mismo 409 del bloqueo optimista, antes de escribir nada:
     * guardar con los datos de antes deshacía el cambio sin aviso. {@code @Version}
     * sola solo cubre los milisegundos entre la lectura y la escritura de esta
     * transacción, no el tiempo que el formulario estuvo abierto (I1).
     *
     * El precio solo cambia si alguien lo escribió. Cambiar el costo no escribe
     * ninguna regla, y por eso se conserva lo que se escribió en su día: con un
     * porcentaje cambia el precio y con un precio cambia el margen (ADR-0025).
     *
     * Cambiar el costo sí escribe el histórico de costos, con el mismo formato
     * que la importación y sin carga de origen; si el costo no cambia, no escribe
     * nada (M15).
     *
     * En READ COMMITTED y no en el REPEATABLE READ del motor. Dos ediciones del MISMO
     * producto las pone en fila el bloqueo de su fila ({@code bloquearProducto}), y quien
     * lo obtiene lee sin bloqueo sus reglas de precio y su periodo de costo vigentes:
     * en READ COMMITTED cada sentencia ve lo último confirmado, también lo que la otra
     * edición acababa de guardar. Antes esas lecturas se hacían con bloqueo y los cierres
     * con UPDATE por rango, y en los índices de reglas y de costos llegaban hasta la fila
     * del producto vecino (y en REPEATABLE READ bloqueaban también el hueco entre los
     * dos): dos ediciones de productos DISTINTOS se esperaban o se interbloqueaban, y el
     * motor deshacía una (409). Va aquí porque aquí empieza la transacción: un
     * {@code @Transactional} interior que se une a ella no puede cambiarle el aislamiento,
     * y lo que lo necesita lo comprueba ({@code LecturaConfirmada}).
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<Producto> actualizar(Integer productoId, SolicitudEdicionProducto s) {
        // 1. El producto debe ser de la empresa de la sesión (si no, vacío y el controlador responde 404).
        Integer empresa = ContextoEmpresa.empresaActual();

        Optional<Producto> encontrado = productos.findByEmpresaIdAndId(empresa, productoId);
        if (encontrado.isEmpty()) {
            return Optional.empty();
        }
        Producto p = encontrado.get();
        // 2. Control de versión: si el producto cambió desde que el formulario se abrió, se rechaza con el 409 del bloqueo optimista.
        if (!Objects.equals(p.getVersion(), s.version())) {
            throw new ObjectOptimisticLockingFailureException(Producto.class, productoId);
        }

        // 3. La categoría y el proveedor nuevos también deben ser de la empresa.
        categorias.findByEmpresaIdAndId(empresa, s.categoriaId())
                .orElseThrow(() -> new ReferenciaAjenaException(
                        "La categoría indicada no existe en esta empresa."));
        proveedores.findByEmpresaIdAndId(empresa, s.proveedorId())
                .orElseThrow(() -> new ReferenciaAjenaException(
                        "El proveedor indicado no existe en esta empresa."));

        // 4. Código, SKU y código de barras se normalizan y no pueden pertenecer a otro producto distinto de este.
        String codigo = normalizar(s.codigo());
        String sku = (s.sku() == null || s.sku().isBlank()) ? codigo : normalizar(s.sku());

        if (productos.existsByEmpresaIdAndCodigoAndIdNot(empresa, codigo, productoId)) {
            throw new NombreRepetidoException("Ya existe un producto con el código " + codigo + ".");
        }
        if (productos.existsByEmpresaIdAndSkuAndIdNot(empresa, sku, productoId)) {
            throw new NombreRepetidoException("Ya existe un producto con el SKU " + sku + ".");
        }
        String barras = normalizarCodigoBarras(s.codigoBarras());
        if (barras != null
                && productos.existsByEmpresaIdAndCodigoBarrasAndIdNot(empresa, barras, productoId)) {
            throw codigoDeBarrasRepetido(barras,
                    productos.existsByEmpresaIdAndCodigoBarrasAndIdNotAndActivoFalse(empresa, barras, productoId));
        }
        // 5. Se valida lo escrito de precios y se decide si cambió el costo.
        // Con los centavos de la columna, DECIMAL(14,2): un 3100.004 no es un cambio, y lo
        // que se comprueba, se escribe en el histórico y se guarda es lo mismo. Se compara
        // el valor y no la escritura: la base devuelve 3100.00 y el formulario puede mandar
        // 3100.
        BigDecimal costo = s.costo().setScale(2, RoundingMode.HALF_UP);
        precios.comprobarPrecios(costo, s.contado(), s.credito(), s.creditoIgualAlContado());
        // Un solo «hoy» para el histórico y para los precios de esta edición.
        LocalDate hoy = Hoy.de(reloj);
        boolean cambiaElCosto = p.getCosto().compareTo(costo) != 0;

        // 6. Si el costo cambió, se deja rastro en el histórico de costos.
        if (cambiaElCosto) {
            // Igual que al aplicar una lista de precios: un cambio de costo no deja
            // rastro en el kárdex, y sin el histórico no habría forma de saber con
            // qué costo se vendió algo el mes pasado (M15). Va antes de guardar el
            // producto, como en la importación (historico_costos y luego productos).
            // Antes de escribir el histórico se bloquea la fila del producto. Pone en fila a
            // dos ediciones del mismo producto antes de que lean el periodo vigente, que se
            // lee sin bloqueo y por eso debe ser lo último confirmado. Y escribir el
            // histórico toma el bloqueo compartido de la clave foránea sobre el producto,
            // que el UPDATE de productos pediría después en exclusivo: con dos ediciones a
            // la vez, cada una esperaría a la otra (N1). La importación bloquea sus
            // productos primero por la misma razón.
            precios.bloquearProducto(empresa, productoId);
            costos.registrarCambio(empresa, productoId, costo, hoy);
        }

        // 7. Se reemplazan los datos del producto y se vuelcan a la base antes de escribir los precios.
        p.reemplazarDatos(s.categoriaId(), s.proveedorId(), codigo, sku, s.nombre(),
                s.presentacion(), s.descripcion(), barras, costo,
                s.existenciaMinima() == null ? p.getExistenciaMinima() : s.existenciaMinima());
        // Se vacía a la base antes de escribir los precios: las reglas se leen de la
        // vista, que junta el producto con la regla de su categoría, y con la
        // categoría nueva sin escribir seguiría viendo la vieja (M3).
        traduciendoElChoqueDelCodigoDeBarras(() -> productos.saveAndFlush(p));
        // Sin tocar `version`: la regla es una fila aparte, y un cambio solo de
        // precio no le quita a nadie los datos del producto que tenía abiertos.
        // 8. Se escriben los precios solo si alguien los tocó.
        precios.escribirPrecios(empresa, productoId, costo, s.contado(), s.credito(),
                s.creditoIgualAlContado(), hoy);
        return Optional.of(p);
    }

    /**
     * El 409 de un código de barras que ya tiene dueño en esta empresa.
     *
     * Si el dueño está inactivo el texto lo dice (M12): el producto no sale en la caja ni en el
     * catálogo, y «ya existe» sin más manda a buscar lo que no se ve. Solo se consulta al
     * repositorio de la empresa de la sesión, de modo que de otra empresa no se revela nada. Con
     * un dueño activo se conserva el mensaje de siempre.
     */
    private static NombreRepetidoException codigoDeBarrasRepetido(String barras, boolean delInactivo) {
        return new NombreRepetidoException(delInactivo
                ? CODIGO_DE_BARRAS_DE_UN_INACTIVO
                : "Ya existe un producto con el código de barras " + barras + ".");
    }

    /**
     * La comprobación previa de «ya existe» no ve lo que otra transacción aún no confirmó. Si dos
     * altas reclaman a la vez el mismo código de barras, la segunda llega al INSERT, espera a la
     * primera y choca con {@code uq_productos_barras}: sin esta traducción sale como un error de
     * acceso a datos y no como el 409 (M13).
     *
     * Solo se traduce el choque de ESA clave. Otra violación de integridad (el código interno, el
     * SKU, una clave foránea) es un error de verdad que la red de seguridad de
     * {@code ManejadorErrores} contesta con su texto: llamarla «código de barras repetido»
     * mandaría a quien corrige a mirar el campo equivocado. Es el mismo criterio de
     * {@code ServicioTurnos.abrir}.
     */
    static <T> T traduciendoElChoqueDelCodigoDeBarras(Supplier<T> escritura) {
        try {
            return escritura.get();
        } catch (DataIntegrityViolationException e) {
            if (chocaConLaClaveDeBarras(e)) {
                throw new NombreRepetidoException(CODIGO_DE_BARRAS_REPETIDO_AL_GUARDAR);
            }
            throw e;
        }
    }

    /** Recorre la cadena de causas buscando el error «entrada duplicada» de MySQL que corresponde a la clave del código de barras. */
    private static boolean chocaConLaClaveDeBarras(Throwable e) {
        for (Throwable t = e; t != null; t = (t.getCause() == t ? null : t.getCause())) {
            if (t instanceof SQLException sql && sql.getErrorCode() == MYSQL_ENTRADA_DUPLICADA) {
                return CLAVE_DE_BARRAS.matcher(String.valueOf(sql.getMessage()).strip()).find();
            }
        }
        return false;
    }

    /**
     * Sin espacios al borde y, si queda vacío, nulo. No pasa a mayúsculas:
     * el lector entrega el código tal cual está impreso y, a diferencia
     * del código interno, no es un nombre que la persona escribe.
     *
     * El nulo importa más que el recorte: la clave única de la V33 deja
     * pasar todos los NULL que haga falta, pero dos cadenas vacías
     * chocarían entre sí, de modo que «sin etiqueta» no puede guardarse
     * como «».
     */
    private static String normalizarCodigoBarras(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        return s.trim();
    }

    /** El código en mayúsculas y sin espacios al borde; nulo si no hay. */
    private static String normalizar(String s) {
        return s == null ? null : s.trim().toUpperCase(Locale.ROOT);
    }
}

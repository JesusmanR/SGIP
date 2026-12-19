package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.Cliente;
import co.com.bspstore.sgip.api.dto.CopiaDeEmpresa;
import co.com.bspstore.sgip.api.dto.Domicilio;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.MedioDePago;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.api.dto.VentaRegistrada;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioClientes;
import co.com.bspstore.sgip.datos.RepositorioConsecutivos;
import co.com.bspstore.sgip.datos.RepositorioCotizaciones;
import co.com.bspstore.sgip.datos.RepositorioCotizaciones.CotizacionBloqueada;
import co.com.bspstore.sgip.datos.RepositorioCotizaciones.LineaCongelada;
import co.com.bspstore.sgip.datos.RepositorioInventario;
import co.com.bspstore.sgip.datos.RepositorioInventario.Egreso;
import co.com.bspstore.sgip.datos.RepositorioVentas;
import co.com.bspstore.sgip.datos.RepositorioVentas.NuevaLinea;
import co.com.bspstore.sgip.datos.RepositorioVentas.NuevaVenta;
import co.com.bspstore.sgip.datos.RepositorioVentas.PrecioVigente;
import co.com.bspstore.sgip.datos.RepositorioVentas.ProductoBloqueado;
import co.com.bspstore.sgip.datos.RepositorioVentas.VentaPorClave;
import co.com.bspstore.sgip.logica.venta.CalculoDeVenta;
import co.com.bspstore.sgip.logica.venta.Descuento;
import co.com.bspstore.sgip.logica.venta.LineaCalculada;
import co.com.bspstore.sgip.logica.venta.LineaPedida;
import co.com.bspstore.sgip.logica.venta.LineaVendible;
import co.com.bspstore.sgip.logica.ValidadorDePagos.Validados;
import co.com.bspstore.sgip.logica.venta.VentaCalculada;
import co.com.bspstore.sgip.modelo.TipoConsecutivo;
import co.com.bspstore.sgip.util.Hoy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * La venta del mostrador dentro de UNA transacción (RF-41): descuenta las existencias, guarda la
 * venta con sus líneas y sus pagos, deja el kárdex, la numera y es idempotente. Es el bean
 * transaccional que {@link ServicioVentas} llama después de validar el PIN; son beans distintos
 * para que el proxy de Spring aplique la transacción.
 *
 * <h2>Orden global de bloqueos de la caja</h2>
 *
 * <ol>
 *   <li>el <b>turno</b> ({@code cierres_caja}), {@code FOR SHARE} por clave primaria en
 *       {@link ServicioTurnos#exigirTurnoAbierto()};</li>
 *   <li>la <b>cotización</b> ({@code FOR UPDATE}, por {@code PRIMARY}), solo si la venta convierte una: se valida
 *       que sea de la empresa (404) y el resto de sus reglas (estado, vencimiento, cliente y cantidades) se decide
 *       después de buscar la clave de idempotencia, para que un reintento devuelva su venta aunque la cotización
 *       ya esté convertida por ella. Anular una cotización bloquea solo esta fila, y por eso anular y convertir se
 *       excluyen entre sí. Se toma siempre por {@code PRIMARY}, en las dos puntas: el INSERT de la venta con
 *       {@code cotizacion_id} comprueba la clave foránea compuesta y toma un bloqueo compartido sobre la entrada de
 *       {@code uq_cotizaciones_empresa}, y una punta que entrara por ese índice se esperaría con la otra (el mismo
 *       caso del turno y {@code uq_cierres_empresa}). La conversión es lo último que se escribe de la cotización:
 *       pasa a {@code CONVERTIDA} después de insertar la venta, y un fallo posterior revierte las dos cosas;</li>
 *   <li>la <b>venta</b> ({@code FOR UPDATE}): solo devoluciones y cobros contra entrega; esta
 *       operación crea la suya y no la bloquea;</li>
 *   <li>los <b>productos</b>, por {@code producto_id} ascendente con {@code FORCE INDEX (PRIMARY)};</li>
 *   <li>el <b>saldo del cliente</b> ({@code saldos_cliente}, {@code FOR UPDATE}): solo si la venta paga con
 *       saldo a favor (RF-68). Se toma al principio, con el cliente resuelto y antes de crear nada, porque
 *       el saldo va antes que cualquier consecutivo;</li>
 *   <li>el <b>consecutivo</b> de {@code VENTA}, {@code FOR UPDATE}, el último antes de insertar;</li>
 *   <li>el <b>kárdex</b>.</li>
 * </ol>
 *
 * La copia de los datos de la empresa que la venta guarda (V48) se lee de {@code empresas} sin bloqueo (ni
 * {@code FOR UPDATE} ni {@code FOR SHARE}), en READ COMMITTED: no es un escalón del orden y no espera a quien
 * edita la empresa. Los INSERT siguen tomando, por la clave foránea, el bloqueo compartido de siempre (ADR-0030).
 *
 * La caja no crea productos: una línea siempre referencia uno que ya existe (los crea el administrador en
 * el catálogo). {@code TipoConsecutivo.PRODUCTO_RAPIDO} y las columnas de la V45 quedan sin uso.
 *
 * Todo lo que se puede decidir sin tomar el consecutivo (el precio, la existencia, el cálculo, los
 * pagos) se decide antes: así el consecutivo se tiene el menor tiempo posible y la venta que va a
 * fallar no hace esperar a las demás. El {@code INSERT INTO ventas} y el de los pagos comprueban la
 * clave foránea compuesta hacia {@code cierres_caja}, y para ello InnoDB toma un bloqueo compartido
 * sobre la entrada de {@code uq_cierres_empresa}. Por eso <b>el cierre del turno toma la fila solo
 * por {@code PRIMARY}</b> (véase {@link ServicioTurnos}): si la tomara por ese índice, él y la venta
 * se esperarían uno a otro.
 *
 * <h2>READ COMMITTED</h2>
 *
 * La transacción corre en READ COMMITTED, y la razón de fondo es el precio. El costo y la existencia
 * salen frescos de la fila bloqueada ({@code FOR UPDATE} lee lo último confirmado), pero el precio
 * sale de la vista de precios con una lectura sin bloqueo. Con REPEATABLE READ esa lectura vendría de
 * la instantánea que se toma al leer el turno, antes de esperar los productos: una carga de precios
 * confirmada durante la espera daría el precio viejo con el costo nuevo. En READ COMMITTED todo se
 * lee en el mismo estado.
 *
 * Además, con REPEATABLE READ la lectura de la clave de idempotencia no vería la venta que la
 * petición hermana acaba de confirmar mientras esta esperaba, y una lectura con bloqueo de una clave
 * que no existe toma un bloqueo de hueco con el que dos ventas distintas se interbloquean.
 *
 * <h2>Un producto inactivo</h2>
 *
 * La vista de precios solo muestra productos activos, así que uno inactivo no trae precio y es «no
 * vendible» (400) sin necesidad de leer {@code productos.activo}.
 *
 * <h2>Idempotencia</h2>
 *
 * La clave se comprueba después de tomar los bloqueos: la segunda petición, que esperó a la primera,
 * encuentra la venta y la devuelve sin recalcular nada. Si dos peticiones con la misma clave pero
 * distinta carga no comparten productos no se esperan, y la segunda choca al insertar con
 * {@code uq_ventas_idempotencia}: se descarta la transacción entera ({@link VentaDuplicadaException})
 * y la fachada responde con la venta existente, leída en una consulta nueva.
 */
@Service
public class RegistradorDeVenta {

    private static final Logger LOG = LoggerFactory.getLogger(RegistradorDeVenta.class);

    /** El piso que la V9 puso en {@code productos} y la V18 en el kárdex. */
    private static final int PISO_EXISTENCIA = -9999;

    private static final BigDecimal IMPORTE_MAXIMO = new BigDecimal("999999999999.99");

    /** La regla de «vendible» y sus textos viven en {@link LineaVendible}: la comparte la cotización. */
    static final String NO_VENDIBLE = LineaVendible.NO_VENDIBLE;
    static final String TOTAL_POR_COBRAR_EN_CERO = "Una venta por cobrar necesita un total mayor que cero.";
    static final String IMPORTE_DESMEDIDO = LineaVendible.IMPORTE_DESMEDIDO;

    private final ServicioTurnos turnos;
    private final RepositorioVentas ventas;
    private final RepositorioCotizaciones cotizaciones;
    private final RepositorioConsecutivos consecutivos;
    private final RepositorioInventario inventario;
    private final RepositorioClientes clientes;
    private final ServicioClientes servicioClientes;
    private final ValidadorDePagos validador;
    private final ServicioSaldoAFavor saldos;
    private final Clock reloj;

    public RegistradorDeVenta(ServicioTurnos turnos, RepositorioVentas ventas, RepositorioCotizaciones cotizaciones,
                              RepositorioConsecutivos consecutivos, RepositorioInventario inventario,
                              RepositorioClientes clientes, ServicioClientes servicioClientes,
                              ValidadorDePagos validador, ServicioSaldoAFavor saldos, Clock reloj) {
        this.turnos = turnos;
        this.ventas = ventas;
        this.cotizaciones = cotizaciones;
        this.consecutivos = consecutivos;
        this.inventario = inventario;
        this.clientes = clientes;
        this.servicioClientes = servicioClientes;
        this.validador = validador;
        this.saldos = saldos;
        this.reloj = reloj;
    }

    /**
     * Registra una venta completa en una sola transacción: valida, calcula, cobra y descuenta inventario, o no
     * deja nada.
     *
     * @param pedida        lo que mandó la caja (líneas, pagos, cliente, descuento, domicilio, cotización)
     * @param autorizacion lo que un administrador ya autorizó con su PIN (descuento, encargo); se exige solo si
     *                      la venta lo necesita
     * @param encargosPermitidos si el plan de la empresa incluye los encargos. Si no, una línea que pida más de la
     *                      existencia se trata como una venta común y falla con el error de existencia de siempre
     * @return la venta registrada y si es la repetición de un reintento (misma clave de idempotencia)
     * @throws VentaInvalidaException              si algún dato no se puede cobrar
     * @throws ExistenciaInsuficienteException     si falta existencia y no se pidió un encargo
     * @throws SinTurnoAbiertoException            si el cajero no tiene turno abierto
     * @throws CotizacionNoConvertibleException    si la cotización ya no se puede convertir
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResultadoDeVenta registrar(SolicitudVenta pedida, Autorizacion autorizacion, boolean encargosPermitidos) {
        // 0. Contexto de la operación: empresa y cajero salen de la sesión (nunca del cuerpo) y la hora del reloj del servidor.
        // Después se normaliza la solicitud y se calcula su huella, que identifica «la misma carga» para la idempotencia.
        Integer empresa = ContextoEmpresa.empresaActual();
        Integer cajero = cajeroEnSesion();
        LocalDateTime ahora = Hoy.ahora(reloj);
        LocalDate hoy = Hoy.de(reloj);
        SolicitudVenta s = NormalizadorDeVenta.normalizar(pedida, hoy);
        String huella = NormalizadorDeVenta.huella(s);
        String clave = s.claveIdempotencia().toString();

        // 1. Las líneas repetidas ya vienen fusionadas y ordenadas por producto.
        // 2. El turno (FOR SHARE).
        Long turno = turnos.exigirTurnoAbierto();

        // 3. La cotización que se convierte (FOR UPDATE), si la venta convierte una: va después del turno y antes de los
        //    productos, y solo se mira que exista y sea de la empresa. Su estado se decide después de la clave.
        CotizacionBloqueada cotizacion = s.cotizacion() == null ? null
                : cotizaciones.bloquear(empresa, s.cotizacion().id())
                        .orElseThrow(() -> new RecursoNoEncontradoException(ServicioCotizaciones.COTIZACION_NO_EXISTE));

        // 4. Los productos, en orden ascendente de id.
        List<Integer> ids = s.lineas().stream().map(LineaSolicitada::productoId).toList();
        Map<Integer, ProductoBloqueado> productos = new HashMap<>();
        for (ProductoBloqueado p : ventas.bloquearProductos(empresa, ids)) {
            productos.put(p.id(), p);
        }
        if (productos.size() != ids.size()) {
            throw new RecursoNoEncontradoException("El producto no existe.");
        }

        // 5. La clave de idempotencia, con los bloqueos ya tomados: si la venta ya existe se devuelve sin revalidar
        //    la cotización, que ya estará convertida por esta misma venta.
        Optional<VentaPorClave> existente = ventas.buscarPorClave(empresa, clave);
        if (existente.isPresent()) {
            return repetida(empresa, existente.get(), huella);
        }

        // El estado de la cotización y su vencimiento se deciden antes de resolver el cliente (diseño §5.5, pasos 5 y 6):
        // una cotización ya convertida es un 409 aunque el cliente de la venta no exista.
        boolean preciosCongelados = cotizacion != null && validarEstadoDeLaCotizacion(cotizacion, s, hoy);

        // 6. El cliente y, si algún pago es con saldo a favor, la fila de su saldo (FOR UPDATE): va antes
        //    de cualquier consecutivo. Los medios se
        //    leen aquí una vez y el validador los reutiliza; una venta sin saldo no gana ninguna consulta.
        Cliente cliente = cliente(empresa, s.clienteId());
        // La cotización contra lo que ya se sabe de la venta: el cliente y las cantidades.
        if (cotizacion != null) {
            validarCotizacionContraLaVenta(cotizacion, s, cliente, productos);
        }
        // Un domicilio admite al Consumidor final (sin factura: se entrega a nombre de quien recibe); un cliente
        // identificado debe tener nombre e identificación. Los datos de entrega son los del domicilio, no los de la
        // ficha. Se mira antes de crear nada.
        Domicilio domicilio = s.domicilio();
        boolean contraEntrega = domicilio != null && domicilio.contraEntrega();
        String ciudadDelDomicilio = null;
        if (domicilio != null) {
            servicioClientes.exigirDatosDeDomicilio(cliente);
            ciudadDelDomicilio = ciudadDelDomicilio(empresa, domicilio);
        }
        Map<Integer, MedioDePago> medios = s.pagos().isEmpty() ? Map.of() : validador.medios(empresa, s.pagos());
        BigDecimal saldoDisponible = BigDecimal.ZERO;
        if (ValidadorDePagos.usaSaldo(medios, s.pagos())) {
            saldos.exigirIdentificado(cliente);
            saldoDisponible = saldos.bloquear(empresa, cliente.id());
        }

        // 7. El precio, con una sola consulta a la vista.
        List<LineaPedida> pedidas = lineasConPrecio(empresa, s, ids, preciosCongelados ? cotizacion : null);
        LineaVendible.toparSubtotal(pedidas);

        // La existencia y el encargo.
        List<Existencia> existencias = repartirExistencias(s, productos, autorizacion, encargosPermitidos);
        boolean hayEncargo = existencias.stream().anyMatch(e -> e.encargo() > 0);

        // El cálculo.
        VentaCalculada calculada = calcular(pedidas, s.descuentoTotal());
        if (calculada.tieneDescuento()) {
            autorizacion.exigir(ExcepcionAutorizable.DESCUENTO);
        }
        if (hayEncargo) {
            autorizacion.exigir(ExcepcionAutorizable.ENCARGO);
        }
        List<NuevaLinea> lineas = lineasAGuardar(calculada, productos, existencias, s);

        // Los pagos, contra los medios de la empresa. El contra entrega no trae ninguno: queda por cobrar.
        Validados pagos = contraEntrega
                ? sinPagos(calculada.total())
                : validador.validar(s.pagos(), calculada.total(), ValidadorDePagos.NO_SUMAN_EL_TOTAL, medios, true);
        // Lo que se paga con saldo no puede pasar de lo que hay (con la fila ya bloqueada): se decide antes
        // de tomar el consecutivo, que es lo último que se bloquea.
        saldos.exigirSuficiente(pagos.saldoUsado(), saldoDisponible);

        // La copia de los datos de la empresa de hoy (V48): una lectura sin bloqueo, antes del consecutivo para no
        // alargar el tiempo que se tiene. No toma la fila de la empresa: el orden global de bloqueos no cambia.
        CopiaDeEmpresa copiaDeLaEmpresa = ventas.copiaDeLaEmpresa(empresa);

        // 8. El consecutivo (FOR UPDATE), el último bloqueo antes de insertar.
        String consecutivo = "V-%08d".formatted(consecutivos.tomarSiguiente(empresa, TipoConsecutivo.VENTA));

        // 9. La venta, las líneas y los pagos, y después el kárdex.
        boolean usoAutorizacion = calculada.tieneDescuento() || hayEncargo;
        Integer autorizadaPor = usoAutorizacion ? autorizacion.administradorId() : null;
        Long ventaId;
        // Inserta la cabecera de la venta. Si otra petición con la misma clave ya la insertó, la base lo impide
        // con una clave única y aquí se traduce a una excepción propia en lugar de un 500.
        try {
            ventaId = ventas.insertarVenta(new NuevaVenta(empresa, consecutivo, cliente.id(), cajero, ahora, turno,
                    calculada.subtotal(), calculada.descuento(), calculada.iva(), calculada.inc(), hayEncargo,
                    autorizadaPor,
                    hayEncargo ? s.motivoEncargo() : null,
                    autorizadaPor != null && autorizadaPor.equals(cajero), clave, huella,
                    s.descuentoTotal() == null ? null : s.descuentoTotal().tipo(),
                    s.descuentoTotal() == null ? null : s.descuentoTotal().valor(), domicilio != null, contraEntrega,
                    copiaDeLaEmpresa, cotizacion == null ? null : cotizacion.id()));
        } catch (DuplicateKeyException e) {
            String mensaje = e.getMessage();
            if (mensaje != null && mensaje.contains(RepositorioVentas.CLAVE_UNICA_DE_IDEMPOTENCIA)) {
                throw new VentaDuplicadaException(e);
            }
            // La guarda última: con la cotización tomada FOR UPDATE no debería llegar aquí, pero si otra venta la
            // tiene ligada la respuesta es el 409 de siempre y no un 500.
            if (cotizacion != null && mensaje != null && mensaje.contains(RepositorioVentas.CLAVE_UNICA_DE_COTIZACION)) {
                throw CotizacionNoConvertibleException.yaConvertida(cotizacion.numero());
            }
            throw e;
        }
        // 9.a. La cotización que se convirtió queda marcada como CONVERTIDA, en la misma transacción que la venta.
        if (cotizacion != null) {
            cotizaciones.marcarConvertida(empresa, cotizacion.id());
        }
        // 9.b. Los datos de entrega, si es un domicilio.
        if (domicilio != null) {
            ventas.insertarDomicilio(empresa, ventaId, domicilio.direccion(), ciudadDelDomicilio, domicilio.telefono(),
                    domicilio.recibe());
        }
        // 9.c. Las líneas de la venta, con el precio, el costo y la utilidad de cada una.
        ventas.insertarLineas(empresa, ventaId, lineas);
        // 9.d. Los pagos (una venta contra entrega no trae ninguno) y, si se pagó con saldo a favor, su descuento del saldo.
        if (!pagos.pagos().isEmpty()) {
            ventas.insertarPagos(empresa, ventaId, turno, cajero, ahora, pagos.pagos());
        }
        if (pagos.saldoUsado().signum() > 0) {
            saldos.usar(empresa, cliente.id(), ventaId, pagos.saldoUsado(), saldoDisponible, ahora);
        }
        // 9.e. El kárdex: un egreso por cada producto vendido, con la existencia antes y después.
        List<Egreso> egresos = new ArrayList<>(existencias.size());
        for (Existencia e : existencias) {
            egresos.add(new Egreso(e.productoId(), e.cantidad(), e.anterior(), e.posterior(),
                    e.encargo() > 0 ? autorizacion.administradorId() : null));
        }
        inventario.registrarEgresos(empresa, cajero, consecutivo, egresos);

        // 10. La respuesta lleva lo que la caja necesita para el recibo: consecutivo, total, cambio y líneas.
        return new ResultadoDeVenta(new VentaRegistrada(ventaId, consecutivo, calculada.total(), pagos.cambio(),
                List.copyOf(calculada.lineas()), copiaDeLaEmpresa), false);
    }

    /**
     * La venta ya registrada con la clave de idempotencia de la solicitud, si la hay: la devuelve (el
     * 200 del reintento) o lanza el 409 de «la misma clave con otra carga». Es lo primero que hace la
     * fachada, antes de pedir un PIN y antes de mirar el turno o el día: un reintento de una venta
     * confirmada devuelve esa venta pase lo que pase después, y no cuenta un intento de PIN. Solo lee.
     * La comprobación bajo bloqueo de {@link #registrar} sigue siendo la que cubre la carrera.
     */
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public Optional<ResultadoDeVenta> siYaExiste(SolicitudVenta pedida) {
        Integer empresa = ContextoEmpresa.empresaActual();
        SolicitudVenta s = NormalizadorDeVenta.forma(pedida);
        String huella = NormalizadorDeVenta.huella(s);
        return ventas.buscarPorClave(empresa, s.claveIdempotencia().toString())
                .map(existente -> repetida(empresa, existente, huella));
    }

    /**
     * La venta que ya existe para esa clave, leída en una transacción nueva. La llama la fachada
     * cuando {@link #registrar} descartó la suya por una venta hermana con la misma clave.
     */
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public ResultadoDeVenta existente(SolicitudVenta pedida) {
        return siYaExiste(pedida).orElseThrow(() -> new IllegalStateException(
                "La venta de la clave de idempotencia no aparece después de que otra la confirmara."));
    }

    /**
     * Decide qué hacer con una clave de idempotencia ya usada: si la carga es la misma (misma huella) devuelve
     * la venta guardada marcada como repetida; si es otra, lanza el 409.
     */
    private ResultadoDeVenta repetida(Integer empresa, VentaPorClave existente, String huella) {
        if (!huella.equals(existente.huella())) {
            throw new ClaveDeIdempotenciaEnUsoException();
        }
        VentaRegistrada venta = ventas.leer(empresa, existente.ventaId()).orElseThrow(() -> new IllegalStateException(
                "La venta " + existente.ventaId() + " desapareció dentro de su propia transacción."));
        return new ResultadoDeVenta(venta, true);
    }

    // ------------------------------------------------------------ cliente

    /** El cliente de la venta; sin cliente indicado, el «Consumidor final» de la empresa. Un cliente indicado que no existe es un 404; si falta el Consumidor final de la empresa es un error interno. */
    private Cliente cliente(Integer empresa, Integer pedido) {
        if (pedido == null) {
            return clientes.buscarConsumidorFinal(empresa).orElseThrow(() -> new IllegalStateException(
                    "La empresa " + empresa + " no tiene su Consumidor final: ni el alta ni la V41 lo sembraron."));
        }
        return clientes.buscar(empresa, pedido)
                .orElseThrow(() -> new RecursoNoEncontradoException("El cliente no existe."));
    }

    /**
     * La ciudad del domicilio: la que se envió o, si vino vacía, la de la empresa («la ciudad cuando no
     * sea local», diseño §6). Sin ninguna de las dos es un 400, no una venta con la ciudad en blanco.
     */
    private String ciudadDelDomicilio(Integer empresa, Domicilio domicilio) {
        if (domicilio.ciudad() != null) {
            return domicilio.ciudad();
        }
        return clientes.ciudadDeLaEmpresa(empresa).map(String::trim).filter(c -> !c.isEmpty())
                .orElseThrow(() -> new DatosDeDomicilioIncompletosException(
                        "La ciudad del domicilio es obligatoria: no se envió y la empresa no tiene una por omisión."));
    }

    // ------------------------------------------------------------ cotización

    /**
     * Lo primero que se decide de la cotización ya tomada y con la clave de idempotencia ya revisada, en el orden del
     * diseño §5.5: su estado guardado (409) y su vencimiento frente a lo que la caja creía (409). Devuelve si se cobra
     * con los precios congelados: solo si la caja armó el total con ellos y la cotización sigue vigente HOY según el
     * reloj del servidor; el valor que manda el cliente nunca congela los precios de una vencida. Con
     * {@code preciosCongelados = false} se cobra a los precios de hoy, vigente o no.
     */
    private static boolean validarEstadoDeLaCotizacion(CotizacionBloqueada c, SolicitudVenta s, LocalDate hoy) {
        if ("CONVERTIDA".equals(c.estado())) {
            throw CotizacionNoConvertibleException.yaConvertida(c.numero());
        }
        if ("ANULADA".equals(c.estado())) {
            throw CotizacionNoConvertibleException.anulada(c.numero());
        }
        // Un estado que la aplicación nunca escribe (BORRADOR, VENCIDA) tampoco se cobra: 409 y no un 500 al marcarla.
        if (!"VIGENTE".equals(c.estado())) {
            throw CotizacionNoConvertibleException.noCobrable(c.numero());
        }
        boolean vigente = c.fechaVencimiento() == null || !c.fechaVencimiento().isBefore(hoy);
        boolean congelar = s.cotizacion().preciosCongelados();
        if (congelar && !vigente) {
            throw CotizacionNoConvertibleException.vencida();
        }
        return congelar;
    }

    /** Después del estado y con el cliente ya resuelto: el cliente de la venta (400) y las cantidades (400). */
    private static void validarCotizacionContraLaVenta(CotizacionBloqueada c, SolicitudVenta s, Cliente cliente,
                                                       Map<Integer, ProductoBloqueado> productos) {
        if (!c.clienteId().equals(cliente.id())) {
            throw new VentaInvalidaException("El cliente de la venta no es el de la cotización.");
        }
        for (LineaSolicitada l : s.lineas()) {
            LineaCongelada cotizada = c.lineas().get(l.productoId());
            if (cotizada != null && l.cantidad() > cotizada.cantidad()) {
                throw new VentaInvalidaException("La cotización tiene " + cotizada.cantidad() + " unidades de "
                        + productos.get(l.productoId()).nombre() + "; no se pueden vender más con sus precios.");
            }
        }
    }

    // ------------------------------------------------------------ precio

    /**
     * Las líneas con el precio del servidor. Con {@code congelada} (la cotización vigente que se cobra con sus
     * precios), cada línea de un producto cotizado usa lo congelado (precio, tarifa, tratamiento y clase del
     * impuesto: una cotización hecha antes de activar el INC se cobra con la clase IVA) aunque hoy
     * el producto no tenga regla de precio; los demás productos usan el de hoy. Un producto sin fila en la vista no
     * está activo y no se vende (RF-17), tenga o no precio congelado. Los montos los calcula {@code CalculoDeVenta},
     * con el redondeo por línea de siempre: no se copian los de la cotización.
     */
    private List<LineaPedida> lineasConPrecio(Integer empresa, SolicitudVenta s, List<Integer> ids,
                                              CotizacionBloqueada congelada) {
        Map<Integer, PrecioVigente> precios = new HashMap<>();
        for (PrecioVigente p : ventas.preciosVigentes(empresa, ids)) {
            precios.put(p.productoId(), p);
        }
        List<LineaPedida> pedidas = new ArrayList<>(s.lineas().size());
        for (LineaSolicitada l : s.lineas()) {
            PrecioVigente vigente = precios.get(l.productoId());
            LineaCongelada congeladaDelProducto = congelada == null ? null : congelada.lineas().get(l.productoId());
            if (vigente != null && congeladaDelProducto != null) {
                vigente = new PrecioVigente(l.productoId(), congeladaDelProducto.precioUnitario(),
                        congeladaDelProducto.tarifaIva(), congeladaDelProducto.tratamientoIva(),
                        congeladaDelProducto.claseImpuesto());
            }
            LineaPedida p = vigente == null ? null
                    : LineaVendible.de(l.productoId(), l.cantidad(), l.descuento(), vigente).orElse(null);
            if (p == null) {
                throw new VentaInvalidaException(NO_VENDIBLE);
            }
            pedidas.add(p);
        }
        return pedidas;
    }

    /**
     * Calcula subtotal, descuento, IVA y total con {@link CalculoDeVenta}. Un dato que el cálculo rechaza se
     * responde como venta inválida (400), no como error del servidor.
     */
    private static VentaCalculada calcular(List<LineaPedida> pedidas, Descuento total) {
        try {
            return CalculoDeVenta.calcular(pedidas, total);
        } catch (IllegalArgumentException e) {
            // Lo que el cálculo rechaza así ya se comprobó antes; si algo se cuela, es un dato que
            // no se puede cobrar y no un 500. Se registra solo la clase, nunca el dato.
            LOG.warn("El cálculo de la venta rechazó una solicitud que pasó la frontera: {}", e.getClass().getSimpleName());
            throw new VentaInvalidaException(IMPORTE_DESMEDIDO);
        }
    }

    // ------------------------------------------------------------ existencia y encargo

    /** Lo que se descuenta de un producto: cuánto sale, la existencia antes y después, y cuánto de eso es encargo. */
    private record Existencia(Integer productoId, int cantidad, int anterior, int posterior, int encargo) {}

    /**
     * Para cada línea, calcula la existencia que quedaría. Si queda negativa solo se admite como encargo
     * autorizado, con fecha de entrega y motivo, y sin pasar del piso permitido.
     */
    private List<Existencia> repartirExistencias(SolicitudVenta s, Map<Integer, ProductoBloqueado> productos,
                                                 Autorizacion autorizacion, boolean encargosPermitidos) {
        // Sin la función de encargos del plan no hay encargo, aunque la autorización lo cubriera: falta existencia
        // y se dice como siempre («No hay existencia suficiente»), no con un error de plan.
        boolean pideEncargo = encargosPermitidos && autorizacion.cubre().contains(ExcepcionAutorizable.ENCARGO);
        List<Existencia> repartidas = new ArrayList<>(s.lineas().size());
        // Por cada línea: existencia que quedaría y, si es negativa, validar que sea un encargo permitido.
        for (LineaSolicitada l : s.lineas()) {
            ProductoBloqueado p = productos.get(l.productoId());
            int cantidad = l.cantidad();
            int posterior = p.existencia() - cantidad;
            int encargo = 0;
            if (posterior < 0) {
                if (!pideEncargo) {
                    throw new ExistenciaInsuficienteException("No hay existencia suficiente de " + p.nombre() + ".");
                }
                if (posterior < PISO_EXISTENCIA) {
                    throw new ExistenciaInsuficienteException("La venta dejaría la existencia de " + p.nombre()
                            + " por debajo del límite permitido.");
                }
                if (l.entregaEstimada() == null) {
                    throw new VentaInvalidaException("Un encargo necesita la fecha estimada de entrega de cada producto.");
                }
                if (s.motivoEncargo() == null) {
                    throw new VentaInvalidaException("Un encargo necesita el motivo.");
                }
                encargo = cantidad - Math.max(p.existencia(), 0);
            }
            repartidas.add(new Existencia(p.id(), cantidad, p.existencia(), posterior, encargo));
        }
        return repartidas;
    }

    // ------------------------------------------------------------ lo que se guarda

    /**
     * Arma las líneas que se guardan: copia el precio y la tarifa calculados, toma el costo del producto
     * bloqueado y deriva la utilidad (base menos costo por cantidad).
     */
    private static List<NuevaLinea> lineasAGuardar(VentaCalculada calculada, Map<Integer, ProductoBloqueado> productos,
                                                   List<Existencia> existencias, SolicitudVenta s) {
        List<NuevaLinea> lineas = new ArrayList<>(calculada.lineas().size());
        for (int i = 0; i < calculada.lineas().size(); i++) {
            LineaCalculada c = calculada.lineas().get(i);
            Existencia e = existencias.get(i);
            BigDecimal costo = productos.get(c.productoId()).costo();
            BigDecimal utilidad = c.base().subtract(costo.multiply(BigDecimal.valueOf(c.cantidad())));
            if (utilidad.abs().compareTo(IMPORTE_MAXIMO) > 0) {
                throw new VentaInvalidaException(IMPORTE_DESMEDIDO);
            }
            lineas.add(new NuevaLinea(c.productoId(), c.cantidad(), c.precioUnitario(), costo, c.tarifaIva(),
                    c.tratamientoIva(), c.claseImpuesto(), c.subtotal(), c.descuento(), c.iva(),
                    utilidad.setScale(2, RoundingMode.HALF_UP),
                    e.encargo(), e.encargo() > 0 ? s.lineas().get(i).entregaEstimada() : null));
        }
        return lineas;
    }

    // ------------------------------------------------------------ pagos

    /** Lo que se cobra después: sin pagos y sin cambio, y con un total que se pueda cobrar. */
    private static Validados sinPagos(BigDecimal total) {
        if (total.signum() <= 0) {
            throw new VentaInvalidaException(TOTAL_POR_COBRAR_EN_CERO);
        }
        return new Validados(List.of(), BigDecimal.ZERO.setScale(2));
    }

    /** El id del usuario que hace la petición, tomado del contexto de seguridad. */
    private static Integer cajeroEnSesion() {
        return ContextoEmpresa.actual().map(UsuarioAutenticado::usuarioId).orElseThrow(() -> new IllegalStateException(
                "No hay usuario autenticado en el contexto. Revise la cadena de seguridad."));
    }
}

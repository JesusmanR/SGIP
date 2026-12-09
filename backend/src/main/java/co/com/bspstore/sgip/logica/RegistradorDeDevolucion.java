package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.Cliente;
import co.com.bspstore.sgip.api.dto.DevolucionRegistrada;
import co.com.bspstore.sgip.api.dto.MedioDePago;
import co.com.bspstore.sgip.api.dto.Reembolso;
import co.com.bspstore.sgip.api.dto.SolicitudDevolucion;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioClientes;
import co.com.bspstore.sgip.datos.RepositorioConsecutivos;
import co.com.bspstore.sgip.datos.RepositorioDevoluciones;
import co.com.bspstore.sgip.datos.RepositorioDevoluciones.DevolucionPorClave;
import co.com.bspstore.sgip.datos.RepositorioDevoluciones.DineroSinSaldo;
import co.com.bspstore.sgip.datos.RepositorioDevoluciones.NuevaDevolucion;
import co.com.bspstore.sgip.datos.RepositorioDevoluciones.VentaADevolver;
import co.com.bspstore.sgip.datos.RepositorioInventario;
import co.com.bspstore.sgip.datos.RepositorioInventario.Reingreso;
import co.com.bspstore.sgip.datos.RepositorioVentas;
import co.com.bspstore.sgip.datos.RepositorioVentas.ProductoBloqueado;
import co.com.bspstore.sgip.logica.devolucion.CalculoDeDevolucion;
import co.com.bspstore.sgip.logica.devolucion.CalculoDeDevolucion.LineaVendida;
import co.com.bspstore.sgip.logica.devolucion.CalculoDeDevolucion.Resultado;
import co.com.bspstore.sgip.logica.devolucion.CalculoDeDevolucion.UnidadesDevueltas;
import co.com.bspstore.sgip.modelo.TipoConsecutivo;
import co.com.bspstore.sgip.modelo.TipoMedio;
import co.com.bspstore.sgip.modelo.TipoMovimiento;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * La devolución o anulación de una venta dentro de UNA transacción (RF-68): reintegra la existencia,
 * deja el kárdex, reembolsa (a un medio o al saldo del cliente), actualiza la venta y la numera. Es el
 * bean transaccional que {@link ServicioDevoluciones} llama después de validar el PIN; son beans
 * distintos para que el proxy de Spring aplique la transacción.
 *
 * <h2>Orden de bloqueos (ADR-0030)</h2>
 *
 * <ol>
 *   <li>el <b>turno</b> del cajero, {@code FOR SHARE}, <b>sin fallar si no tiene</b>
 *       ({@link ServicioTurnos#intentarTurnoAbierto()}): solo hace falta si la devolución mueve dinero, y
 *       eso no se sabe hasta mirar la venta, que va después. Se toma siempre primero para no invertir el
 *       orden. Sin turno no hay fila que tomar: el resto del orden sigue igual;</li>
 *   <li>la <b>venta</b>, {@code FOR UPDATE}: dos devoluciones de la misma venta (o una devolución y el
 *       cobro contra entrega de esa venta) se ponen en fila aquí, y la segunda lee lo que la primera
 *       confirmó;</li>
 *   <li>los <b>productos</b> devueltos, por {@code producto_id} ascendente y con {@code FORCE INDEX (PRIMARY)};</li>
 *   <li>el <b>saldo del cliente</b>, si algún reembolso es a saldo;</li>
 *   <li>el <b>consecutivo</b> {@code DEVOLUCION}, el último antes de insertar;</li>
 *   <li>el <b>kárdex</b>.</li>
 * </ol>
 *
 * Todo lo que se puede decidir sin el consecutivo (qué se devuelve, cuánto vale, los reembolsos) se
 * decide antes, de modo que el consecutivo se tiene el menor tiempo posible.
 *
 * <h2>READ COMMITTED</h2>
 *
 * Como la venta: lo ya devuelto se lee <b>después</b> de bloquear la venta y, en READ COMMITTED, ve lo que
 * la devolución hermana confirmó mientras esta esperaba. Con REPEATABLE READ la instantánea podría ser
 * anterior al bloqueo y dos devoluciones pasarían de lo vendido.
 *
 * <h2>Idempotencia</h2>
 *
 * La clave de la solicitud se comprueba con la venta ya bloqueada: la petición hermana que esperó encuentra la
 * devolución de la primera y devuelve esa misma respuesta (la que se guardó entonces: el estado en que quedó la
 * venta y lo que quedó por cobrar). La misma clave con otra carga, o en otra venta, es un 409; esta última la
 * atrapa {@code uq_devoluciones_idempotencia} al insertar.
 *
 * <h2>El dinero</h2>
 *
 * <ul>
 *   <li>Venta {@code PAGADA}: los reembolsos suman exactamente lo que valen las unidades y la devolución
 *       se registra en el turno abierto de quien la hace, también si todo va al saldo. Sin turno:
 *       <ul>
 *         <li>un <b>vendedor</b> recibe el 409 {@link SinTurnoAbiertoException}, aunque autorice con el PIN
 *             de un administrador (cuenta el rol de quien hace la petición);</li>
 *         <li>un <b>administrador</b> puede devolver por tarjeta, transferencia o saldo a favor, o una mezcla:
 *             la devolución queda con {@code cierre_id} nulo, porque ningún efectivo sale de un cajón, y por eso
 *             ningún cierre de turno la cuenta;</li>
 *         <li>un administrador con algún reembolso en <b>efectivo</b> recibe el 409
 *             {@link TurnoRequeridoParaEfectivoException}.</li>
 *       </ul>
 *       Un turno que se abre mientras la devolución espera la venta no se queda con ella: se decide con el
 *       turno que se leyó al empezar.</li>
 *   <li>Venta {@code PENDIENTE} (contra entrega sin cobrar): no se pagó nada, no hay reembolso, no se exige
 *       turno y {@code cierre_id} queda nulo. Lo devuelto reduce lo que queda por cobrar; si ya no queda
 *       nada, la venta se anula.</li>
 * </ul>
 */
@Service
public class RegistradorDeDevolucion {

    static final String VENTA_NO_EXISTE = "La venta no existe.";
    static final String YA_ESTA_ANULADA = "La venta ya está anulada.";
    static final String NADA_QUE_DEVOLVER = "No queda nada por devolver en esta venta.";
    static final String SIN_DINERO_QUE_REEMBOLSAR = "Una venta por cobrar no tiene dinero que reembolsar.";
    static final String NO_SUMAN_EL_VALOR = "Los reembolsos deben sumar exactamente el valor devuelto.";
    static final String MEDIO_NO_DISPONIBLE = "El medio de pago no está disponible.";
    static final String SALDO_SOLO_VUELVE_COMO_SALDO =
            "Lo que el cliente pagó con saldo a favor solo se puede devolver como saldo a favor.";
    static final String CLAVE_EN_USO =
            "Esa clave de idempotencia ya registró otra devolución. Genera una clave nueva para una devolución distinta.";
    static final String SIN_REFERENCIA = "El reembolso con tarjeta o transferencia necesita su referencia.";

    private final ServicioTurnos turnos;
    private final RepositorioDevoluciones devoluciones;
    private final RepositorioVentas ventas;
    private final RepositorioConsecutivos consecutivos;
    private final RepositorioInventario inventario;
    private final RepositorioClientes clientes;
    private final ServicioSaldoAFavor saldos;
    private final Clock reloj;

    public RegistradorDeDevolucion(ServicioTurnos turnos, RepositorioDevoluciones devoluciones,
                                   RepositorioVentas ventas, RepositorioConsecutivos consecutivos,
                                   RepositorioInventario inventario, RepositorioClientes clientes,
                                   ServicioSaldoAFavor saldos, Clock reloj) {
        this.turnos = turnos;
        this.devoluciones = devoluciones;
        this.ventas = ventas;
        this.consecutivos = consecutivos;
        this.inventario = inventario;
        this.clientes = clientes;
        this.saldos = saldos;
        this.reloj = reloj;
    }

    /**
     * La devolución ya registrada con la clave de idempotencia de la solicitud, si la hay: la devuelve (el
     * 200 del reintento) o lanza el 409 de «la misma clave con otra carga». Es lo primero que hace la fachada,
     * antes de pedir un PIN y antes de mirar el turno: un reintento de una devolución confirmada devuelve esa
     * devolución pase lo que pase después, y no cuenta un intento de PIN. Solo lee. La comprobación bajo
     * bloqueo de {@link #registrar} sigue siendo la que cubre la carrera.
     */
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public Optional<ResultadoDeDevolucion> siYaExiste(SolicitudDevolucion normalizada) {
        return devoluciones.buscarPorClave(ContextoEmpresa.empresaActual(), normalizada.clave().toString())
                .map(existente -> repetida(ContextoEmpresa.empresaActual(), existente,
                        NormalizadorDeDevolucion.huella(normalizada)));
    }

    /** La devolución que ya existe con esa clave: la misma respuesta de entonces, o el 409 si la carga es otra. */
    private ResultadoDeDevolucion repetida(Integer empresa, DevolucionPorClave existente, String huella) {
        if (!huella.equals(existente.huella())) {
            throw new ClaveDeIdempotenciaEnUsoException(CLAVE_EN_USO);
        }
        List<Reembolso> reembolsos = devoluciones.reembolsosDe(empresa, existente.devolucionId()).stream()
                .map(r -> new Reembolso(r.medioId(), r.monto().setScale(0, RoundingMode.UNNECESSARY), r.referencia()))
                .toList();
        return new ResultadoDeDevolucion(new DevolucionRegistrada(existente.devolucionId(), existente.consecutivo(),
                existente.valorDevuelto().setScale(2, RoundingMode.UNNECESSARY),
                existente.reembolsado().setScale(2, RoundingMode.UNNECESSARY),
                existente.saldoPorCobrar().setScale(2, RoundingMode.UNNECESSARY), existente.estadoResultante(),
                reembolsos), true);
    }

    /**
     * Registra una devolución (parcial o total) de una venta en una sola transacción: valida lo que se
     * devuelve y los reembolsos, reingresa el inventario y deja la venta en su nuevo estado.
     *
     * @param s            lo que mandó la caja: venta, unidades, motivo, reembolsos y clave de idempotencia
     * @param autorizacion el PIN de administrador que respalda la devolución (siempre se exige)
     * @return la devolución registrada y si es la repetición de un reintento
     * @throws EstadoNoAdmiteLaOperacionException si la venta ya está anulada o no queda nada por devolver
     * @throws VentaInvalidaException             si los reembolsos no cuadran con lo devuelto
     * @throws SinTurnoAbiertoException           si no hay turno y quien devuelve no es administrador
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ResultadoDeDevolucion registrar(SolicitudDevolucion s, Autorizacion autorizacion) {
        // 0. Exige la autorización del administrador y toma el contexto: empresa y cajero de la sesión, hora del servidor.
        autorizacion.exigir(ExcepcionAutorizable.DEVOLUCION);
        Integer empresa = ContextoEmpresa.empresaActual();
        Integer cajero = cajeroEnSesion();
        LocalDateTime ahora = Hoy.ahora(reloj);

        // 1. El turno del cajero (FOR SHARE), si tiene. 2. La venta (FOR UPDATE).
        Optional<Long> turno = turnos.intentarTurnoAbierto();
        VentaADevolver venta = devoluciones.bloquearVenta(empresa, s.ventaId())
                .orElseThrow(() -> new RecursoNoEncontradoException(VENTA_NO_EXISTE));
        // La clave de idempotencia, con la venta ya bloqueada: la petición hermana que esperaba aquí encuentra la
        // devolución de la primera y la devuelve sin registrar otra. Va antes que el 409 de «ya anulada»: el
        // reintento de una anulación es la misma respuesta, no un conflicto.
        String clave = s.clave().toString();
        String huella = NormalizadorDeDevolucion.huella(s);
        Optional<DevolucionPorClave> yaRegistrada = devoluciones.buscarPorClave(empresa, clave);
        if (yaRegistrada.isPresent()) {
            return repetida(empresa, yaRegistrada.get(), huella);
        }
        // El 409 de «ya anulada» va antes que el 400 de «más de lo vendido»: contra una venta anulada
        // cualquier cantidad es lo mismo.
        if ("ANULADA".equals(venta.estado())) {
            throw new EstadoNoAdmiteLaOperacionException(YA_ESTA_ANULADA);
        }
        // Una venta contra entrega aún sin cobrar no tiene dinero que reembolsar: lo que se devuelve baja su saldo por cobrar.
        boolean porCobrar = "PENDIENTE".equals(venta.estadoPago());

        // Lo ya devuelto se lee con la venta bloqueada: en READ COMMITTED ve a la hermana que confirmó.
        // Se calcula cuánto vale lo que se devuelve, sin pasar de lo vendido menos lo ya devuelto antes.
        List<LineaVendida> lineas = devoluciones.lineasDeLaVenta(empresa, venta.ventaId());
        Resultado calculo = CalculoDeDevolucion.calcular(lineas, s.unidades());
        if (calculo.unidades().isEmpty()) {
            throw new EstadoNoAdmiteLaOperacionException(NADA_QUE_DEVOLVER);
        }

        // 3. Los reembolsos contra lo que valen las unidades y contra los medios de la empresa.
        List<Reembolso> reembolsos = s.reembolsos();
        BigDecimal reembolsado = BigDecimal.ZERO;
        BigDecimal aSaldo = BigDecimal.ZERO;
        boolean hayEfectivo = false;
        Cliente cliente = null;
        // Con dinero cobrado, los reembolsos deben cubrir exactamente el valor devuelto; si es por cobrar, no puede haber ninguno.
        if (porCobrar) {
            if (!reembolsos.isEmpty()) {
                throw new VentaInvalidaException(SIN_DINERO_QUE_REEMBOLSAR);
            }
        } else {
            Reembolsos validados = validarReembolsos(empresa, reembolsos, calculo.valor());
            reembolsos = validados.guardados();
            reembolsado = validados.total();
            aSaldo = validados.aSaldo();
            hayEfectivo = validados.hayEfectivo();
            // Si parte del reembolso va a saldo a favor, el cliente debe estar identificado (no el Consumidor final).
            if (aSaldo.signum() > 0) {
                cliente = clientes.buscar(empresa, venta.clienteId())
                        .orElseThrow(() -> new RecursoNoEncontradoException(VENTA_NO_EXISTE));
                saldos.exigirIdentificado(cliente);
            }
            // Lo que el cliente pagó con saldo a favor solo vuelve como saldo (ADR-0033): por los demás medios
            // no sale más de lo que entró por ellos, contando lo ya reembolsado antes. Con todo el reembolso a
            // saldo no hay nada que comprobar.
            BigDecimal porOtrosMedios = reembolsado.subtract(aSaldo);
            if (porOtrosMedios.signum() > 0) {
                DineroSinSaldo dinero = devoluciones.dineroSinSaldo(empresa, venta.ventaId());
                if (dinero.reembolsado().add(porOtrosMedios).compareTo(dinero.pagado()) > 0) {
                    throw new VentaInvalidaException(SALDO_SOLO_VUELVE_COMO_SALDO);
                }
            }
        }
        // Sin turno: sale dinero solo si lo hace un administrador, y nunca en efectivo.
        // Sin turno: solo el administrador devuelve, y nada que salga de un cajón (M4). El rol es el del usuario
        // en sesión, no el de quien autoriza con PIN: un vendedor con el PIN de un administrador sigue sin poder.
        if (reembolsado.signum() > 0 && turno.isEmpty()) {
            if (!ContextoEmpresa.esAdministrador()) {
                throw new SinTurnoAbiertoException();
            }
            if (hayEfectivo) {
                throw new TurnoRequeridoParaEfectivoException();
            }
        }

        // 4. Los productos devueltos, en orden ascendente de id.
        List<Integer> ids = calculo.unidades().stream().map(UnidadesDevueltas::productoId).toList();
        Map<Integer, ProductoBloqueado> productos = new HashMap<>();
        for (ProductoBloqueado p : ventas.bloquearProductos(empresa, ids)) {
            productos.put(p.id(), p);
        }
        if (productos.size() != ids.size()) {
            throw new RecursoNoEncontradoException("El producto no existe.");
        }

        // 5. El saldo del cliente: el abono lo suma y deja la fila tomada.
        if (aSaldo.signum() > 0) {
            saldos.abonar(empresa, cliente.id(), aSaldo);
        }

        // Cómo queda la venta y lo que queda por cobrar: se decide antes de insertar porque se guarda con la
        // devolución (el reintento responde lo mismo).
        BigDecimal devueltoAntes = lineas.stream().map(LineaVendida::yaDevuelto).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal porCobrarAhora = porCobrar
                ? ServicioDomicilios.saldoPorCobrar(venta.total(), devueltoAntes.add(calculo.valor()))
                : BigDecimal.ZERO;
        // El estado final: sin unidades vendidas por devolver, o sin nada por cobrar, la venta queda ANULADA; si no, DEVUELTA_PARCIAL.
        // Sin unidades por devolver, o sin nada por cobrar, la venta queda anulada.
        boolean anulada = calculo.unidadesQueQuedan() == 0 || (porCobrar && porCobrarAhora.signum() == 0);
        String estadoPago = porCobrar && anulada ? "ANULADA" : venta.estadoPago();
        String estado = anulada ? "ANULADA" : "DEVUELTA_PARCIAL";
        BigDecimal porCobrarRespondido = anulada ? BigDecimal.ZERO.setScale(2)
                : porCobrarAhora.setScale(2, RoundingMode.UNNECESSARY);

        // 6. El consecutivo (FOR UPDATE), el último bloqueo antes de insertar.
        String consecutivo = "D-%08d".formatted(consecutivos.tomarSiguiente(empresa, TipoConsecutivo.DEVOLUCION));

        // 7. La devolución, sus ítems y reembolsos, el abono, el kárdex y el estado de la venta.
        Long devolucionId;
        try {
            devolucionId = devoluciones.insertarDevolucion(new NuevaDevolucion(empresa, consecutivo, venta.ventaId(),
                    s.motivo(), autorizacion.administradorId(), cajero, reembolsado.signum() > 0 ? turno.orElse(null) : null,
                    ahora, clave, huella, estado, porCobrarRespondido));
        // Si el choque es por la clave única de idempotencia, la clave pertenece a otra devolución: 409.
        } catch (DuplicateKeyException e) {
            // La misma clave ya registró una devolución de OTRA venta (la de esta venta se vio arriba): otra carga.
            if (e.getMessage() != null && e.getMessage().contains(RepositorioDevoluciones.CLAVE_UNICA_DE_IDEMPOTENCIA)) {
                throw new ClaveDeIdempotenciaEnUsoException(CLAVE_EN_USO);
            }
            throw e;
        }
        // 7.a. Los ítems devueltos.
        devoluciones.insertarItems(empresa, devolucionId, calculo.unidades());
        // 7.b. Los reembolsos (por medio de pago).
        if (!reembolsos.isEmpty()) {
            devoluciones.insertarReembolsos(empresa, devolucionId, reembolsos);
        }
        // 7.c. El abono al saldo a favor del cliente, si lo hubo.
        if (aSaldo.signum() > 0) {
            saldos.registrarAbono(empresa, cliente.id(), devolucionId, aSaldo, ahora);
        }
        // 7.d. El kárdex: cada unidad devuelta vuelve al inventario con la existencia antes y después.
        List<Reingreso> reingresos = new ArrayList<>(calculo.unidades().size());
        for (UnidadesDevueltas u : calculo.unidades()) {
            int anterior = productos.get(u.productoId()).existencia();
            reingresos.add(new Reingreso(u.productoId(), u.cantidad(), anterior,
                    TipoMovimiento.DEVOLUCION.saldoTras(anterior, u.cantidad())));
        }
        inventario.registrarReingresos(empresa, cajero, consecutivo, reingresos);

        // 7.e. La venta pasa a su nuevo estado.
        devoluciones.actualizarVenta(empresa, venta.ventaId(), estado, estadoPago);

        // 8. La respuesta con los totales para que la caja muestre el comprobante.
        return new ResultadoDeDevolucion(new DevolucionRegistrada(devolucionId, consecutivo, calculo.valor(),
                reembolsado.setScale(2), porCobrarRespondido, estado, List.copyOf(reembolsos)), false);
    }

    // ------------------------------------------------------------ reembolsos

    /**
     * Los reembolsos como se guardan, lo que suman, lo que de ellos va al saldo del cliente y si alguno sale
     * en efectivo (del cajón de un turno). El tipo sale del medio que ya se cargó para validarlos.
     */
    private record Reembolsos(List<Reembolso> guardados, BigDecimal total, BigDecimal aSaldo, boolean hayEfectivo) {}

    /**
     * Que cada reembolso vaya a un medio de la empresa que se pueda usar (activo, o el de sistema «Saldo a
     * favor»), que el de tarjeta o transferencia traiga su referencia (se hizo por fuera) y que sumen
     * exactamente lo devuelto. El de saldo se guarda sin referencia.
     */
    private Reembolsos validarReembolsos(Integer empresa, List<Reembolso> pedidos, BigDecimal valor) {
        Map<Integer, MedioDePago> medios = new HashMap<>();
        if (!pedidos.isEmpty()) {
            for (MedioDePago m : ventas.mediosPorId(empresa, pedidos.stream().map(Reembolso::medioId).distinct().toList())) {
                medios.put(m.id(), m);
            }
        }
        List<Reembolso> guardados = new ArrayList<>(pedidos.size());
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal aSaldo = BigDecimal.ZERO;
        boolean hayEfectivo = false;
        for (Reembolso r : pedidos) {
            MedioDePago medio = medios.get(r.medioId());
            if (medio == null || (!medio.activo() && !medio.tipo().esDeSistema())) {
                throw new VentaInvalidaException(MEDIO_NO_DISPONIBLE);
            }
            if ((medio.tipo() == TipoMedio.TARJETA || medio.tipo() == TipoMedio.TRANSFERENCIA) && r.referencia() == null) {
                throw new VentaInvalidaException(SIN_REFERENCIA);
            }
            total = total.add(r.monto());
            hayEfectivo |= medio.tipo() == TipoMedio.EFECTIVO;
            if (medio.tipo() == TipoMedio.SALDO_A_FAVOR) {
                aSaldo = aSaldo.add(r.monto());
                guardados.add(new Reembolso(r.medioId(), r.monto(), null));
            } else {
                guardados.add(r);
            }
        }
        if (total.compareTo(valor) != 0) {
            throw new VentaInvalidaException(NO_SUMAN_EL_VALOR);
        }
        return new Reembolsos(List.copyOf(guardados), total.setScale(2, RoundingMode.UNNECESSARY),
                aSaldo.setScale(2, RoundingMode.UNNECESSARY), hayEfectivo);
    }

    /** El id del usuario que hace la petición, tomado del contexto de seguridad. */
    private static Integer cajeroEnSesion() {
        return ContextoEmpresa.actual().map(UsuarioAutenticado::usuarioId).orElseThrow(() -> new IllegalStateException(
                "No hay usuario autenticado en el contexto. Revise la cadena de seguridad."));
    }
}

package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.api.dto.VentaRegistrada;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Registrar una venta en el mostrador (RF-41): la fachada. <b>No es transaccional</b>: valida la
 * forma de la solicitud, deduce de la carga qué excepciones hay que autorizar, valida el PIN del
 * administrador y solo entonces llama a {@link RegistradorDeVenta}, que abre la transacción de la
 * venta. Son dos beans para que el proxy aplique la transacción, y la autorización va antes por una
 * razón de fondo (ADR-0032): {@link ServicioAutorizacion#autorizar} corre en su propia transacción y
 * deja contados los intentos aunque la venta se revierta.
 *
 * <h2>La guardia</h2>
 *
 * La autorización se llama sin que el hilo tenga una transacción abierta, y por tanto sin tener
 * bloqueada ni referenciada por una clave foránea la fila de {@code usuarios} del vendedor o del
 * administrador. Si la tuviera, la transacción de dentro esperaría a la de fuera hasta el tiempo
 * límite de InnoDB y el intento no se contaría. Llamar a este servicio desde una transacción es un
 * error de programación, no un dato del usuario, y falla en el acto con {@link IllegalStateException}.
 */
@Service
public class ServicioVentas {

    private final ServicioAutorizacion autorizacion;
    private final RegistradorDeVenta registrador;
    private final ValidadorDePlan planes;
    private final Clock reloj;

    public ServicioVentas(ServicioAutorizacion autorizacion, RegistradorDeVenta registrador,
                          ValidadorDePlan planes, Clock reloj) {
        this.autorizacion = autorizacion;
        this.registrador = registrador;
        this.planes = planes;
        this.reloj = reloj;
    }

    /** Registra la venta y devuelve solo la venta registrada, sin distinguir si fue un reintento. */
    public VentaRegistrada registrar(SolicitudVenta solicitud) {
        return procesar(solicitud).venta();
    }

    /**
     * La venta y si ya existía: un reintento con la misma clave de idempotencia devuelve la venta
     * registrada (200) en lugar de crear otra (201).
     */
    public ResultadoDeVenta procesar(SolicitudVenta solicitud) {
        // 1. Guardia de programación: esta fachada no puede ejecutarse dentro de una transacción.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Registrar una venta no puede llamarse dentro de una transacción: "
                    + "el PIN se valida en su propia transacción antes de abrir la de la venta.");
        }
        // La forma primero (la huella la necesita), el reintento después y solo entonces lo que
        // depende del día, del turno o del PIN: una venta ya registrada cuya respuesta se perdió se
        // devuelve aunque el turno se haya cerrado, el PIN no venga o la fecha de entrega ya sea de ayer.
        // 2. Si la clave de idempotencia ya registró esta venta, se devuelve esa y no se hace nada más.
        SolicitudVenta enSuForma = NormalizadorDeVenta.forma(solicitud);
        Optional<ResultadoDeVenta> yaRegistrada = registrador.siYaExiste(enSuForma);
        if (yaRegistrada.isPresent()) {
            return yaRegistrada.get();
        }
        // 2b. Un domicilio es del plan Crece. Va después del reintento y nunca antes: una venta con domicilio ya
        //     registrada cuando el plan lo incluía se devuelve tal cual aunque el plan haya bajado desde entonces.
        //     Se rechaza antes de pedir ningún PIN, y solo se consulta el plan si la venta lo pide: una venta
        //     normal no cuesta ninguna lectura más.
        if (enSuForma.domicilio() != null) {
            planes.exigir(ContextoEmpresa.empresaActual(), Funcion.DOMICILIOS);
        }
        // 3. Con el día de hoy se normalizan las fechas y se deduce qué excepciones (descuento, encargo) hay que autorizar.
        SolicitudVenta normalizada = NormalizadorDeVenta.fechas(enSuForma, Hoy.de(reloj));
        Set<ExcepcionAutorizable> necesarias = excepcionesNecesarias(normalizada);
        // Los encargos son del plan Crece, pero sin ellos no se responde PLAN_NO_INCLUYE: para el cajero es el mismo
        // caso de siempre, «no hay existencia». Se avisa al registrador (que es quien conoce la existencia) para que
        // no admita el encargo, y no se pide el PIN de una excepción que no puede darse.
        boolean encargosPermitidos = true;
        if (necesarias.contains(ExcepcionAutorizable.ENCARGO)) {
            encargosPermitidos = planes.incluye(ContextoEmpresa.empresaActual(), Funcion.ENCARGOS);
            if (!encargosPermitidos) {
                necesarias.remove(ExcepcionAutorizable.ENCARGO);
            }
        }
        // Sin nada que autorizar no se abre la transacción independiente de la autorización.
        // 4. Si hay algo que autorizar, se valida el PIN del administrador en su propia transacción.
        Autorizacion autorizada = necesarias.isEmpty()
                ? new Autorizacion(null, necesarias)
                : autorizacion.autorizar(normalizada.autorizacion(), necesarias);
        // 5. Se abre la transacción de la venta y se registra.
        try {
            return registrador.registrar(normalizada, autorizada, encargosPermitidos);
        } catch (VentaDuplicadaException e) {
            // Otra petición con la misma clave confirmó primero: su venta es la respuesta.
            return registrador.existente(normalizada);
        }
    }

    /**
     * Lo que la carga pide autorizar: un descuento (de línea o sobre toda la compra), un encargo
     * (cualquier fecha de entrega o el motivo).
     */
    private static Set<ExcepcionAutorizable> excepcionesNecesarias(SolicitudVenta s) {
        Set<ExcepcionAutorizable> necesarias = EnumSet.noneOf(ExcepcionAutorizable.class);
        if (s.descuentoTotal() != null || s.lineas().stream().anyMatch(l -> l.descuento() != null)) {
            necesarias.add(ExcepcionAutorizable.DESCUENTO);
        }
        if (s.motivoEncargo() != null || s.lineas().stream().anyMatch(l -> l.entregaEstimada() != null)) {
            necesarias.add(ExcepcionAutorizable.ENCARGO);
        }
        return necesarias;
    }
}

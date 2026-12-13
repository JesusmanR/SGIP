package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.InformeInventario;
import co.com.bspstore.sgip.api.dto.InformePendientes;
import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import co.com.bspstore.sgip.logica.ValidadorDePlan;
import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.EstadoDeReposicion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import co.com.bspstore.sgip.logica.informes.ServicioInformeInventario;
import co.com.bspstore.sgip.logica.informes.ServicioInformePendientes;
import co.com.bspstore.sgip.logica.informes.ServicioInformeSinMovimiento;
import co.com.bspstore.sgip.logica.informes.ServicioInformeVentas;
import co.com.bspstore.sgip.modelo.Funcion;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Los informes de la empresa (RF-57, RF-58, RF-59, RF-69).
 *
 * Solo el administrador de la empresa: el inventario valorizado, las ventas netas y lo que no rota son datos
 * de gestión que un vendedor no necesita para vender y un cliente no debe ver (RN-17). El
 * {@code @PreAuthorize} va en la clase para que una ruta nueva no pueda quedar abierta por olvido. Los
 * informes son de lectura: una empresa en modo consulta los ve y los descarga.
 *
 * Rutas: {@code GET /api/v1/informes/<informe>} y {@code GET /api/v1/informes/<informe>/excel}.
 *
 * El {@code tamano} que no se pide llega como 0 y el servicio pone el de por omisión (50, ver
 * {@code ParametrosComunes}): el 50 vive en un solo lugar.
 */
@RestController
@RequestMapping("/api/v1/informes")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class InformesControlador {

    /** Más que esto no es un código ni un nombre: es un error o un abuso, y se corta antes de la base. */
    static final int LARGO_MAXIMO_DE_LA_BUSQUEDA = 100;

    private final ServicioInformeInventario inventario;
    private final ServicioInformeSinMovimiento sinMovimiento;
    private final ServicioInformeVentas ventasNetas;
    private final ServicioInformePendientes pendientes;
    private final ValidadorDePlan planes;

    public InformesControlador(ServicioInformeInventario inventario, ServicioInformeSinMovimiento sinMovimiento,
                               ServicioInformeVentas ventasNetas, ServicioInformePendientes pendientes,
                               ValidadorDePlan planes) {
        this.inventario = inventario;
        this.sinMovimiento = sinMovimiento;
        this.ventasNetas = ventasNetas;
        this.pendientes = pendientes;
        this.planes = planes;
    }

    /**
     * El inventario valorizado: los totales, la sección de lo vendido sin existencia y una página de la
     * tabla. {@code tamano} por omisión es 50 y el máximo 200; {@code categoriaId} y {@code q} (código o
     * nombre) son filtros opcionales.
     */
    @GetMapping("/inventario-valorizado")
    public InformeInventario inventarioValorizado(
            @RequestParam(required = false) Integer categoriaId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "0") int tamano) {
        buscarConLargoValido(q);
        return inventario.pagina(categoriaId, q, pagina, tamano);
    }

    /**
     * El mismo informe como .xlsx, completo y sin paginar. Se escribe directamente en la respuesta, en el
     * hilo de la petición, y las cabeceras de descarga salen con el primer byte (ver {@link Descarga}): si la
     * lectura de la base falla antes, el manejador de errores contesta su problema normal.
     */
    @GetMapping("/inventario-valorizado/excel")
    public void inventarioValorizadoExcel(
            @RequestParam(required = false) Integer categoriaId,
            @RequestParam(required = false) String q,
            HttpServletResponse respuesta) throws IOException {
        exigirElExcel();
        buscarConLargoValido(q);
        Descarga salida = new Descarga(respuesta, inventario.nombreDeArchivo());
        inventario.escribirExcel(categoriaId, q, salida);
        salida.aplicarCabeceras();
    }

    /**
     * Los productos sin movimiento (RF-58): los que están en bodega y no se vendieron entre {@code desde} y
     * {@code hasta} (ambas incluidas, {@code yyyy-MM-dd}; por omisión, los últimos 90 días hasta hoy). Un
     * período mal escrito, invertido o de más de un año es un 400. {@code tamano} por omisión es 50 y el
     * máximo 200.
     */
    @GetMapping("/sin-movimiento")
    public InformeSinMovimiento sinMovimiento(
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(required = false) Integer categoriaId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "0") int tamano) {
        Periodo periodo = sinMovimiento.periodo(desde, hasta);
        return sinMovimiento.pagina(periodo, categoriaId, pagina, tamano);
    }

    /** El mismo informe como .xlsx, completo y sin paginar. El período se valida antes de abrir la descarga. */
    @GetMapping("/sin-movimiento/excel")
    public void sinMovimientoExcel(
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(required = false) Integer categoriaId,
            HttpServletResponse respuesta) throws IOException {
        exigirElExcel();
        Periodo periodo = sinMovimiento.periodo(desde, hasta);
        Descarga salida = new Descarga(respuesta, sinMovimiento.nombreDeArchivo(periodo));
        sinMovimiento.escribirExcel(periodo, categoriaId, salida);
        salida.aplicarCabeceras();
    }

    /**
     * Las ventas netas (RF-59): lo vendido, lo devuelto y lo que queda entre {@code desde} y {@code hasta}
     * (ambas incluidas, {@code yyyy-MM-dd}; por omisión, del primer día del mes a hoy), agrupado por
     * {@code agrupar = producto | vendedor} (por omisión, producto). Un período mal escrito, invertido o de
     * más de un año, o un {@code agrupar} desconocido, es un 400. {@code tamano} por omisión es 50 y el
     * máximo 200.
     */
    @GetMapping("/ventas-netas")
    public InformeVentas ventasNetas(
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String agrupar,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "0") int tamano) {
        Agrupacion agrupacion = Agrupacion.de(agrupar);
        Periodo periodo = ventasNetas.periodo(desde, hasta);
        return ventasNetas.pagina(periodo, agrupacion, pagina, tamano);
    }

    /** El mismo informe como .xlsx, completo y sin paginar. El período y la agrupación se validan antes de abrir la descarga. */
    @GetMapping("/ventas-netas/excel")
    public void ventasNetasExcel(
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(required = false) String agrupar,
            HttpServletResponse respuesta) throws IOException {
        exigirElExcel();
        Agrupacion agrupacion = Agrupacion.de(agrupar);
        Periodo periodo = ventasNetas.periodo(desde, hasta);
        Descarga salida = new Descarga(respuesta, ventasNetas.nombreDeArchivo(periodo));
        ventasNetas.escribirExcel(periodo, agrupacion, salida);
        salida.aplicarCabeceras();
    }

    /**
     * Los pendientes de reposición (RF-69): los encargos que faltan por reponer ({@code estado = PENDIENTE}, por
     * omisión) o que ya llegaron ({@code LLEGO}), de la venta más antigua a la más reciente. Un {@code estado}
     * desconocido es un 400. {@code tamano} por omisión es 50 y el máximo 200.
     */
    @GetMapping("/pendientes-reposicion")
    public InformePendientes pendientesReposicion(
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "0") int tamano) {
        EstadoDeReposicion filtro = EstadoDeReposicion.de(estado);
        return pendientes.pagina(filtro, pagina, tamano);
    }

    /** El mismo informe como .xlsx, completo y sin paginar. El estado se valida antes de abrir la descarga. */
    @GetMapping("/pendientes-reposicion/excel")
    public void pendientesReposicionExcel(
            @RequestParam(required = false) String estado,
            HttpServletResponse respuesta) throws IOException {
        exigirElExcel();
        EstadoDeReposicion filtro = EstadoDeReposicion.de(estado);
        Descarga salida = new Descarga(respuesta, pendientes.nombreDeArchivo());
        pendientes.escribirExcel(filtro, salida);
        salida.aplicarCabeceras();
    }

    /**
     * Las descargas en Excel son de los planes Crece y Pro. Va lo primero de cada una, antes de validar el
     * período y de abrir la {@link Descarga}: un 403 no debe depender de que los filtros sean válidos, y no se
     * escribe ni un byte. Las consultas en pantalla (JSON) no pasan por aquí: la gráfica del Panel las usa en
     * todos los planes.
     */
    private void exigirElExcel() {
        planes.exigir(ContextoEmpresa.empresaActual(), Funcion.INFORMES);
    }

    /** Rechaza con 400 una búsqueda de más de 100 caracteres, antes de llegar a la base. */
    private static void buscarConLargoValido(String q) {
        if (q != null && q.length() > LARGO_MAXIMO_DE_LA_BUSQUEDA) {
            throw new FiltroInvalidoException(
                    "La búsqueda no puede pasar de " + LARGO_MAXIMO_DE_LA_BUSQUEDA + " caracteres.");
        }
    }
}

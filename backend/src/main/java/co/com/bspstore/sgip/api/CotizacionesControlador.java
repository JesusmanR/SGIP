package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.api.dto.PaginaDeCotizaciones;
import co.com.bspstore.sgip.api.dto.SolicitudAnulacion;
import co.com.bspstore.sgip.api.dto.SolicitudCotizacion;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.CotizacionPdf;
import co.com.bspstore.sgip.logica.LogoDeEmpresa;
import co.com.bspstore.sgip.logica.ServicioCotizaciones;
import co.com.bspstore.sgip.logica.ServicioEmpresa;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.awt.image.BufferedImage;
import java.util.Optional;

/**
 * Las cotizaciones (RF-37). Las usan el administrador y el vendedor; el cliente y el super administrador reciben
 * 403.
 *
 * <ul>
 *   <li>{@code POST}: crea una cotización con los precios de hoy, que el servidor toma de la vista de precios y
 *       congela. 201 con la cotización completa. No hace falta turno abierto: no mueve dinero ni inventario.</li>
 *   <li>{@code GET}: la lista paginada de la empresa, la más reciente primero. {@code estado} (VIGENTE, VENCIDA,
 *       CONVERTIDA o ANULADA) y {@code q} (número, o nombre o identificación del cliente) filtran;
 *       {@code pagina} empieza en 0 y {@code tamano} vale 20 si no se pide, con 100 como máximo.</li>
 *   <li>{@code GET /{id}}: la cotización con sus líneas. 404 si no es de la empresa de la sesión. Una vencida trae
 *       además el precio de hoy de cada línea.</li>
 *   <li>{@code GET /numero/{numero}}: lo mismo, por número escrito como sea ({@code 12}, {@code cot-12},
 *       {@code COT-00000012}). 404 si no existe en la empresa.</li>
 *   <li>{@code POST /{id}/anulacion}: anula una vigente o vencida con un motivo. La puede anular el administrador o
 *       el vendedor que la creó (403 si no); una anulada o convertida es un 409.</li>
 *   <li>{@code GET /{id}/pdf} (RF-39): la cotización en PDF carta, como adjunto
 *       {@code cotizacion-COT-00000012.pdf}. Las mismas reglas que el detalle: 404 si no es de la empresa de la
 *       sesión. Una empresa en modo consulta también lo descarga: es una lectura. Lleva el logo actual de la empresa
 *       si lo tiene.</li>
 * </ul>
 *
 * La empresa y el usuario salen de la sesión; el cuerpo nunca los trae.
 */
@RestController
@RequestMapping("/api/v1/cotizaciones")
@PreAuthorize("hasAnyRole('ADMINISTRADOR', 'VENDEDOR')")
public class CotizacionesControlador {

    private final ServicioCotizaciones servicio;
    private final ServicioEmpresa empresa;
    private final CotizacionPdf pdf;
    private final LogoDeEmpresa logo;

    public CotizacionesControlador(ServicioCotizaciones servicio, ServicioEmpresa empresa, CotizacionPdf pdf,
                                  LogoDeEmpresa logo) {
        this.servicio = servicio;
        this.empresa = empresa;
        this.pdf = pdf;
        this.logo = logo;
    }

    /** Crea una cotización con los precios de hoy; 201 con el detalle completo. */
    @PostMapping
    public ResponseEntity<CotizacionDetalle> crear(@Valid @RequestBody SolicitudCotizacion solicitud) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(servicio.crear(ContextoEmpresa.empresaActual(), usuarioActual(), solicitud));
    }

    /** Lista paginada de cotizaciones de la empresa, con filtros opcionales de estado y texto. */
    @GetMapping
    public PaginaDeCotizaciones lista(@RequestParam(required = false) String estado,
                                      @RequestParam(required = false) String q,
                                      @RequestParam(defaultValue = "0") int pagina,
                                      @RequestParam(defaultValue = "20") int tamano) {
        return servicio.listar(ContextoEmpresa.empresaActual(), estado, q, pagina, tamano);
    }

    /** Una cotización con sus líneas por identificador. */
    @GetMapping("/{id}")
    public CotizacionDetalle detalle(@PathVariable Long id) {
        return servicio.detalle(ContextoEmpresa.empresaActual(), id);
    }

    /** Una cotización por su número, escrito como sea ({@code 12}, {@code cot-12}, {@code COT-00000012}). */
    @GetMapping("/numero/{numero}")
    public CotizacionDetalle porNumero(@PathVariable String numero) {
        return servicio.porNumero(ContextoEmpresa.empresaActual(), numero);
    }

    /**
     * El PDF no lleva {@code produces}: si lo llevara, un {@code Accept} que no lo admita convertiría en 406 los
     * errores, que son JSON ({@code ManejadorErrores}). Se lee la cotización y los datos de la empresa, cada uno en
     * su transacción de solo lectura, y el PDF se arma después, sin una conexión de la base ocupada. El logo es el de
     * la empresa de la sesión, que es la de la cotización; si falta o no se puede leer, el PDF sale sin él. El nombre
     * del archivo sale del número guardado, nunca de un texto del usuario. Nada se guarda en caché.
     */
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        // 1. Leer la cotización (de la empresa de la sesión), los datos de la empresa para el encabezado y su logo.
        CotizacionDetalle cotizacion = servicio.detalle(ContextoEmpresa.empresaActual(), id);
        EmpresaResumen datosDeLaEmpresa = empresa.resumen();
        Optional<BufferedImage> logoDeLaEmpresa = logo.deLaEmpresaActual();
        // 2. Armar el PDF ya fuera de las transacciones y devolverlo como adjunto, sin caché.
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("cotizacion-" + cotizacion.numero() + ".pdf")
                                .build().toString())
                .cacheControl(CacheControl.noStore())
                .body(pdf.generar(cotizacion, datosDeLaEmpresa, logoDeLaEmpresa));
    }

    /** Anula una cotización con un motivo; solo el administrador o quien la creó (la lógica lo comprueba). */
    @PostMapping("/{id}/anulacion")
    public CotizacionDetalle anular(@PathVariable Long id, @Valid @RequestBody SolicitudAnulacion solicitud) {
        return servicio.anular(ContextoEmpresa.empresaActual(), usuarioActual(), ContextoEmpresa.esAdministrador(), id,
                solicitud.motivo());
    }

    /** El identificador del usuario de la sesión; falla si no hay nadie autenticado (error de configuración). */
    private static Integer usuarioActual() {
        return ContextoEmpresa.actual().map(UsuarioAutenticado::usuarioId).orElseThrow(() ->
                new IllegalStateException("No hay usuario autenticado en el contexto. Revise la cadena de seguridad."));
    }
}

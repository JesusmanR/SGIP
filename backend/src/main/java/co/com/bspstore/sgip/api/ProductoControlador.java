package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.PaginaDeProductos;
import co.com.bspstore.sgip.api.dto.ProductoEnCatalogo;
import co.com.bspstore.sgip.api.dto.ProductoParaVenta;
import co.com.bspstore.sgip.api.dto.SolicitudEdicionProducto;
import co.com.bspstore.sgip.api.dto.SolicitudProducto;
import co.com.bspstore.sgip.api.dto.VistaDeProducto;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.RecursoNoEncontradoException;
import co.com.bspstore.sgip.logica.ServicioProducto;
import co.com.bspstore.sgip.logica.ServicioProducto.PaginaDelCatalogo;
import co.com.bspstore.sgip.modelo.Producto;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Catálogo de productos (pantallas P-03, P-04, P-05 y P-10): listar, ver, buscar por código de barras, crear y editar.
 *
 * Capa HTTP sobre {@code ServicioProducto}. La empresa sale de la sesión. Lo que cambia según el rol es la forma de la
 * respuesta: el administrador recibe {@link ProductoEnCatalogo} (con costo y proveedor) y cualquier otro rol recibe
 * {@link ProductoParaVenta}, que nunca los trae. Crear y editar son solo del administrador.
 */
@RestController
@RequestMapping("/api/v1/productos")
public class ProductoControlador {

    private static final String ROL_ADMINISTRADOR = "ADMINISTRADOR";

    private final ServicioProducto servicio;

    public ProductoControlador(ServicioProducto servicio) {
        this.servicio = servicio;
    }

    /**
     * Lista corta para los buscadores; la pantalla P-03 usa {@code /productos/lista}. Devuelve precios, no solo datos del producto.
     *
     * Los cuatro filtros son opcionales y se combinan entre sí (RF-16).
     *
     * El costo y el proveedor son del administrador. Filtrar por proveedor
     * también lo es: aunque la respuesta no lo muestre, «los productos de
     * este proveedor» dice a quién se le compra cada cosa.
     */
    @GetMapping
    public List<VistaDeProducto> listar(@RequestParam(required = false) String busqueda,
                                        @RequestParam(required = false) Integer categoria,
                                        @RequestParam(required = false) Integer proveedor,
                                        @RequestParam(required = false) String estado,
                                        @RequestParam(required = false) Integer limite) {
        // 1. Saber si quien pregunta puede filtrar así y qué campos puede ver (403 si filtra por proveedor sin poder).
        boolean completa = verCompletoOProhibirProveedor(proveedor);
        // 2. Consultar con los filtros y recortar cada producto a la forma que corresponde al rol.
        return servicio.listar(busqueda, categoria, proveedor, estado, limite).stream()
                .map(p -> segunQuienPregunta(p, completa))
                .toList();
    }

    /**
     * Pantalla P-03, por páginas (RF-16): los mismos filtros que {@link #listar}, más {@code pagina} (desde 0) y
     * {@code tamano} (25 por omisión, 100 como máximo; uno fuera de rango es un 400). Devuelve también el total que
     * cumple los filtros. La lista corta sigue siendo la de los buscadores de compras, impuestos e inventario.
     */
    @GetMapping("/lista")
    public PaginaDeProductos lista(@RequestParam(required = false) String busqueda,
                                   @RequestParam(required = false) Integer categoria,
                                   @RequestParam(required = false) Integer proveedor,
                                   @RequestParam(required = false) String estado,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "25") int tamano) {
        // El 403 del proveedor se decide aquí, antes de que el servicio valide el tamaño y dé un 400.
        boolean completa = verCompletoOProhibirProveedor(proveedor);
        PaginaDelCatalogo leida = servicio.pagina(busqueda, categoria, proveedor, estado, pagina, tamano);
        List<VistaDeProducto> elementos = leida.elementos().stream()
                .map(p -> segunQuienPregunta(p, completa))
                .toList();
        return new PaginaDeProductos(elementos, leida.pagina(), leida.tamano(), leida.total());
    }

    /** Pantalla P-04. */
    @GetMapping("/{productoId}")
    public ResponseEntity<VistaDeProducto> ver(@PathVariable Integer productoId) {
        boolean completa = veTodo();
        return servicio.buscar(productoId)
                .map(p -> segunQuienPregunta(p, completa))
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("El producto no existe."));
    }

    /** Pantalla P-10, tras leer el código de barras con la cámara. */
    @GetMapping("/barras/{codigoBarras}")
    public ResponseEntity<VistaDeProducto> porBarras(@PathVariable String codigoBarras) {
        boolean completa = veTodo();
        return servicio.porCodigoBarras(codigoBarras)
                .map(p -> segunQuienPregunta(p, completa))
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("No hay ningún producto con ese código de barras."));
    }

    /**
     * Solo el administrador recibe la forma completa. Cualquier otro rol,
     * y también un rol desconocido o ausente, recibe la de venta: se
     * enumera quién puede ver el costo y no quién no puede, para que un
     * rol que se añada mañana nazca sin verlo.
     */
    private static boolean veTodo() {
        return ContextoEmpresa.actual()
                .map(UsuarioAutenticado::rol)
                .filter(ROL_ADMINISTRADOR::equals)
                .isPresent();
    }

    /**
     * Si quien pregunta es administrador, y 403 si filtra por proveedor sin serlo: aunque la respuesta no lo
     * muestre, «los productos de este proveedor» dice a quién se le compra cada cosa.
     */
    private static boolean verCompletoOProhibirProveedor(Integer proveedor) {
        boolean completa = veTodo();
        if (proveedor != null && !completa) {
            // El texto no llega a quien llama: recibe el 403 fijo de ManejadorErrores.
            throw new AccessDeniedException("Filtrar por proveedor es del administrador.");
        }
        return completa;
    }

    /** Devuelve el producto completo (con costo) al administrador, o la forma de venta (sin costo) a cualquier otro. */
    private static VistaDeProducto segunQuienPregunta(ProductoEnCatalogo p, boolean completa) {
        return completa ? p : ProductoParaVenta.de(p);
    }

    /** Pantalla P-05. Crear catálogo es del administrador (matriz de la P-17). */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PostMapping
    public ResponseEntity<ProductoEnCatalogo> crear(@Valid @RequestBody SolicitudProducto solicitud) {
        // 1. Guardar el producto nuevo: la lógica valida y, si trae saldo inicial, lo registra en el inventario.
        Producto creado = servicio.crear(solicitud);
        // Se devuelve leyendo de la vista: así la respuesta ya trae el
        // precio que la regla de margen calculó, que es lo que la pantalla
        // necesita mostrar y el producto recién guardado no sabe.
        // 2. Responder 201 con el producto releído de la vista de precios.
        return servicio.buscar(creado.getId())
                .map(p -> ResponseEntity
                        .created(URI.create("/api/v1/productos/" + creado.getId()))
                        .body(p))
                .orElseGet(() -> ResponseEntity.created(
                        URI.create("/api/v1/productos/" + creado.getId())).build());
    }

    /**
     * Pantalla P-05 en modo edición (RF-15).
     *
     * Devuelve el producto leído de la vista, igual que el alta, porque
     * cambiar el costo cambia el precio de venta y la pantalla tiene que
     * poder mostrarlo sin volver a preguntar.
     */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PutMapping("/{productoId}")
    public ResponseEntity<ProductoEnCatalogo> editar(
            @PathVariable Integer productoId,
            @Valid @RequestBody SolicitudEdicionProducto solicitud) {
        return servicio.actualizar(productoId, solicitud)
                .flatMap(p -> servicio.buscar(p.getId()))
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new RecursoNoEncontradoException("El producto no existe."));
    }
}

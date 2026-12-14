package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.PaginaDeVitrina;
import co.com.bspstore.sgip.api.dto.Vitrina;
import co.com.bspstore.sgip.logica.ArchivoDeVitrina;
import co.com.bspstore.sgip.logica.ServicioVitrina;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * El catálogo público: las cuatro únicas rutas de la API que se abren sin sesión para leer (spec del catálogo
 * QR, §4.4). La clave del enlace es la única credencial y la única fuente de la empresa; ninguna ruta de aquí
 * mira la sesión.
 *
 * Todos los parámetros se reciben como texto, también el identificador del producto, y el servicio los
 * interpreta después de abrir la puerta. Con tipos numéricos, Spring respondería 400 antes de llegar aquí y
 * nombraría el parámetro, y un 400 no puede delatar que la clave existe.
 *
 * Las cabeceras ({@code no-store}, {@code no-referrer}, {@code noindex}) no se ponen en este controlador:
 * las pone {@code CabecerasPublicas}, antes de la cadena de seguridad, para que también salgan del 401 y de
 * los errores. Los errores son todos {@code CatalogoNoDisponibleException} o un 400 de texto fijo.
 */
@RestController
@RequestMapping("/api/v1/publico/catalogos")
public class VitrinaControlador {

    private final ServicioVitrina servicio;

    public VitrinaControlador(ServicioVitrina servicio) {
        this.servicio = servicio;
    }

    /** El nombre del negocio, si tiene logo y las categorías con productos activos. */
    @GetMapping("/{clave}")
    public Vitrina vitrina(@PathVariable String clave) {
        return servicio.vitrina(clave);
    }

    /** Una página de 24 productos, por nombre; {@code busqueda} compara solo con el nombre. */
    @GetMapping("/{clave}/productos")
    public PaginaDeVitrina productos(@PathVariable String clave,
                                     @RequestParam(required = false) String busqueda,
                                     @RequestParam(required = false) String categoria,
                                     @RequestParam(required = false) String pagina) {
        return servicio.productos(clave, busqueda, categoria, pagina);
    }

    /** La miniatura guardada de la imagen principal del producto. */
    @GetMapping("/{clave}/productos/{productoId}/imagen")
    public ResponseEntity<byte[]> imagen(@PathVariable String clave, @PathVariable String productoId) {
        return archivo(servicio.imagen(clave, productoId));
    }

    /** El logo del negocio. */
    @GetMapping("/{clave}/logo")
    public ResponseEntity<byte[]> logo(@PathVariable String clave) {
        return archivo(servicio.logo(clave));
    }

    /** Sin caché: apagar o cambiar el enlace tiene que notarse al instante, y la cabecera ya la puso el filtro. */
    private static ResponseEntity<byte[]> archivo(ArchivoDeVitrina archivo) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(archivo.tipo())).body(archivo.bytes());
    }
}

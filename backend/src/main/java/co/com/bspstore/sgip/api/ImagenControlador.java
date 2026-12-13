package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.EmpresaConPlan;
import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.api.dto.ImagenResumen;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.ProductoImagenRepositorio;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.AlmacenArchivos;
import co.com.bspstore.sgip.logica.RecursoNoEncontradoException;
import co.com.bspstore.sgip.logica.ServicioImagenes;
import co.com.bspstore.sgip.logica.ServicioMiPlan;
import co.com.bspstore.sgip.modelo.Empresa;
import co.com.bspstore.sgip.modelo.ProductoImagen;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * Imágenes de los productos y logo de la empresa: subir, listar, marcar la principal, eliminar y servir los archivos.
 *
 * Es la puerta HTTP de {@code ServicioImagenes} (reglas de negocio) y {@code AlmacenArchivos} (disco). Subir y
 * modificar es del administrador; ver es de cualquier usuario de la empresa. La empresa sale siempre de la sesión y la
 * ruta en disco sale de la base, nunca de lo que mande el cliente. Cómo se cachea cada respuesta depende de si su
 * dirección nombra un archivo fijo (una semana) o un papel que cambia, como «la principal» o el logo (sin caché).
 */
@RestController
@RequestMapping("/api/v1")
public class ImagenControlador {

    private final ServicioImagenes servicio;
    private final ProductoImagenRepositorio imagenes;
    private final AlmacenArchivos almacen;
    private final RepositorioPlataforma plataforma;
    private final ServicioMiPlan miPlan;

    public ImagenControlador(ServicioImagenes servicio,
                             ProductoImagenRepositorio imagenes,
                             AlmacenArchivos almacen,
                             RepositorioPlataforma plataforma,
                             ServicioMiPlan miPlan) {
        this.servicio = servicio;
        this.imagenes = imagenes;
        this.almacen = almacen;
        this.plataforma = plataforma;
        this.miPlan = miPlan;
    }

    // ── Imágenes de producto ─────────────────────────────────────────
    /** La galería de un producto: sus imágenes en orden. */
    @GetMapping("/productos/{productoId}/imagenes")
    public List<ImagenResumen> listar(@PathVariable Integer productoId) {
        return servicio.listar(productoId).stream().map(ImagenResumen::de).toList();
    }

    /** Sube una imagen nueva al producto (multipart, campo {@code archivo}); 201 con su resumen. */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PostMapping("/productos/{productoId}/imagenes")
    public ResponseEntity<ImagenResumen> subir(@PathVariable Integer productoId,
                                               @RequestParam("archivo") MultipartFile archivo) {
        ImagenResumen creada = ImagenResumen.de(servicio.subirDeProducto(productoId, archivo));
        return ResponseEntity.created(java.net.URI.create(creada.url())).body(creada);
    }

    /** Elimina una imagen de la empresa; 204. */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @DeleteMapping("/imagenes/{imagenId}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer imagenId) {
        servicio.eliminar(imagenId);
        return ResponseEntity.noContent().build();
    }

    /** Marca la imagen como la principal de su producto. */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PostMapping("/imagenes/{imagenId}/principal")
    public ImagenResumen marcarPrincipal(@PathVariable Integer imagenId) {
        return ImagenResumen.de(servicio.marcarPrincipal(imagenId));
    }

    /**
     * Sirve la imagen principal de un producto. Existe porque el listado
     * del catálogo dice si hay imagen pero no cuál: la ruta no sale al
     * exterior, de modo que el cliente pide «la del producto 11» y el
     * servidor resuelve el archivo.
     */
    @GetMapping("/productos/{productoId}/imagen")
    public ResponseEntity<InputStreamResource> verDeProducto(@PathVariable Integer productoId) {
        // 1. Buscar la imagen principal del producto, dentro de la empresa de la sesión.
        var principal = imagenes.findByEmpresaIdAndProductoIdAndPrincipalTrue(
                ContextoEmpresa.empresaActual(), productoId);
        if (principal.isEmpty()) {
            throw new RecursoNoEncontradoException("El producto no tiene imagen.");
        }
        // 2. Abrir el archivo desde el disco, sin caché porque la principal puede cambiar.
        try {
            // Vigente y no inmutable: cuál es la principal cambia.
            return archivoVigente(principal.get().getRuta());
        } catch (IOException e) {
            // La fila existe pero el archivo no: el disco y la base se
            // desincronizaron. Para el cliente es un 404; para quien
            // administra, un problema que merece mirarse.
            throw new RecursoNoEncontradoException("La imagen no está disponible.");
        }
    }

    /**
     * Sirve el archivo. La ruta en disco sale de la fila, que lleva su
     * empresa; el cliente solo manda un identificador. No hay ninguna
     * cadena suya que llegue al sistema de archivos.
     */
    @GetMapping("/imagenes/{imagenId}")
    public ResponseEntity<InputStreamResource> ver(@PathVariable Integer imagenId) throws IOException {
        // 1. Buscar la imagen por id dentro de la empresa de la sesión (una ajena es 404).
        ProductoImagen i = imagenes.findByEmpresaIdAndId(ContextoEmpresa.empresaActual(), imagenId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "La imagen indicada no existe en esta empresa."));
        // 2. Servir el archivo con caché de una semana.
        return archivoInmutable(i.getRuta());
    }

    /**
     * La versión pequeña de una imagen, para el recuadro del catálogo y
     * la galería.
     *
     * Tiene dirección propia, la de SU imagen, y no la del producto. Esa
     * diferencia es la que arregla de raíz la miniatura equivocada: al
     * cambiar cuál es la principal, el catálogo recibe otro
     * identificador y pide otra dirección, de modo que la caché no
     * tiene forma de servir la anterior. Y como estos bytes no cambian
     * nunca, cachearlos una semana es correcto y además ahorra descargar
     * la imagen entera para pintarla en cuarenta píxeles.
     */
    @GetMapping("/imagenes/{imagenId}/miniatura")
    public ResponseEntity<byte[]> miniatura(@PathVariable Integer imagenId) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(servicio.miniaturaDe(imagenId));
    }

    // ── Logo de la empresa ───────────────────────────────────────────
    /**
     * Los datos de la empresa de la sesión (con la dirección de su logo, si lo tiene), su plan contratado en
     * texto, que es null si no tiene suscripción, y el objeto {@code miPlan} con lo que el plan trae y lo que
     * lleva usado. Solo lectura: el plan lo cambia la plataforma, y {@code miPlan} solo sale en esta respuesta.
     */
    @GetMapping("/empresa")
    public EmpresaConPlan empresa() {
        Empresa e = servicio.empresaActual();
        return new EmpresaConPlan(
                EmpresaResumen.de(e, plataforma.planDe(e.getId()).orElse(null)),
                miPlan.de(e.getId()));
    }

    /** Reemplaza el logo de la empresa (multipart, campo {@code archivo}) y devuelve la empresa actualizada. */
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @PostMapping("/empresa/logo")
    public EmpresaResumen subirLogo(@RequestParam("archivo") MultipartFile archivo) {
        return EmpresaResumen.de(servicio.subirLogo(archivo));
    }

    /** Sirve el archivo del logo; 404 si la empresa no tiene. */
    @GetMapping("/empresa/logo")
    public ResponseEntity<InputStreamResource> verLogo() throws IOException {
        Empresa e = servicio.empresaActual();
        if (e.getLogoRuta() == null) {
            throw new RecursoNoEncontradoException("La empresa no tiene logo.");
        }
        // El logo se reemplaza sin que cambie esta dirección.
        return archivoVigente(e.getLogoRuta());
    }

    /**
     * Un identificador de imagen apunta siempre al mismo archivo: esos
     * bytes no van a cambiar nunca, y si la imagen se borra, la dirección
     * deja de existir. Guardarla una semana es correcto y ahorra la
     * descarga de toda la galería cada vez que se abre.
     *
     * Privada: la respuesta depende de quién la pide, de modo que una
     * caché compartida no debe guardarla.
     */
    private ResponseEntity<InputStreamResource> archivoInmutable(String ruta) throws IOException {
        return archivo(ruta, CacheControl.maxAge(Duration.ofDays(7)).cachePrivate());
    }

    /**
     * Estas dos direcciones —la imagen principal de un producto y el
     * logo de la empresa— no nombran un archivo: nombran un papel. Al
     * subir otra foto o cambiar cuál es la principal, la dirección sigue
     * siendo la misma y el contenido es otro.
     *
     * Aquí estaba el defecto de la miniatura que no cambiaba. Se servían
     * con la caché de siete días de arriba, así que el navegador tenía
     * permiso explícito para no volver a preguntar: el front pedía la
     * imagen de nuevo tras subirla, la caché le devolvía los bytes
     * anteriores, y el resultado era una miniatura que no se actualizaba
     * —o que mostraba otra imagen— sin que nada fallara en el servidor.
     *
     * Una dirección cuyo contenido depende del estado no se puede cachear
     * por tiempo. La alternativa habría sido un ETag y revalidación, que
     * para una miniatura de 100 KB no compensa la complicación.
     */
    private ResponseEntity<InputStreamResource> archivoVigente(String ruta) throws IOException {
        return archivo(ruta, CacheControl.noStore());
    }

    /**
     * Arma la respuesta 200 con el tipo de contenido del archivo, la política de caché dada y su contenido en
     * streaming.
     */
    private ResponseEntity<InputStreamResource> archivo(String ruta, CacheControl politica)
            throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(almacen.tipoDe(ruta)))
                .cacheControl(politica)
                .body(new InputStreamResource(almacen.abrir(ruta)));
    }
}

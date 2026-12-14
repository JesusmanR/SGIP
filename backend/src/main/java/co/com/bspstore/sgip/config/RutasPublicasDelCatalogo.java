package co.com.bspstore.sgip.config;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Las cuatro rutas del catálogo público, escritas una sola vez (spec del catálogo QR, §4.6).
 *
 * Las usan la cadena de seguridad (para abrirlas sin sesión), {@link CabecerasPublicas} (para ponerles las tres
 * cabeceras) y {@link FiltroCambioClave} (para no pedir el cambio de clave a quien solo mira un catálogo). Una
 * lista repartida entre los tres se desincroniza: una ruta abierta sin sus cabeceras, o con ellas pero cerrada
 * para quien tiene la clave inicial pendiente.
 *
 * Son plantillas exactas, sin prefijos ni comodines. La comparación de los filtros es sobre la ruta tal como
 * llegó, sin decodificar, y cada {@code {variable}} cubre un solo tramo: una barra, un tramo de más o una barra
 * final dejan de coincidir y caen del lado que rechaza.
 */
public final class RutasPublicasDelCatalogo {

    public static final String VITRINA = "/api/v1/publico/catalogos/{clave}";
    public static final String PRODUCTOS = "/api/v1/publico/catalogos/{clave}/productos";
    public static final String IMAGEN = "/api/v1/publico/catalogos/{clave}/productos/{productoId}/imagen";
    public static final String LOGO = "/api/v1/publico/catalogos/{clave}/logo";

    /** Las cuatro, en el orden en que se documentan. */
    public static final List<String> PLANTILLAS = List.of(VITRINA, PRODUCTOS, IMAGEN, LOGO);

    private static final List<Pattern> PATRONES = PLANTILLAS.stream()
            .map(p -> Pattern.compile(p.replaceAll("\\{[^/}]+}", "[^/]+")))
            .toList();

    private RutasPublicasDelCatalogo() {
        // Clase de utilidad: no se instancia
    }

    /** Si la ruta de la petición, sin el contexto de la aplicación y sin decodificar, es una de las cuatro. */
    public static boolean coincide(HttpServletRequest peticion) {
        String uri = peticion.getRequestURI();
        if (uri == null) {
            return false;
        }
        String contexto = peticion.getContextPath();
        String ruta = (contexto != null && !contexto.isEmpty() && uri.startsWith(contexto))
                ? uri.substring(contexto.length())
                : uri;
        for (Pattern patron : PATRONES) {
            if (patron.matcher(ruta).matches()) {
                return true;
            }
        }
        return false;
    }
}

package co.com.bspstore.sgip.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Las tres cabeceras de toda respuesta del catálogo público: {@code Cache-Control: no-store}, para que apagar o
 * cambiar el enlace se note al instante; {@code Referrer-Policy: no-referrer}, para que la clave de la dirección
 * no viaje a ningún sitio al que lleve un enlace; y {@code X-Robots-Tag: noindex}, para que ningún buscador
 * guarde el enlace.
 *
 * Es un filtro, y no un detalle de los controladores, por dos razones. Una: tienen que salir también de los
 * errores (el 404 y el 400) y del 401 que la cadena de seguridad escribe a un {@code POST}, donde no hay
 * controlador. Dos: la cadena de seguridad añade su propio {@code Cache-Control} si la respuesta no trae uno, y
 * lo que se pone antes de ella gana. Por eso corre primero de todos, antes de la cadena, y pone las cabeceras
 * antes de seguir.
 *
 * Solo en las cuatro rutas del catálogo ({@link RutasPublicasDelCatalogo}), con cualquier método: el resto de la
 * API conserva las cabeceras de siempre.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CabecerasPublicas extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        if (RutasPublicasDelCatalogo.coincide(peticion)) {
            respuesta.setHeader("Cache-Control", "no-store");
            respuesta.setHeader("Referrer-Policy", "no-referrer");
            respuesta.setHeader("X-Robots-Tag", "noindex");
        }
        cadena.doFilter(peticion, respuesta);
    }
}

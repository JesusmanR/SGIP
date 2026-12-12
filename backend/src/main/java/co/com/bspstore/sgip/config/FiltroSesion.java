package co.com.bspstore.sgip.config;

import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.Sesion;
import co.com.bspstore.sgip.modelo.Usuario;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/**
 * Traduce el token de sesión de la petición en una autenticación de Spring
 * Security.
 *
 * El token llega por una sola fuente, y la fuente la decide la petición, no
 * la validez del token:
 * <ol>
 *   <li>Si trae {@code Authorization: Bearer}, vale solo esa cabecera, sea
 *   válida o no. Nunca se cae a la cookie: un Bearer caducado con una cookie
 *   viva debe dar 401, no autenticar con la otra.</li>
 *   <li>Si no, la cookie {@code sgip_sesion}, y solo vale si la petición trae
 *   {@code X-SGIP-Usuario} igual al dueño de esa sesión. Esa cabecera no la
 *   puede poner una página ajena (no hay CORS), y así una petición cruzada no
 *   se autentica con la cookie del navegador (CSRF), ni una pestaña de otro
 *   usuario actúa con la sesión de este.</li>
 * </ol>
 * El token validado queda en el atributo {@link CookieDeSesion#ATRIBUTO_TOKEN}
 * para que el controlador sepa de cuál sesión se habla sin releer nada.
 *
 * El filtro nunca rechaza por sí mismo: si el token falta o no vale,
 * deja la petición sin autenticar y que decida la cadena de seguridad.
 * Así un endpoint público sigue siendo público aunque llegue con un
 * token caducado.
 */
@Component
public class FiltroSesion extends OncePerRequestFilter {

    private static final String ESQUEMA = "Bearer";

    /**
     * El contador de la prueba (RF-73). Pregunta solo, cada cinco minutos,
     * y por eso no cuenta como actividad: valida la sesión pero no la alarga
     * (RNF-09, ADR-0031). Es la única ruta así, y se compara exacta.
     */
    private static final String RUTA_CONTADOR_PRUEBA = "/api/v1/empresa/prueba";

    private final ServicioSesion sesiones;

    /** @param sesiones lógica que valida el token contra la tabla de sesiones */
    public FiltroSesion(ServicioSesion sesiones) {
        this.sesiones = sesiones;
    }

    /**
     * Si la petición trae un token de sesión válido, deja al usuario autenticado en el contexto de seguridad; después
     * sigue con la cadena en cualquier caso.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest peticion,
                                    HttpServletResponse respuesta,
                                    FilterChain cadena)
            throws ServletException, IOException {

        // 1. Elegir la única fuente del token: el Bearer si viene, y si no, la cookie con la cabecera del usuario.
        Candidato candidato = elegirFuente(peticion);
        if (candidato != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            // 2. Validar el token en la base. Casi todas las rutas renuevan la expiración por inactividad; el contador
            //    de la prueba solo valida.
            String token = candidato.token();
            (noRenuevaLaSesion(peticion) ? sesiones.validarSinRenovar(token) : sesiones.validar(token))
                    // La cookie solo vale para su dueño: se comprueba contra la sesión, que es lo único fiable.
                    .filter(s -> candidato.usuarioEsperado() == null
                            || Objects.equals(candidato.usuarioEsperado(), s.getUsuario().getId()))
                    .map(Sesion::getUsuario)
                    // Una cuenta desactivada después del ingreso deja de valer
                    // de inmediato, sin esperar a que expire. El bloqueo por
                    // intentos fallidos no: solo impide entrar de nuevo. Si
                    // expulsara, quien conozca un correo sacaría a su dueño de
                    // la sesión equivocándose cinco veces (ADR-0028).
                    .filter(Usuario::isActivo)
                    // 3. Si todo es válido (sesión vigente y cuenta activa), poner al usuario en el contexto de
                    //    seguridad.
                    .ifPresent(usuario -> {
                        autenticar(usuario);
                        peticion.setAttribute(CookieDeSesion.ATRIBUTO_TOKEN, token);
                    });
        }
        // 4. Seguir con la cadena; si no se autenticó nada, la cadena de seguridad responderá 401 donde haga falta.
        cadena.doFilter(peticion, respuesta);
    }

    /**
     * Ejecutarse también cuando la petición acaba en error.
     *
     * OncePerRequestFilter se salta el despacho de error por omisión, y
     * eso convierte cualquier fallo en un 401 engañoso: al fallar algo,
     * Spring reenvía la petición a /error; como este filtro no corre, el
     * contexto de seguridad queda vacío —la aplicación es sin estado y no
     * hay sesión HTTP donde recordarlo— y la cadena responde «no estás
     * autenticado» en vez del error que de verdad ocurrió.
     *
     * El cliente entonces cree que su sesión caducó y echa al usuario, por
     * un archivo demasiado grande o por una imagen corrupta.
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /**
     * Si la petición es exactamente el GET del contador de la prueba. Lo
     * decide la ruta que pidió el cliente, no algo que el cliente declare:
     * cualquier otra ruta, método o variante renueva, que es lo seguro.
     */
    static boolean noRenuevaLaSesion(HttpServletRequest peticion) {
        if (!"GET".equals(peticion.getMethod())) {
            return false;
        }
        String uri = peticion.getRequestURI();
        if (uri == null) {
            return false;
        }
        String contexto = peticion.getContextPath();
        String ruta = (contexto != null && !contexto.isEmpty() && uri.startsWith(contexto))
                ? uri.substring(contexto.length())
                : uri;
        return RUTA_CONTADOR_PRUEBA.equals(ruta);
    }

    /**
     * Un token por validar y, si vino de la cookie, el usuario que la petición dice ser (que la sesión debe confirmar).
     */
    private record Candidato(String token, Integer usuarioEsperado) {
    }

    /**
     * @return el token de la única fuente de la petición, o {@code null} si no hay ninguna que pueda valer: sin
     *         cabecera ni cookie, o cookie sin la cabecera del usuario, o con una que no es un número
     */
    private Candidato elegirFuente(HttpServletRequest peticion) {
        String autorizacion = peticion.getHeader(HttpHeaders.AUTHORIZATION);
        if (autorizacion != null) {
            // El esquema es insensible a mayúsculas (RFC 9110) y el contenedor puede recortar el espacio final, de
            // modo que «Bearer » llega como «Bearer»: ambos siguen siendo un Bearer y no hay segunda oportunidad
            // con la cookie.
            String[] partes = autorizacion.strip().split("\\s+", 2);
            if (ESQUEMA.equalsIgnoreCase(partes[0])) {
                return partes.length < 2 || partes[1].isBlank() ? null : new Candidato(partes[1].strip(), null);
            }
        }
        String token = valorDeLaCookie(peticion);
        Integer usuario = usuarioDeLaCabecera(peticion);
        // Sin la cabecera ni se consulta la base: una petición cruzada no debe ni alargar la sesión de nadie.
        return token == null || usuario == null ? null : new Candidato(token, usuario);
    }

    /** El valor de la cookie de sesión, o {@code null} si falta o viene vacía. */
    private static String valorDeLaCookie(HttpServletRequest peticion) {
        Cookie[] cookies = peticion.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (CookieDeSesion.NOMBRE.equals(cookie.getName())) {
                String valor = cookie.getValue();
                return valor == null || valor.isBlank() ? null : valor;
            }
        }
        return null;
    }

    /** El usuario que declara la cabecera, o {@code null} si falta o no son solo dígitos. */
    private static Integer usuarioDeLaCabecera(HttpServletRequest peticion) {
        String valor = peticion.getHeader(CookieDeSesion.CABECERA_USUARIO);
        // Solo dígitos: Integer.valueOf aceptaría también «+7» y «-7».
        if (valor == null || !valor.matches("\\d+")) {
            return null;
        }
        try {
            return Integer.valueOf(valor);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Pone a {@code usuario} como autenticado en el contexto de la petición, con su rol como autoridad. */
    private void autenticar(Usuario usuario) {
        // El prefijo ROLE_ no es decorativo: hasRole('ADMINISTRADOR') lo
        // antepone por su cuenta, de modo que sin él la comprobación
        // nunca encontraría la autoridad.
        var autoridad = new SimpleGrantedAuthority("ROLE_" + usuario.getRol().getNombre());
        // El principal es el usuario y no su correo: lleva la empresa, que
        // es lo que acota cada consulta del catálogo y de las ventas.
        var autenticacion = new UsernamePasswordAuthenticationToken(
                UsuarioAutenticado.de(usuario), null, List.of(autoridad));

        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(autenticacion);
        SecurityContextHolder.setContext(contexto);
    }
}

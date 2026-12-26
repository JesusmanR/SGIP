package co.com.bspstore.sgip.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * La contraseña inicial se cambia antes de hacer cualquier otra cosa.
 *
 * Todo usuario nace con {@code cambio_clave_req} en cierto: la clave con
 * la que entra la primera vez la conoce quien lo creó. Marcar la bandera
 * y confiar en que la pantalla la respete no obliga a nada, porque un
 * cliente que no sea la pantalla simplemente la ignora. Por eso la regla
 * se aplica aquí, delante de todos los controladores: mientras el cambio
 * esté pendiente, la sesión sirve para dos cosas —cambiar la clave y
 * salir— y para nada más.
 *
 * ## La lista de excepciones
 *
 * Son siete pares de método y ruta, comparados de forma exacta:
 * {@code POST /api/v1/auth/clave}, {@code POST /api/v1/auth/logout}, las dos de
 * la recuperación de la contraseña, {@code POST /api/v1/auth/recuperacion} y
 * {@code POST /api/v1/auth/recuperacion/confirmar}, la de registrar un negocio
 * nuevo, {@code POST /api/v1/auth/registro}, y las dos de Google (ADR-0041),
 * {@code POST /api/v1/auth/google/ingreso} y {@code POST /api/v1/auth/registro/google}.
 * Nada de prefijos ni de «empieza por»: cualquier variante de la ruta
 * —barra final, doble barra, un carácter codificado, un parámetro de
 * ruta— no coincide y cae del lado que rechaza. Se compara contra la
 * ruta sin el contexto de la aplicación, porque {@code getRequestURI()}
 * lo incluye; sin quitarlo, la excepción dejaría de aplicar si algún día
 * la aplicación se sirve bajo un prefijo.
 *
 * Aparte va una lectura, {@code GET /api/v1/auth/google}: la configuración pública del botón de Google, que la
 * pantalla de ingreso pide aunque el navegador guarde la sesión de alguien con el cambio pendiente.
 *
 * Y una más, que no es de la cuenta: las cuatro lecturas {@code GET} del catálogo público, que cualquiera abre
 * sin sesión ({@link RutasPublicasDelCatalogo}). Se comparan igual de exactas.
 *
 * ## De dónde sale el estado
 *
 * De {@link UsuarioAutenticado#debeCambiarClave()}, que {@link FiltroSesion}
 * reconstruye en cada petición desde el usuario de la base. No hay nada
 * que invalidar al cambiar la clave: la petición siguiente, con el mismo
 * token, ya viene sin la restricción.
 *
 * ## A quién no afecta
 *
 * A las peticiones sin autenticar —el ingreso es una de ellas, y tiene
 * que seguir funcionando— ni a quien no tiene el cambio pendiente.
 */
@Component
public class FiltroCambioClave extends OncePerRequestFilter {

    private static final String RUTA_CLAVE = "/api/v1/auth/clave";
    private static final String RUTA_SALIDA = "/api/v1/auth/logout";
    private static final String RUTA_RECUPERACION = "/api/v1/auth/recuperacion";
    private static final String RUTA_CONFIRMACION = "/api/v1/auth/recuperacion/confirmar";
    private static final String RUTA_REGISTRO = "/api/v1/auth/registro";
    private static final String RUTA_INGRESO_GOOGLE = "/api/v1/auth/google/ingreso";
    private static final String RUTA_REGISTRO_GOOGLE = "/api/v1/auth/registro/google";
    private static final String RUTA_CONFIGURACION_GOOGLE = "/api/v1/auth/google";

    /**
     * Deja pasar la petición salvo que el usuario tenga el cambio de clave pendiente y pida otra cosa que las rutas de
     * la cuenta; en ese caso responde 403 sin llegar al controlador.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest peticion,
                                    HttpServletResponse respuesta,
                                    FilterChain cadena)
            throws ServletException, IOException {

        // 1. Leer si el usuario autenticado (puesto por FiltroSesion) tiene el cambio de clave pendiente.
        boolean pendiente = ContextoEmpresa.actual()
                .map(UsuarioAutenticado::debeCambiarClave)
                .orElse(false);

        // 2. Sin cambio pendiente, o si pide cambiar clave / salir / recuperar / registrarse, o es una lectura del catálogo público,
        //    la petición sigue su camino.
        if (!pendiente || esRutaDeLaCuenta(peticion) || esLecturaDeLaConfiguracionGoogle(peticion)
                || esLecturaDelCatalogoPublico(peticion)) {
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // 3. En cualquier otro caso se corta aquí con el 403 CAMBIO_CLAVE_REQUERIDO.
        rechazar(respuesta);
    }

    /**
     * Si la petición es exactamente un POST a cambiar la clave, a salir, a
     * recuperar la contraseña (pedir el código y confirmarlo, RF-65), a
     * registrar un negocio nuevo o a entrar o registrarse con Google.
     * Lo comparte {@link FiltroEmpresaActiva}: son cosas del usuario y no
     * del negocio, y una empresa en modo de consulta no debe impedirlas.
     * Las dos de la recuperación y la del registro son públicas y las puede
     * llamar un cliente que aún guarda un token viejo: si ese token es de un
     * usuario con el cambio de clave pendiente, no puede responderle un 403.
     */
    static boolean esRutaDeLaCuenta(HttpServletRequest peticion) {
        if (!"POST".equals(peticion.getMethod())) {
            return false;
        }
        String ruta = rutaSinContexto(peticion);
        return RUTA_CLAVE.equals(ruta) || RUTA_SALIDA.equals(ruta)
                || RUTA_RECUPERACION.equals(ruta) || RUTA_CONFIRMACION.equals(ruta)
                || RUTA_REGISTRO.equals(ruta)
                || RUTA_INGRESO_GOOGLE.equals(ruta) || RUTA_REGISTRO_GOOGLE.equals(ruta);
    }

    /** Si la petición es exactamente un GET a la configuración pública del botón de Google. */
    static boolean esLecturaDeLaConfiguracionGoogle(HttpServletRequest peticion) {
        return "GET".equals(peticion.getMethod()) && RUTA_CONFIGURACION_GOOGLE.equals(rutaSinContexto(peticion));
    }

    /** La ruta sin el contexto de la aplicación, o nula si la petición no trae ruta. */
    private static String rutaSinContexto(HttpServletRequest peticion) {
        String uri = peticion.getRequestURI();
        String contexto = peticion.getContextPath();
        if (uri == null) {
            return null;
        }
        return (contexto != null && !contexto.isEmpty() && uri.startsWith(contexto))
                ? uri.substring(contexto.length())
                : uri;
    }

    /**
     * Si la petición es exactamente un GET a una de las cuatro rutas del catálogo público. Quien lo abre no hace
     * nada con su cuenta: es el enlace de un negocio que mira cualquiera, y un administrador con la clave inicial
     * pendiente que abra el suyo para ver cómo quedó no debe recibir un 403. Se compara sobre la ruta tal como
     * llegó, sin decodificar, y solo el {@code GET}: es la misma lista de {@link RutasPublicasDelCatalogo}.
     */
    static boolean esLecturaDelCatalogoPublico(HttpServletRequest peticion) {
        return "GET".equals(peticion.getMethod()) && RutasPublicasDelCatalogo.coincideCruda(peticion);
    }

    /**
     * A mano, por lo mismo que en {@link FiltroEmpresaActiva}: a esta
     * altura de la cadena no hay controlador del que colgar el manejador
     * de errores, y una excepción saldría como un 500 del contenedor.
     * Lleva el {@code codigo} para que el cliente distinga este 403 de
     * los demás sin comparar textos.
     */
    private void rechazar(HttpServletResponse respuesta) throws IOException {
        respuesta.setStatus(HttpStatus.FORBIDDEN.value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        respuesta.getWriter().write("""
                {"type":"about:blank",\
                "title":"Cambio de contraseña obligatorio",\
                "status":403,\
                "detail":"Debes cambiar tu contraseña inicial antes de seguir.",\
                "codigo":"CAMBIO_CLAVE_REQUERIDO"}""");
    }

    /**
     * Que el despacho de error no vuelva a pasar por aquí: la decisión se
     * tomó en la petición original, y repetirla sobre /error solo
     * escondería el error de verdad.
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }
}

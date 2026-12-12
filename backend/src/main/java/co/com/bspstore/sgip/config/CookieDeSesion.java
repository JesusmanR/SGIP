package co.com.bspstore.sgip.config;

import org.springframework.http.ResponseCookie;

/**
 * La cookie que lleva la sesión del navegador, y los nombres que comparten el filtro y el controlador.
 *
 * Una sola clase arma tanto la de emisión como la de borrado: el navegador solo borra una cookie si el borrado
 * repite el nombre, la ruta y los atributos con los que se emitió, y escribirlos en dos sitios es la forma de que
 * un día dejen de coincidir.
 *
 * {@code SameSite=Strict} y la ausencia de CORS son la defensa contra CSRF (ADR-0037); {@code HttpOnly} impide que
 * un guion de la página se lleve el token. La ruta es {@code /api}: solo la API necesita la cookie.
 */
public final class CookieDeSesion {

    /** Nombre de la cookie. */
    public static final String NOMBRE = "sgip_sesion";

    /** Cabecera con el usuario de la pestaña; la cookie solo vale si trae el dueño de esa sesión. */
    public static final String CABECERA_USUARIO = "X-SGIP-Usuario";

    /** Atributo de la petición donde {@link FiltroSesion} deja el token que resolvió y validó. */
    public static final String ATRIBUTO_TOKEN = "sgip.token";

    private static final String RUTA = "/api";

    private CookieDeSesion() {
    }

    /**
     * La cookie del ingreso. Sin {@code Max-Age}: muere al cerrar el navegador y la caducidad real es la de la tabla
     * de sesiones (RNF-09).
     *
     * @param segura si lleva {@code Secure}; verdadero cuando el sitio va por HTTPS
     */
    public static ResponseCookie emitir(String token, boolean segura) {
        return base(token, segura).build();
    }

    /** La cookie que borra la anterior: valor vacío y {@code Max-Age=0}, con los mismos atributos. */
    public static ResponseCookie borrar(boolean segura) {
        return base("", segura).maxAge(0).build();
    }

    private static ResponseCookie.ResponseCookieBuilder base(String valor, boolean segura) {
        return ResponseCookie.from(NOMBRE, valor)
                .httpOnly(true)
                .secure(segura)
                .sameSite("Strict")
                .path(RUTA);
    }
}

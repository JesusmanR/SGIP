package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.ConfirmacionRecuperacion;
import co.com.bspstore.sgip.api.dto.MensajeRecuperacion;
import co.com.bspstore.sgip.api.dto.RespuestaLogin;
import co.com.bspstore.sgip.api.dto.SolicitudCambioClave;
import co.com.bspstore.sgip.api.dto.SolicitudLogin;
import co.com.bspstore.sgip.api.dto.SolicitudRecuperacion;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AutenticacionControlador {

    private static final String PREFIJO = "Bearer ";

    private final ServicioAutenticacion servicio;
    private final ServicioSesion sesiones;
    private final ServicioRecuperacion recuperacion;

    public AutenticacionControlador(ServicioAutenticacion servicio, ServicioSesion sesiones,
                                    ServicioRecuperacion recuperacion) {
        this.servicio = servicio;
        this.sesiones = sesiones;
        this.recuperacion = recuperacion;
    }

    /** CU-01 · Iniciar sesión. */
    @PostMapping("/login")
    public RespuestaLogin ingresar(@Valid @RequestBody SolicitudLogin solicitud,
                                   HttpServletRequest peticion) {
        String origen = peticion.getRemoteAddr();
        // Comprobar la clave y abrir la sesión es una sola llamada, una sola transacción: abrirla
        // aparte dejaba un hueco por el que un ingreso con la clave vieja sobrevivía a su cambio.
        ServicioAutenticacion.Ingreso ingreso = servicio.ingresar(solicitud.correo(), solicitud.clave(),
                origen, peticion.getHeader(HttpHeaders.USER_AGENT));
        return RespuestaLogin.de(ingreso.usuario(), ingreso.token());
    }

    /**
     * CU-02 · Cerrar sesión.
     *
     * Responde 204 tanto si cerró la sesión como si el token ya no valía.
     * Cerrar algo que ya estaba cerrado no es un error, y contestar
     * distinto en cada caso le diría a un atacante si un token existe.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> salir(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String cabecera) {
        if (cabecera != null && cabecera.startsWith(PREFIJO)) {
            sesiones.cerrar(cabecera.substring(PREFIJO.length()).trim());
        }
        return ResponseEntity.noContent().build();
    }

    /**
     * Cambio de la propia contraseña, que es lo único (además de salir)
     * que puede hacer quien aún tiene la inicial.
     *
     * La clave que se cambia es la de quien hace la petición, tomada de
     * su sesión; la solicitud no lleva identificador. El servicio cambia la
     * clave y cierra las demás sesiones del usuario, conservando la de este
     * token, en una sola transacción: así quien tuviera la clave anterior
     * pierde el acceso, quien la cambió sigue trabajando con el mismo token,
     * y si el cierre falla la clave no cambia.
     *
     * Los errores de contraseña son 400 y no 401: un 401 haría que el
     * cliente diera por expirada la sesión.
     */
    @PostMapping("/clave")
    public ResponseEntity<Void> cambiarClave(
            @Valid @RequestBody SolicitudCambioClave solicitud,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String cabecera,
            HttpServletRequest peticion) {
        UsuarioAutenticado quien = ContextoEmpresa.actual().orElseThrow(() ->
                new IllegalStateException("No hay usuario autenticado en el contexto."));
        String token = (cabecera != null && cabecera.startsWith(PREFIJO))
                ? cabecera.substring(PREFIJO.length()).trim()
                : null;
        servicio.cambiarClave(quien.usuarioId(), solicitud.claveActual(), solicitud.claveNueva(),
                peticion.getRemoteAddr(), token);
        return ResponseEntity.noContent().build();
    }

    /**
     * Pide el código con el que se recupera la contraseña (RF-65). Pública: quien la olvidó no
     * tiene sesión, y si llega con un token viejo no se usa: FiltroSesion lo valida, pero la ruta es
     * pública y no depende de que valga.
     *
     * Responde siempre 200 y el mismo texto, exista el correo o no, sea válido o no. Sin
     * {@code @Valid}: rechazar un formato con un 400 diría qué se acepta. El trabajo (y todo lo que
     * toca la base) corre en otro hilo; aquí solo se normaliza y se entrega. Un cuerpo que no es
     * JSON sí da el 400 normal de Spring: no dice nada del correo.
     */
    @PostMapping("/recuperacion")
    public MensajeRecuperacion solicitarRecuperacion(@RequestBody SolicitudRecuperacion solicitud,
                                                     HttpServletRequest peticion) {
        return recuperacion.solicitar(solicitud.correo(), peticion.getRemoteAddr());
    }

    /**
     * Confirma el código y pone la contraseña nueva (RF-65). Pública, con las mismas razones que
     * la solicitud. No inicia sesión: responde que ya se puede entrar y la persona entra por el
     * ingreso normal.
     *
     * El 400 de un código que no sirve es siempre el mismo; ver {@code ServicioRecuperacion}. Sin
     * {@code @Valid}: el servicio valida en el orden que fija la spec.
     */
    @PostMapping("/recuperacion/confirmar")
    public MensajeRecuperacion confirmarRecuperacion(@RequestBody ConfirmacionRecuperacion solicitud,
                                                     HttpServletRequest peticion) {
        return recuperacion.confirmar(solicitud.correo(), solicitud.codigo(), solicitud.nueva(),
                peticion.getRemoteAddr());
    }
}

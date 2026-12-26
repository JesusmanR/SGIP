package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.ConfirmacionRecuperacion;
import co.com.bspstore.sgip.api.dto.MensajeRecuperacion;
import co.com.bspstore.sgip.api.dto.RespuestaLogin;
import co.com.bspstore.sgip.api.dto.SolicitudCambioClave;
import co.com.bspstore.sgip.api.dto.SolicitudLogin;
import co.com.bspstore.sgip.api.dto.SolicitudRecuperacion;
import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.CookieDeSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import co.com.bspstore.sgip.logica.registro.ServicioRegistro;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Puerta HTTP de la cuenta: ingreso, registro de un negocio propio, salida, cambio de clave y recuperación de la
 * contraseña ({@code /api/v1/auth}).
 *
 * Es una capa delgada del paquete {@code api}: recibe la petición, la valida con los DTO y delega en la lógica
 * ({@code ServicioAutenticacion}, {@code ServicioRegistro}, {@code ServicioSesion}, {@code ServicioRecuperacion}), que
 * son las que deciden y hablan con los repositorios. Las rutas de ingreso, registro, salida y recuperación son públicas
 * (ver {@code ConfiguracionSeguridad}): salir lo es para poder borrar siempre la cookie de sesión, y solo cierra la
 * sesión de un token que {@code FiltroSesion} haya validado. El cambio de clave sí exige la sesión, y
 * {@code FiltroCambioClave} deja pasar a ambos aunque la clave inicial esté pendiente de cambiar. Los errores de
 * negocio los convierte en respuestas {@code ManejadorErrores}.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AutenticacionControlador {

    private final ServicioAutenticacion servicio;
    private final ServicioSesion sesiones;
    private final ServicioRecuperacion recuperacion;
    private final ServicioRegistro registro;
    private final boolean cookieSegura;

    /**
     * @param cookieSegura {@code sgip.sesion.cookie-segura}: si la cookie de sesión lleva {@code Secure}; falso por
     *                     omisión porque el paquete local corre en {@code http://localhost}
     */
    public AutenticacionControlador(ServicioAutenticacion servicio, ServicioSesion sesiones,
                                    ServicioRecuperacion recuperacion, ServicioRegistro registro,
                                    co.com.bspstore.sgip.logica.google.VerificadorGoogle google,
                                    @Value("${sgip.sesion.cookie-segura:false}") boolean cookieSegura) {
        this.servicio = servicio;
        this.sesiones = sesiones;
        this.recuperacion = recuperacion;
        this.registro = registro;
        this.cookieSegura = cookieSegura;
    }

    /**
     * CU-01 · Iniciar sesión. Entrega el token en el cuerpo (para los clientes que no son navegador) y en la cookie
     * {@code HttpOnly} (para el navegador, que así no lo guarda).
     */
    @PostMapping("/login")
    public RespuestaLogin ingresar(@Valid @RequestBody SolicitudLogin solicitud,
                                   HttpServletRequest peticion, HttpServletResponse respuesta) {
        // 1. Anotar desde qué dirección llega el intento (queda en la bitácora de accesos).
        String origen = peticion.getRemoteAddr();
        // Comprobar la clave y abrir la sesión es una sola llamada, una sola transacción: abrirla
        // aparte dejaba un hueco por el que un ingreso con la clave vieja sobrevivía a su cambio.
        // 2. Delegar en la lógica: comprueba la clave, aplica el bloqueo y abre la sesión.
        ServicioAutenticacion.Ingreso ingreso = servicio.ingresar(solicitud.correo(), solicitud.clave(),
                origen, peticion.getHeader(HttpHeaders.USER_AGENT));
        // 3. Poner la cookie. Reemplaza la que hubiera de otro ingreso, que es lo que se quiere: un navegador, una sesión.
        respuesta.addHeader(HttpHeaders.SET_COOKIE, CookieDeSesion.emitir(ingreso.token(), cookieSegura).toString());
        // 4. Responder con el token y los datos del usuario; el token solo se entrega aquí, en la base queda su hash.
        return RespuestaLogin.de(ingreso.usuario(), ingreso.token());
    }

    /**
     * Registra el negocio de quien llega sin cuenta y lo deja con la sesión abierta, igual que el ingreso: el token en
     * el cuerpo y en la cookie. Pública; el tope por origen y todas las comprobaciones son de {@code ServicioRegistro}.
     */
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public RespuestaLogin registrar(@Valid @RequestBody SolicitudRegistro solicitud,
                                    HttpServletRequest peticion, HttpServletResponse respuesta) {
        // 1. Crear el negocio y abrir la sesión.
        ServicioAutenticacion.Ingreso ingreso = registro.registrar(solicitud, peticion.getRemoteAddr(),
                peticion.getHeader(HttpHeaders.USER_AGENT));
        // 2. La cookie nueva reemplaza la que hubiera quedado de otra persona en este navegador.
        respuesta.addHeader(HttpHeaders.SET_COOKIE, CookieDeSesion.emitir(ingreso.token(), cookieSegura).toString());
        return RespuestaLogin.de(ingreso.usuario(), ingreso.token());
    }

    public RespuestaLogin ingresarConGoogle(co.com.bspstore.sgip.api.dto.SolicitudIngresoGoogle solicitud,
                                            HttpServletRequest peticion, HttpServletResponse respuesta) {
        throw new UnsupportedOperationException("sin implementar");
    }

    /**
     * CU-02 · Cerrar sesión.
     *
     * Pública y siempre 204, con la cookie borrada: quien llega con una sesión que ya no vale (o sin ninguna) también
     * debe quedar sin cookie, y contestar distinto en cada caso le diría a un atacante si un token existe. Cierra la
     * sesión de la tabla solo si el filtro resolvió un token válido: la cookie sin la cabecera del dueño, o de otro
     * usuario, no cierra nada.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> salir(HttpServletRequest peticion, HttpServletResponse respuesta) {
        // 1. Cerrar la sesión del token que el filtro validó; si no hay, no se hace nada.
        if (peticion.getAttribute(CookieDeSesion.ATRIBUTO_TOKEN) instanceof String token) {
            sesiones.cerrar(token);
        }
        // 2. Borrar la cookie siempre (cerrar la sesión no debe dejarla viva).
        respuesta.addHeader(HttpHeaders.SET_COOKIE, CookieDeSesion.borrar(cookieSegura).toString());
        // 3. Siempre 204.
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
            HttpServletRequest peticion) {
        // 1. Saber quién es: el usuario de la sesión, nunca un identificador que mande el cliente.
        UsuarioAutenticado quien = ContextoEmpresa.actual().orElseThrow(() ->
                new IllegalStateException("No hay usuario autenticado en el contexto."));
        // 2. El token actual, que el servicio conserva abierto mientras cierra las demás sesiones del usuario. Lo dejó
        //    el filtro, ya validado; leer otra vez cabecera o cookie podría dar una fuente distinta de la que autenticó.
        if (!(peticion.getAttribute(CookieDeSesion.ATRIBUTO_TOKEN) instanceof String token)) {
            throw new IllegalStateException("El filtro no dejó el token de la sesión en la petición.");
        }
        // 3. Cambiar la clave (valida la actual y la nueva) y cerrar las otras sesiones en una sola transacción.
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

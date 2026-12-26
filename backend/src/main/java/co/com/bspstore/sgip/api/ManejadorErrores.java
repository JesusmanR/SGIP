package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.RutasPublicasDelCatalogo;
import co.com.bspstore.sgip.config.SinEmpresaException;
import co.com.bspstore.sgip.logica.AutorizacionRequeridaException;
import co.com.bspstore.sgip.logica.CatalogoNoDisponibleException;
import co.com.bspstore.sgip.logica.PinBloqueadoException;
import co.com.bspstore.sgip.logica.PlanSolicitadoInvalidoException;
import co.com.bspstore.sgip.logica.PinInvalidoException;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.logica.LimitePlanException;
import co.com.bspstore.sgip.logica.PlanNoIncluyeException;
import co.com.bspstore.sgip.logica.PinNuevoInvalidoException;
import co.com.bspstore.sgip.logica.CategoriaEnUsoException;
import co.com.bspstore.sgip.logica.ClaveActualIncorrectaException;
import co.com.bspstore.sgip.logica.ClaveNuevaInvalidaException;
import co.com.bspstore.sgip.logica.CodigoDeRecuperacionInvalidoException;
import co.com.bspstore.sgip.logica.CampoNoPermitidoException;
import co.com.bspstore.sgip.logica.DatoTributarioInvalidoException;
import co.com.bspstore.sgip.logica.DocumentoEmpresaInvalidoException;
import co.com.bspstore.sgip.logica.EstadoDeCargaInvalidoException;
import co.com.bspstore.sgip.logica.RecursoNoEncontradoException;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.CredencialesInvalidasException;
import co.com.bspstore.sgip.logica.CuentaBloqueadaException;
import co.com.bspstore.sgip.logica.google.CorreoSinAutoridadGoogleException;
import co.com.bspstore.sgip.logica.google.CredencialGoogleInvalidaException;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.CuentaNoUsableGoogleException;
import co.com.bspstore.sgip.logica.google.SinCuentaGoogleException;
import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import co.com.bspstore.sgip.logica.ImpuestoNoDisponibleException;
import co.com.bspstore.sgip.logica.AlmacenArchivos;
import co.com.bspstore.sgip.logica.ArchivoInvalidoException;
import co.com.bspstore.sgip.logica.ClienteNoEditableException;
import co.com.bspstore.sgip.logica.CotizacionNoAnulableException;
import co.com.bspstore.sgip.logica.CotizacionNoConvertibleException;
import co.com.bspstore.sgip.logica.DatoDeClienteInvalidoException;
import co.com.bspstore.sgip.logica.DatoDeTurnoInvalidoException;
import co.com.bspstore.sgip.logica.DescuentoInvalidoException;
import co.com.bspstore.sgip.logica.EfectivoRecibidoInvalidoException;
import co.com.bspstore.sgip.logica.SinTurnoAbiertoException;
import co.com.bspstore.sgip.logica.TerminosDesactualizadosException;
import co.com.bspstore.sgip.logica.TurnoRequeridoParaEfectivoException;
import co.com.bspstore.sgip.logica.ClaveDeIdempotenciaEnUsoException;
import co.com.bspstore.sgip.logica.EstadoNoAdmiteLaOperacionException;
import co.com.bspstore.sgip.logica.ExistenciaInsuficienteException;
import co.com.bspstore.sgip.logica.VentaInvalidaException;
import co.com.bspstore.sgip.logica.TurnoYaAbiertoException;
import co.com.bspstore.sgip.logica.DatosDeDomicilioIncompletosException;
import co.com.bspstore.sgip.logica.MedioDePagoInvalidoException;
import co.com.bspstore.sgip.logica.MovimientoInvalidoException;
import co.com.bspstore.sgip.logica.NombreRepetidoException;
import co.com.bspstore.sgip.logica.RegistroRepetidoException;
import co.com.bspstore.sgip.logica.ReglaInvalidaException;
import co.com.bspstore.sgip.logica.RecepcionInvalidaException;
import co.com.bspstore.sgip.logica.ReferenciaAjenaException;
import co.com.bspstore.sgip.logica.RolNoAsignableException;
import co.com.bspstore.sgip.logica.UltimoAdministradorException;
import co.com.bspstore.sgip.logica.UltimoMedioActivoException;
import co.com.bspstore.sgip.logica.informes.PeriodoInvalidoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.sql.SQLException;
import java.util.stream.Collectors;

/**
 * Traductor central de errores de la API: convierte cada excepción que sale de la lógica, de la validación o de la
 * base de datos en una respuesta HTTP con el formato estándar {@code ProblemDetail} (RFC 9457).
 *
 * Los controladores y los servicios no arman respuestas de error: lanzan una excepción con nombre (por ejemplo
 * {@code RecursoNoEncontradoException}) y este {@code @RestControllerAdvice} elige el código HTTP, el título y el
 * texto. Así el cliente web recibe siempre la misma forma y nunca ve mensajes internos del motor ni trazas. Cada
 * método {@code @ExceptionHandler} atiende una clase de excepción; Spring elige el de la clase más específica.
 * Los filtros de seguridad ({@code config}) no pasan por aquí y escriben su propio cuerpo.
 *
 * Con {@code spring.mvc.problemdetails.enabled=true} Spring registra su propio
 * manejador de las excepciones estándar, con orden 0 y con texto en inglés. Este
 * va por delante a propósito: los textos de la API son estos, y no dependen de
 * una propiedad que vive en un archivo que no se versiona.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

    /**
     * El {@code type} del 409 «el producto cambió desde que lo abriste». El 409
     * tiene otras causas (nombre repetido, carga en otro estado) y solo esta
     * justifica que el formulario ofrezca ver los datos actuales: el cliente
     * lo reconoce por este valor, no por el estado.
     */
    public static final URI TIPO_PRODUCTO_CAMBIO = URI.create("urn:sgip:producto-cambio");

    /**
     * Los otros errores que un formulario necesita reconocer sin leer el texto,
     * con la misma forma: un {@code type} propio en el ProblemDetail. El cliente
     * decide por el tipo; lo que no reconoce va al aviso general.
     */
    public static final URI TIPO_NIT_REPETIDO = URI.create("urn:sgip:nit-repetido");
    public static final URI TIPO_CORREO_REPETIDO = URI.create("urn:sgip:correo-repetido");
    /**
     * Un dato repetido que solo detectó la base (1062): dos escrituras a la vez pasaron las comprobaciones. Con tipo
     * propio porque un interbloqueo también es un 409 sin causa propia, y el registro no puede tomar ese por «ya
     * tienes cuenta».
     */
    public static final URI TIPO_DATO_REPETIDO = URI.create("urn:sgip:dato-repetido");
    public static final URI TIPO_CAMPO_NO_PERMITIDO = URI.create("urn:sgip:campo-no-permitido");
    public static final URI TIPO_DOCUMENTO_EMPRESA_INVALIDO =
            URI.create("urn:sgip:empresa:documento-invalido");
    public static final URI TIPO_CLAVE_ACTUAL_INCORRECTA = URI.create("urn:sgip:clave-actual-incorrecta");
    /** Demasiados registros desde el mismo origen: el formulario pide esperar y no marca ningún campo. */
    public static final URI TIPO_REGISTRO_LIMITE = URI.create("urn:sgip:registro:limite");
    /** La versión aceptada de los términos no es la vigente: el formulario pide recargar la página. */
    public static final URI TIPO_REGISTRO_TERMINOS = URI.create("urn:sgip:registro:terminos");
    /** El plan de la empresa no incluye lo que quiere crear: la pantalla ofrece «Ver planes» con este tipo. */
    public static final URI TIPO_PLAN_NO_INCLUYE = URI.create("urn:sgip:plan-no-incluye");
    /** El plan ya no deja crear otro usuario activo ni otro producto: la pantalla ofrece el enlace a «Mi plan». */
    public static final URI TIPO_LIMITE_PLAN = URI.create("urn:sgip:limite-plan");

    /**
     * Los errores de la caja que la pantalla reconoce por el tipo. Los tres del PIN son 403 como cualquier
     * otro permiso denegado (una empresa sin escritura, un rol que no llega): la pantalla de la caja pide
     * el PIN de nuevo solo con estos, y los reconoce porque el tipo contiene «pin» o «autorizacion».
     */
    public static final URI TIPO_PIN_INVALIDO = URI.create("urn:sgip:caja:pin-invalido");
    public static final URI TIPO_PIN_BLOQUEADO = URI.create("urn:sgip:caja:pin-bloqueado");
    public static final URI TIPO_AUTORIZACION_REQUERIDA = URI.create("urn:sgip:caja:autorizacion-requerida");
    public static final URI TIPO_CLAVE_EN_USO = URI.create("urn:sgip:caja:clave-en-uso");
    public static final URI TIPO_TURNO_REQUERIDO_PARA_EFECTIVO =
            URI.create("urn:sgip:caja:turno-requerido-para-efectivo");

    // Códigos de error de MySQL (no los SQLState, que son los mismos
    // 23000 para casi todo y no distinguen un duplicado de una referencia).
    private static final int MYSQL_ENTRADA_DUPLICADA = 1062;
    private static final int MYSQL_CLAVE_FORANEA_AL_ESCRIBIR = 1452;
    private static final int MYSQL_FILA_REFERENCIADA = 1451;
    private static final int MYSQL_COLUMNA_NULA = 1048;
    private static final int MYSQL_DATO_DEMASIADO_LARGO = 1406;
    private static final int MYSQL_CHECK_VIOLADO = 3819;
    private static final java.util.regex.Pattern CHECK_VIOLADO =
            java.util.regex.Pattern.compile("Check constraint '([^']+)'");

    /** Traduce {@link CredencialesInvalidasException} a la respuesta HTTP 401 «Credenciales inválidas». */
    @ExceptionHandler(CredencialesInvalidasException.class)
    public ProblemDetail credencialesInvalidas(CredencialesInvalidasException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        p.setTitle("Credenciales inválidas");
        int minutos = e.getMinutosDeBloqueo();
        p.setDetail("El correo o la contraseña no son correctos. Si te equivocas varias veces, "
                + "la cuenta se bloquea durante " + minutos
                + (minutos == 1 ? " minuto." : " minutos."));
        return p;
    }

    // ------------------------------------------------------------ la entrada con Google (ADR-0041)
    //
    // Todas llevan `codigo`, y el front decide por él. Los 401 de Google no borran la sesión guardada en el
    // navegador: el front tiene estas rutas entre las públicas.

    /** Traduce {@link CredencialGoogleInvalidaException} a 401 {@code CREDENCIAL_GOOGLE}. */
    @ExceptionHandler(CredencialGoogleInvalidaException.class)
    public ProblemDetail credencialGoogleInvalida(CredencialGoogleInvalidaException e) {
        return problemaDeGoogle(HttpStatus.UNAUTHORIZED, "Cuenta de Google no confirmada", "CREDENCIAL_GOOGLE",
                "No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.");
    }

    /** Traduce {@link CorreoSinAutoridadGoogleException} a 401 {@code SIN_AUTORIDAD_GOOGLE}. */
    @ExceptionHandler(CorreoSinAutoridadGoogleException.class)
    public ProblemDetail correoSinAutoridadGoogle(CorreoSinAutoridadGoogleException e) {
        return problemaDeGoogle(HttpStatus.UNAUTHORIZED, "Correo no admitido", "SIN_AUTORIDAD_GOOGLE",
                "Usa una cuenta de Gmail o de Google Workspace.");
    }

    /** Traduce {@link CuentaNoUsableGoogleException} a 401 {@code CUENTA_NO_USABLE}, sin decir si está inactiva o bloqueada. */
    @ExceptionHandler(CuentaNoUsableGoogleException.class)
    public ProblemDetail cuentaNoUsableGoogle(CuentaNoUsableGoogleException e) {
        return problemaDeGoogle(HttpStatus.UNAUTHORIZED, "Ingreso no permitido", "CUENTA_NO_USABLE",
                "No pudimos iniciar sesión con esa cuenta de Google.");
    }

    /**
     * Traduce {@link SinCuentaGoogleException} a 404 {@code SIN_CUENTA} con el correo y el nombre, para que el front
     * lleve al registro sin volver a elegir la cuenta. Solo lo recibe quien acaba de probar que el correo es suyo.
     */
    @ExceptionHandler(SinCuentaGoogleException.class)
    public ProblemDetail sinCuentaGoogle(SinCuentaGoogleException e) {
        ProblemDetail p = problemaDeGoogle(HttpStatus.NOT_FOUND, "Sin cuenta", "SIN_CUENTA",
                "Aún no tienes un negocio creado con esta cuenta de Google.");
        p.setProperty("correo", e.getCorreo());
        p.setProperty("nombre", e.getNombre());
        return p;
    }

    /** Traduce {@link CuentaConClaveException} a 409 {@code CUENTA_CON_CLAVE}: ese correo entra con su contraseña. */
    @ExceptionHandler(CuentaConClaveException.class)
    public ProblemDetail cuentaConClave(CuentaConClaveException e) {
        return problemaDeGoogle(HttpStatus.CONFLICT, "El correo ya tiene cuenta", "CUENTA_CON_CLAVE",
                "Ese correo ya tiene una cuenta con contraseña. Entra con tu correo y tu contraseña.");
    }

    private static ProblemDetail problemaDeGoogle(HttpStatus estado, String titulo, String codigo, String detalle) {
        ProblemDetail p = ProblemDetail.forStatus(estado);
        p.setTitle(titulo);
        p.setDetail(detalle);
        p.setProperty("codigo", codigo);
        return p;
    }

    /** Traduce {@link CuentaBloqueadaException} a la respuesta HTTP 423 «Cuenta bloqueada». */
    @ExceptionHandler(CuentaBloqueadaException.class)
    public ProblemDetail cuentaBloqueada(CuentaBloqueadaException e) {
        // 423 y no 401: el cliente trata todo 401 como «la sesión expiró» y
        // echaría a quien sigue dentro. Aquí quien pregunta ya está
        // autenticado, de modo que decirle la causa no revela nada.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.LOCKED);
        p.setTitle("Cuenta bloqueada");
        int minutos = e.getMinutosDeBloqueo();
        p.setDetail("Tu cuenta está bloqueada por intentos fallidos. "
                + "No puedes cambiar la contraseña hasta que pasen "
                + minutos + (minutos == 1 ? " minuto" : " minutos")
                + " desde el bloqueo.");
        return p;
    }

    /** Traduce {@link ClaveActualIncorrectaException} a la respuesta HTTP 400 «Contraseña actual incorrecta». */
    @ExceptionHandler(ClaveActualIncorrectaException.class)
    public ProblemDetail claveActualIncorrecta(ClaveActualIncorrectaException e) {
        // 400 y no 401: el cliente trata todo 401 como «la sesión expiró»
        // y echaría al usuario por un error de tecleo. La sesión es
        // válida; lo que falla es un dato del cuerpo.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        // El tipo propio distingue este 400 de los de validación (que llegan con
        // el prefijo «campo: »): el formulario lo marca en su campo sin leer el texto.
        p.setType(TIPO_CLAVE_ACTUAL_INCORRECTA);
        p.setTitle("Contraseña actual incorrecta");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ClaveNuevaInvalidaException} a la respuesta HTTP 400 «Contraseña nueva no válida». */
    @ExceptionHandler(ClaveNuevaInvalidaException.class)
    public ProblemDetail claveNuevaInvalida(ClaveNuevaInvalidaException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Contraseña nueva no válida");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * 400 y no 401: quien recupera la contraseña no tiene sesión, y el cliente trata todo 401 como
     * «la sesión expiró». El texto es el mismo para toda causa: no dice cuál fue.
     */
    @ExceptionHandler(CodigoDeRecuperacionInvalidoException.class)
    public ProblemDetail codigoDeRecuperacionInvalido(CodigoDeRecuperacionInvalidoException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Código no válido");
        p.setDetail("El código no es válido o ya venció. Pide uno nuevo.");
        return p;
    }

    /** Traduce {@link PinNuevoInvalidoException} a la respuesta HTTP 400 «PIN nuevo no válido». */
    @ExceptionHandler(PinNuevoInvalidoException.class)
    public ProblemDetail pinNuevoInvalido(PinNuevoInvalidoException e) {
        // 400 como la contraseña nueva: es un dato del cuerpo. El texto es fijo y
        // nunca lleva el PIN.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("PIN nuevo no válido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link PinInvalidoException} a la respuesta HTTP 403 «PIN incorrecto». */
    @ExceptionHandler(PinInvalidoException.class)
    public ProblemDetail pinInvalido(PinInvalidoException e) {
        // 403 y no 401: el cliente trata todo 401 como «la sesión expiró». Un solo
        // texto para un PIN errado y para un administrador que no vale (de otra
        // empresa, sin PIN, inactivo): quien tantea no debe poder distinguirlos
        // (ADR-0032).
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("PIN incorrecto");
        p.setType(TIPO_PIN_INVALIDO);
        int minutos = e.getMinutosDeBloqueo();
        p.setDetail("El administrador o el PIN no son correctos. Si te equivocas varias veces, "
                + "la autorización se bloquea durante " + minutos
                + (minutos == 1 ? " minuto." : " minutos."));
        return p;
    }

    /** Traduce {@link PinBloqueadoException} a la respuesta HTTP 403 «Autorización bloqueada». */
    @ExceptionHandler(PinBloqueadoException.class)
    public ProblemDetail pinBloqueado(PinBloqueadoException e) {
        // 403 por la misma razón que el PIN errado. No distingue quién está
        // bloqueado, si el administrador o quien pide: a los dos les sirve esperar.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("Autorización bloqueada");
        p.setType(TIPO_PIN_BLOQUEADO);
        int minutos = e.getMinutosDeBloqueo();
        p.setDetail("Se superó el número de intentos con el PIN. Espera " + minutos
                + (minutos == 1 ? " minuto" : " minutos")
                + " desde el bloqueo e inténtalo de nuevo.");
        return p;
    }

    /** Traduce {@link AutorizacionRequeridaException} a la respuesta HTTP 403 «Autorización requerida». */
    @ExceptionHandler(AutorizacionRequeridaException.class)
    public ProblemDetail autorizacionRequerida(AutorizacionRequeridaException e) {
        // 403: se sabe quién pide y aun así no puede. Texto fijo: no dice qué se
        // quería hacer ni qué datos llegaron.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("Autorización requerida");
        p.setType(TIPO_AUTORIZACION_REQUERIDA);
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Traduce {@link PlanNoIncluyeException} a la respuesta HTTP 403 con {@code codigo = PLAN_NO_INCLUYE}.
     * Además del texto lleva {@code funcion} y {@code planMinimo} (los nombres del enum) para que la pantalla
     * diga «Disponible en el plan Crece» sin leer el texto.
     */
    @ExceptionHandler(PlanNoIncluyeException.class)
    public ProblemDetail planNoIncluye(PlanNoIncluyeException e) {
        // 403 y no 402: no hay pagos en el producto, y el cliente trata el 403 como «no puedes hacer esto».
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("Tu plan no incluye esta función");
        p.setType(TIPO_PLAN_NO_INCLUYE);
        p.setDetail(e.getMessage());
        p.setProperty("codigo", "PLAN_NO_INCLUYE");
        p.setProperty("funcion", e.funcion().name());
        p.setProperty("planMinimo", e.funcion().planMinimo().name());
        return p;
    }

    /**
     * Traduce {@link LimitePlanException} a la respuesta HTTP 409 con {@code codigo = LIMITE_PLAN}. El texto ya
     * dice qué hacer; el código deja a la pantalla ofrecer el enlace a «Mi plan» sin leerlo.
     */
    @ExceptionHandler(LimitePlanException.class)
    public ProblemDetail limiteDelPlan(LimitePlanException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Llegaste al límite de tu plan");
        p.setType(TIPO_LIMITE_PLAN);
        p.setDetail(e.getMessage());
        p.setProperty("codigo", "LIMITE_PLAN");
        return p;
    }

    /** Traduce {@link PlanSolicitadoInvalidoException} a la respuesta HTTP 400 «Plan no válido». */
    @ExceptionHandler(PlanSolicitadoInvalidoException.class)
    public ProblemDetail planSolicitadoInvalido(PlanSolicitadoInvalidoException e) {
        // 400: el cuerpo está bien formado, pero pedir el plan que ya se tiene no tiene nada que atender.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Plan no válido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link SinEmpresaException} a la respuesta HTTP 403 «Operación propia de una empresa». */
    @ExceptionHandler(SinEmpresaException.class)
    public ProblemDetail sinEmpresa(SinEmpresaException e) {
        // 403 y no 401: sabemos quién es y aun así no puede.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("Operación propia de una empresa");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Lo que deniega un controlador o un {@code @PreAuthorize}. Sin este
     * manejador la excepción llega a Spring Security, que contesta un 403
     * con el cuerpo vacío del contenedor, y el cliente solo lee el
     * {@code detail}. {@code AuthorizationDeniedException}, la de la
     * seguridad de métodos, hereda de esta y queda cubierta.
     *
     * El texto es fijo y no el de la excepción: el de Spring es el inglés
     * «Access Denied», y un rol sin permiso no necesita más explicación.
     * Las otras dos puertas que responden 403, la del
     * cambio de clave y la del modo de consulta, son filtros y escriben su
     * propio cuerpo; este manejador no las alcanza.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail accesoDenegado(AccessDeniedException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("Sin permiso para esta operación");
        p.setDetail("Tu rol no tiene permiso para hacer esto.");
        return p;
    }

    /** Traduce {@link NombreRepetidoException} a la respuesta HTTP 409 «Nombre repetido». */
    @ExceptionHandler(NombreRepetidoException.class)
    public ProblemDetail nombreRepetido(NombreRepetidoException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Nombre repetido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link DatoTributarioInvalidoException} a la respuesta HTTP 400 «Dato tributario inválido». */
    @ExceptionHandler(DatoTributarioInvalidoException.class)
    public ProblemDetail datoTributarioInvalido(DatoTributarioInvalidoException e) {
        // 400 y no 422: el cuerpo está bien formado, pero la regla que
        // incumple depende del tipo que se está cambiando y el cliente
        // puede corregirla con lo que el detalle le dice.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Dato tributario inválido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link DocumentoEmpresaInvalidoException} a la respuesta HTTP 400 «Documento de la empresa inválido». */
    @ExceptionHandler(DocumentoEmpresaInvalidoException.class)
    public ProblemDetail documentoDeEmpresaInvalido(DocumentoEmpresaInvalidoException e) {
        // 400: el cuerpo está bien formado y el número no tiene el formato (solo dígitos, de 5 a 15). Tipo
        // propio para que el formulario marque el campo del documento. Texto fijo, sin eco de lo escrito.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setType(TIPO_DOCUMENTO_EMPRESA_INVALIDO);
        p.setTitle("Documento de la empresa inválido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link LimiteDeRegistroException} a la respuesta HTTP 429 «Demasiados intentos». */
    @ExceptionHandler(LimiteDeRegistroException.class)
    public ProblemDetail limiteDeRegistro(LimiteDeRegistroException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.TOO_MANY_REQUESTS);
        p.setType(TIPO_REGISTRO_LIMITE);
        p.setTitle("Demasiados intentos");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link TerminosDesactualizadosException} a la respuesta HTTP 400 «Términos desactualizados». */
    @ExceptionHandler(TerminosDesactualizadosException.class)
    public ProblemDetail terminosDesactualizados(TerminosDesactualizadosException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setType(TIPO_REGISTRO_TERMINOS);
        p.setTitle("Términos desactualizados");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link CampoNoPermitidoException} a la respuesta HTTP 400 «Campo no permitido». */
    @ExceptionHandler(CampoNoPermitidoException.class)
    public ProblemDetail campoNoPermitido(CampoNoPermitidoException e) {
        // 400: el cuerpo trae un campo que esta operación no acepta (por ejemplo el NIT en la edición de
        // los datos de contacto). El mensaje lo arma la excepción, que limita lo que cita del cliente.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setType(TIPO_CAMPO_NO_PERMITIDO);
        p.setTitle("Campo no permitido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link RolNoAsignableException} a la respuesta HTTP 403 «Rol fuera de tu alcance». */
    @ExceptionHandler(RolNoAsignableException.class)
    public ProblemDetail rolNoAsignable(RolNoAsignableException e) {
        // 403 y no 400: el cuerpo está bien y el rol existe. Lo que no
        // existe es el permiso para repartirlo.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        p.setTitle("Rol fuera de tu alcance");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link UltimoAdministradorException} a la respuesta HTTP 409 «La empresa quedaría sin administrador». */
    @ExceptionHandler(UltimoAdministradorException.class)
    public ProblemDetail ultimoAdministrador(UltimoAdministradorException e) {
        // 409: la petición es válida y el estado actual es lo que impide
        // atenderla. Con otro administrador activo, la misma petición
        // funciona.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("La empresa quedaría sin administrador");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link UltimoMedioActivoException} a la respuesta HTTP 409 «La empresa quedaría sin medios de pago». */
    @ExceptionHandler(UltimoMedioActivoException.class)
    public ProblemDetail ultimoMedioActivo(UltimoMedioActivoException e) {
        // 409: la petición es válida y es el estado actual lo que impide
        // atenderla. Con otro medio activo, la misma petición funciona.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("La empresa quedaría sin medios de pago");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link MedioDePagoInvalidoException} a la respuesta HTTP 400 «Medio de pago no modificable». */
    @ExceptionHandler(MedioDePagoInvalidoException.class)
    public ProblemDetail medioDePagoInvalido(MedioDePagoInvalidoException e) {
        // 400: el medio de sistema lo gestiona el sistema; ninguna empresa
        // puede crearlo, activarlo ni desactivarlo, en el estado que esté.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Medio de pago no modificable");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link DatoDeClienteInvalidoException} a la respuesta HTTP 400 «Datos del cliente inválidos». */
    @ExceptionHandler(DatoDeClienteInvalidoException.class)
    public ProblemDetail datoDeClienteInvalido(DatoDeClienteInvalidoException e) {
        // 400: el cuerpo está bien formado, pero el consentimiento y la ciudad
        // dependen de la empresa y de la decisión del cliente, que una
        // anotación no puede mirar.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Datos del cliente inválidos");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Traduce {@link DatosDeDomicilioIncompletosException} a la respuesta HTTP 400 «Datos de domicilio incompletos».
     */
    @ExceptionHandler(DatosDeDomicilioIncompletosException.class)
    public ProblemDetail datosDeDomicilioIncompletos(DatosDeDomicilioIncompletosException e) {
        // 400: la venta a domicilio está mal armada para este cliente; con
        // otro cliente, o con sus datos completos, la misma petición funciona.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Datos de domicilio incompletos");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ClienteNoEditableException} a la respuesta HTTP 409 «Cliente no editable». */
    @ExceptionHandler(ClienteNoEditableException.class)
    public ProblemDetail clienteNoEditable(ClienteNoEditableException e) {
        // 409: la petición es válida y es la naturaleza del cliente genérico,
        // que lo gestiona el sistema, lo que impide atenderla.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Cliente no editable");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link DescuentoInvalidoException} a la respuesta HTTP 400 «Descuento no válido». */
    @ExceptionHandler(DescuentoInvalidoException.class)
    public ProblemDetail descuentoInvalido(DescuentoInvalidoException e) {
        // 400: el descuento pedido no cabe en la regla (negativo, más del 100 %, mayor que el
        // valor). El texto lo fija el cálculo y no repite lo enviado.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Descuento no válido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link EfectivoRecibidoInvalidoException} a la respuesta HTTP 400 «Efectivo recibido no válido». */
    @ExceptionHandler(EfectivoRecibidoInvalidoException.class)
    public ProblemDetail efectivoRecibidoInvalido(EfectivoRecibidoInvalidoException e) {
        // 400: el efectivo recibido no sirve para dar cambio. Texto fijo, sin eco del monto.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Efectivo recibido no válido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link DatoDeTurnoInvalidoException} a la respuesta HTTP 400 «Turno no válido». */
    @ExceptionHandler(DatoDeTurnoInvalidoException.class)
    public ProblemDetail datoDeTurnoInvalido(DatoDeTurnoInvalidoException e) {
        // 400: el cuerpo está bien formado, pero la base de efectivo no es un monto
        // que el turno admita. Texto fijo: no repite lo enviado.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Turno no válido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link TurnoYaAbiertoException} a la respuesta HTTP 409 «Ya hay un turno abierto». */
    @ExceptionHandler(TurnoYaAbiertoException.class)
    public ProblemDetail turnoYaAbierto(TurnoYaAbiertoException e) {
        // 409: la petición es válida y es el estado del cajero, que ya tiene su turno
        // abierto, lo que impide atenderla.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Ya hay un turno abierto");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link SinTurnoAbiertoException} a la respuesta HTTP 409 «Sin turno abierto». */
    @ExceptionHandler(SinTurnoAbiertoException.class)
    public ProblemDetail sinTurnoAbierto(SinTurnoAbiertoException e) {
        // 409: la operación es válida y falta el turno abierto que la ampara, o se
        // cerró mientras tanto.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Sin turno abierto");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Traduce {@link TurnoRequeridoParaEfectivoException} a la respuesta HTTP 409 «Se necesita un turno para devolver
     * efectivo».
     */
    @ExceptionHandler(TurnoRequeridoParaEfectivoException.class)
    public ProblemDetail turnoRequeridoParaEfectivo(TurnoRequeridoParaEfectivoException e) {
        // 409: el administrador puede devolver sin turno, pero no efectivo. Tipo propio para que la pantalla
        // lo distinga del «sin turno» general. Texto fijo.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Se necesita un turno para devolver efectivo");
        p.setType(TIPO_TURNO_REQUERIDO_PARA_EFECTIVO);
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Una restricción CHECK de la base violada (MySQL 3819). Spring no la traduce a una excepción de
     * integridad: llega como {@code UncategorizedSQLException}. Es una validación que faltó en la
     * solicitud, como un 1048 o un 1406: 400 con un texto fijo, sin el nombre de la restricción ni el
     * valor, y un aviso en el registro con solo el nombre de la restricción. Cualquier otra excepción
     * SQL sin categoría sigue siendo un 500 genérico.
     */
    @ExceptionHandler(org.springframework.jdbc.UncategorizedSQLException.class)
    public ProblemDetail violacionDeReglaDeLaBase(org.springframework.jdbc.UncategorizedSQLException e) {
        SQLException sql = e.getSQLException();
        if (sql != null && sql.getErrorCode() == MYSQL_CHECK_VIOLADO) {
            var restriccion = CHECK_VIOLADO.matcher(String.valueOf(sql.getMessage()));
            LOG.warn("Una regla de la base rechazó la operación (código {}, restricción {}): falta una validación.",
                    MYSQL_CHECK_VIOLADO, restriccion.find() ? restriccion.group(1) : "desconocida");
            ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
            p.setTitle("Dato no válido");
            p.setDetail("Uno de los datos no cumple una regla del sistema.");
            return p;
        }
        LOG.error("El motor rechazó la operación por un error SQL sin categoría", e);
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        p.setTitle("Error interno");
        p.setDetail("No se pudo completar la operación. Inténtalo de nuevo; "
                + "si persiste, avisa al administrador.");
        return p;
    }

    /** Traduce {@link VentaInvalidaException} a la respuesta HTTP 400 «Venta no válida». */
    @ExceptionHandler(VentaInvalidaException.class)
    public ProblemDetail ventaInvalida(VentaInvalidaException e) {
        // 400: el cuerpo está bien formado, pero la regla que incumple depende de la base (el
        // precio, los medios, el total) o de algo que aún no está disponible. Texto fijo.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Venta no válida");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ExistenciaInsuficienteException} a la respuesta HTTP 409 «Existencia insuficiente». */
    @ExceptionHandler(ExistenciaInsuficienteException.class)
    public ProblemDetail existenciaInsuficiente(ExistenciaInsuficienteException e) {
        // 409: la venta es válida y es el estado del inventario lo que impide atenderla.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Existencia insuficiente");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ClaveDeIdempotenciaEnUsoException} a la respuesta HTTP 409 «Clave de idempotencia en uso». */
    @ExceptionHandler(ClaveDeIdempotenciaEnUsoException.class)
    public ProblemDetail claveDeIdempotenciaEnUso(ClaveDeIdempotenciaEnUsoException e) {
        // 409: la clave ya registró otra venta. Texto fijo, sin la clave.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Clave de idempotencia en uso");
        p.setType(TIPO_CLAVE_EN_USO);
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Traduce {@link EstadoNoAdmiteLaOperacionException} a la respuesta HTTP 409 «Estado que no admite la operación».
     */
    @ExceptionHandler(EstadoNoAdmiteLaOperacionException.class)
    public ProblemDetail estadoNoAdmiteLaOperacion(EstadoNoAdmiteLaOperacionException e) {
        // 409: la petición es válida y es el estado de lo que toca (una venta ya pagada, un domicilio ya
        // entregado) lo que impide atenderla. Texto fijo, sin repetir lo enviado.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Estado que no admite la operación");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link CotizacionNoAnulableException} a la respuesta HTTP 409 «Cotización que no se puede anular». */
    @ExceptionHandler(CotizacionNoAnulableException.class)
    public ProblemDetail cotizacionNoAnulable(CotizacionNoAnulableException e) {
        // 409: la cotización ya está anulada o convertida en venta. Texto fijo, sin repetir lo enviado.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Cotización que no se puede anular");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Traduce {@link CotizacionNoConvertibleException} a la respuesta HTTP 409 «Cotización que no se puede convertir
     * en venta».
     */
    @ExceptionHandler(CotizacionNoConvertibleException.class)
    public ProblemDetail cotizacionNoConvertible(CotizacionNoConvertibleException e) {
        // 409: la cotización ya se convirtió, está anulada o venció mientras se cobraba. El texto nombra la
        // cotización por su número y no repite lo enviado.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Cotización que no se puede convertir en venta");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link MovimientoInvalidoException} a la respuesta HTTP 400 «Movimiento de inventario inválido». */
    @ExceptionHandler(MovimientoInvalidoException.class)
    public ProblemDetail movimientoInvalido(MovimientoInvalidoException e) {
        // 400: el cuerpo está bien formado y la regla que incumple
        // depende del saldo que el producto tiene ahora, que el cliente
        // no podía conocer al escribir la petición.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Movimiento de inventario inválido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link RecepcionInvalidaException} a la respuesta HTTP 400 «Recepción inválida». */
    @ExceptionHandler(RecepcionInvalidaException.class)
    public ProblemDetail recepcionInvalida(RecepcionInvalidaException e) {
        // 400, que es lo que el RF-23 pide para «recibir más de lo
        // ordenado». El cuerpo está bien formado; lo que no encaja es
        // contra el estado de la orden, y el detalle dice las tres cifras
        // para que quien recibe sepa cuánto cabe.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Recepción inválida");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ReglaInvalidaException} a la respuesta HTTP 400 «Regla de ganancia inválida». */
    @ExceptionHandler(ReglaInvalidaException.class)
    public ProblemDetail reglaInvalida(ReglaInvalidaException e) {
        // 400: el cuerpo está bien formado y la regla que incumple
        // depende de la base de cálculo o de la vigencia que ya tenía,
        // cosas que una anotación no puede mirar.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Regla de ganancia inválida");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link RegistroRepetidoException} a la respuesta HTTP 409 «Dato ya registrado». */
    @ExceptionHandler(RegistroRepetidoException.class)
    public ProblemDetail registroRepetido(RegistroRepetidoException e) {
        // 409 igual que el nombre repetido, pero con otro título: «dato ya
        // registrado» sirve a dos reglas del mismo alcance a la vez dentro de
        // una empresa, a una orden con consecutivo repetido y a lo demás que
        // choque; el detalle dice cuál es el dato. El NIT y el correo repetidos
        // tienen su propio manejador, con un tipo que el formulario reconoce.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Dato ya registrado");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * Los dos choques del alta de una empresa (y el correo del alta de un
     * usuario) llevan tipo propio. Spring elige el manejador de la clase más
     * específica, de modo que estos dos ganan al de {@link RegistroRepetidoException}.
     */
    @ExceptionHandler(NitRepetidoException.class)
    public ProblemDetail nitRepetido(NitRepetidoException e) {
        return conflictoDeDatoRepetido(e, TIPO_NIT_REPETIDO);
    }

    /** Traduce {@link CorreoRepetidoException} a un 409 con el tipo {@code urn:sgip:correo-repetido}. */
    @ExceptionHandler(CorreoRepetidoException.class)
    public ProblemDetail correoRepetido(CorreoRepetidoException e) {
        return conflictoDeDatoRepetido(e, TIPO_CORREO_REPETIDO);
    }

    /** Arma el 409 «Dato ya registrado» con el {@code type} dado, para que el formulario sepa qué campo marcar. */
    private static ProblemDetail conflictoDeDatoRepetido(RegistroRepetidoException e, URI tipo) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setType(tipo);
        p.setTitle("Dato ya registrado");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ReferenciaAjenaException} a la respuesta HTTP 422 «Referencia de otra empresa». */
    @ExceptionHandler(ReferenciaAjenaException.class)
    public ProblemDetail referenciaAjena(ReferenciaAjenaException e) {
        // 422 y no 404: la petición está bien formada y el recurso puede
        // existir; lo que no es válido es usarlo desde esta empresa.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        p.setTitle("Referencia de otra empresa");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ImpuestoNoDisponibleException} a la respuesta HTTP 422 «Impuesto no disponible». */
    @ExceptionHandler(ImpuestoNoDisponibleException.class)
    public ProblemDetail impuestoNoDisponible(ImpuestoNoDisponibleException e) {
        // 422 como la referencia ajena, y con su propio título: el catálogo
        // de impuestos no es de ninguna empresa, de modo que «otra empresa»
        // sería mentir sobre dónde está el problema.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        p.setTitle("Impuesto no disponible");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link RecursoNoEncontradoException} a la respuesta HTTP 404 «Recurso no encontrado». */
    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ProblemDetail recursoNoEncontrado(RecursoNoEncontradoException e) {
        // 404: el identificador está en la ruta y no corresponde a nada
        // de esta empresa. Si fuera una referencia del cuerpo sería 422.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        p.setTitle("Recurso no encontrado");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * El único 404 del catálogo público: el mismo cuerpo, byte a byte, para una clave mal escrita, inexistente,
     * apagada, de un negocio en modo consulta o sin el plan, y para un producto ajeno, sin imagen o un negocio
     * sin logo. Título y texto fijos, sin la clave ni la ruta: quien sondea no debe poder distinguir la causa.
     *
     * Lleva {@code instance} escrito: si fuera nulo, Spring lo rellena con la ruta pedida y el cuerpo
     * repetiría la clave.
     */
    @ExceptionHandler(CatalogoNoDisponibleException.class)
    public ProblemDetail catalogoNoDisponible(CatalogoNoDisponibleException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        p.setTitle("Catálogo no disponible");
        p.setDetail("Este catálogo no está disponible.");
        p.setInstance(URI.create("about:blank"));
        return p;
    }

    /** Traduce {@link EstadoDeCargaInvalidoException} a la respuesta HTTP 409 «La carga no admite esa operación». */
    @ExceptionHandler(EstadoDeCargaInvalidoException.class)
    public ProblemDetail estadoDeCargaInvalido(EstadoDeCargaInvalidoException e) {
        // 409: la petición es válida y es el estado actual de la carga lo
        // que impide atenderla.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("La carga no admite esa operación");
        p.setDetail(e.getMessage());
        return p;
    }

    /**
     * La red de seguridad: lo que ninguna comprobación previa atrapó y el
     * motor rechazó. Se traduce por el código del motor y el cliente
     * recibe siempre un texto fijo: el mensaje del motor trae nombres de
     * restricciones, tablas y a veces el valor que chocó, y nada de eso
     * es asunto suyo. El error completo queda en el log.
     *
     * El nivel del registro sigue a la causa. Un duplicado, una referencia
     * inexistente o una fila que otra todavía usa son choques que se esperan
     * (dos personas escribiendo a la vez, un dato mal elegido): quedan en
     * {@code info}. Un dato ausente o demasiado largo que llega hasta el motor
     * es una validación que faltó en la solicitud: {@code warn}, para que se
     * vea y se corrija. Lo demás no se esperaba y sigue en {@code error}.
     */
    private static final java.util.regex.Pattern RESTRICCION =
            java.util.regex.Pattern.compile("for key '([^']+)'");

    /** El nombre de la restricción violada, sin el valor que la violó. */
    private static String restriccion(Throwable e) {
        var m = RESTRICCION.matcher(String.valueOf(e.getMessage()));
        return m.find() ? m.group(1) : "desconocida";
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail integridad(DataIntegrityViolationException e) {
        // Hibernate envuelve el SQLException una o dos veces, así que
        // getCause() a secas no llega; se baja por la cadena entera.
        // 1. Buscar el código de error de MySQL dentro de la cadena de causas de la excepción.
        Integer codigo = null;
        for (Throwable t = e; t != null && codigo == null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof SQLException sql) {
                codigo = sql.getErrorCode();
            }
        }
        int motor = codigo == null ? 0 : codigo;

        // 2. Elegir la respuesta según ese código. Siempre se envía un texto fijo; el detalle técnico solo va al log.
        ProblemDetail p;
        switch (motor) {
            case MYSQL_ENTRADA_DUPLICADA -> {
                // Solo la restricción: el valor repetido suele ser un correo o un NIT.
                LOG.info("Operación rechazada por un dato repetido (código {}, restricción {})",
                        motor, restriccion(e));
                p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
                p.setType(TIPO_DATO_REPETIDO);
                p.setTitle("Dato ya registrado");
                p.setDetail("Ya existe un registro con esos datos.");
            }
            case MYSQL_CLAVE_FORANEA_AL_ESCRIBIR -> {
                LOG.info("Operación rechazada por una referencia inexistente (código {}): {}", motor, e.getMessage());
                p = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
                p.setTitle("Referencia no válida");
                p.setDetail("Uno de los datos indicados no existe o no corresponde a esta empresa.");
            }
            case MYSQL_FILA_REFERENCIADA -> {
                LOG.info("Operación rechazada porque otros registros dependen de la fila (código {}): {}",
                        motor, e.getMessage());
                p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
                p.setTitle("Registro en uso");
                p.setDetail("No se puede quitar o cambiar porque otros registros dependen de él.");
            }
            case MYSQL_COLUMNA_NULA -> {
                LOG.warn("Un dato obligatorio llegó al motor sin valor (código {}): falta una validación. {}",
                        motor, e.getMessage());
                p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
                p.setTitle("Dato obligatorio");
                p.setDetail("Falta un dato obligatorio.");
            }
            case MYSQL_DATO_DEMASIADO_LARGO -> {
                LOG.warn("Un texto más largo que su columna llegó al motor (código {}): falta una validación. {}",
                        motor, e.getMessage());
                p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
                p.setTitle("Dato demasiado largo");
                p.setDetail("Uno de los textos es más largo de lo que se admite.");
            }
            default -> {
                LOG.error("El motor rechazó la operación por integridad de datos", e);
                p = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
                p.setTitle("Error interno");
                p.setDetail("No se pudo completar la operación. Inténtalo de nuevo; "
                        + "si persiste, avisa al administrador.");
            }
        }
        return p;
    }

    /**
     * Alguien guardó el producto después de que esta persona abriera el
     * formulario (otra edición, o se aplicó una carga de precios): la versión
     * que trae la edición ya no es la del producto. También salta si dos
     * escrituras se pisan dentro de una misma transacción. 409: la petición es
     * válida y es el estado actual lo que impide atenderla. El mensaje de la
     * excepción nombra la clase y el identificador, así que no se
     * reenvía; el cliente recibe un texto fijo.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail edicionConcurrente(ObjectOptimisticLockingFailureException e) {
        LOG.warn("Edición rechazada por bloqueo optimista: {}", e.getMessage());
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setType(TIPO_PRODUCTO_CAMBIO);
        p.setTitle("El producto cambió mientras lo editabas");
        p.setDetail("Otra persona o un proceso modificó este producto antes de que guardaras. "
                + "Vuelve a abrirlo para ver los datos actuales y repite tu cambio.");
        return p;
    }

    /**
     * Dos escrituras se esperaron entre sí (interbloqueo, 1213) o una esperó demasiado
     * un bloqueo (1205). Es una red de seguridad: el orden de bloqueos del código
     * evita los ciclos conocidos, pero si aparece uno nuevo la persona no debe ver un
     * 500, sino un aviso de que repita. 409: la petición es válida y fue el estado del
     * momento lo que la impidió.
     *
     * No se reenvía ni se registra el mensaje de la excepción: trae la sentencia SQL
     * con sus valores. Se registra solo la clase.
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ProblemDetail bloqueoPerdido(PessimisticLockingFailureException e) {
        LOG.warn("Escritura rechazada por bloqueo en la base: {}", e.getClass().getSimpleName());
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Otra persona estaba guardando al mismo tiempo");
        p.setDetail("Otra persona estaba guardando estos datos al mismo tiempo. Vuelve a intentarlo.");
        return p;
    }

    /** Traduce {@link CategoriaEnUsoException} a la respuesta HTTP 409 «Categoría en uso». */
    @ExceptionHandler(CategoriaEnUsoException.class)
    public ProblemDetail categoriaEnUso(CategoriaEnUsoException e) {
        // 409 y no 422: la referencia es propia y válida; lo que impide
        // atender la petición es el estado actual del catálogo.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        p.setTitle("Categoría en uso");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link FiltroInvalidoException} a la respuesta HTTP 400 «Filtro no válido». */
    @ExceptionHandler(FiltroInvalidoException.class)
    public ProblemDetail filtroInvalido(FiltroInvalidoException e, HttpServletRequest peticion) {
        // Llega por la dirección y no por el cuerpo, de modo que la
        // validación declarativa no lo alcanza.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Filtro no válido");
        p.setDetail(e.getMessage());
        if (RutasPublicasDelCatalogo.coincide(peticion)) {
            // Sin esto Spring rellena instance con la ruta pedida, y esa ruta lleva la clave del catálogo.
            p.setInstance(URI.create("about:blank"));
        }
        return p;
    }

    /** Traduce {@link PeriodoInvalidoException} a la respuesta HTTP 400 «Período no válido». */
    @ExceptionHandler(PeriodoInvalidoException.class)
    public ProblemDetail periodoInvalido(PeriodoInvalidoException e) {
        // Las fechas de un informe llegan por la dirección, no por el cuerpo. El texto del mensaje ya
        // está escrito para quien usa la pantalla.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Período no válido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link ArchivoInvalidoException} a la respuesta HTTP 400 «Archivo no admitido». */
    @ExceptionHandler(ArchivoInvalidoException.class)
    public ProblemDetail archivoInvalido(ArchivoInvalidoException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Archivo no admitido");
        p.setDetail(e.getMessage());
        return p;
    }

    /** Traduce {@link MaxUploadSizeExceededException} a la respuesta HTTP 413 «Archivo demasiado grande». */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail archivoDemasiadoGrande(MaxUploadSizeExceededException e) {
        // Este tope lo aplica el contenedor antes de que el controlador
        // vea nada, de modo que no puede comprobarlo AlmacenArchivos.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.PAYLOAD_TOO_LARGE);
        p.setTitle("Archivo demasiado grande");
        p.setDetail("La imagen supera el tamaño permitido. Usa una de hasta "
                + (AlmacenArchivos.BYTES_MAXIMOS / 1024 / 1024) + " MB.");
        return p;
    }

    /**
     * Convierte los errores de validación del cuerpo ({@code @Valid}) en un 400 «Datos inválidos»; el detalle lista
     * cada campo con su mensaje, separados por punto y coma.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail datosInvalidos(MethodArgumentNotValidException e) {
        // 1. Juntar los errores de cada campo como «campo: mensaje».
        String mensajes = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        // 2. Responder 400 con esa lista como detalle.
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Datos inválidos");
        p.setDetail(mensajes);
        return p;
    }

    /**
     * JSON mal formado, o con un valor de un tipo que el campo no admite. El
     * mensaje de Jackson cita el fragmento que no pudo leer y nombra clases
     * internas, así que no se reenvía: el cliente recibe un texto fijo.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail cuerpoNoLegible(HttpMessageNotReadableException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Cuerpo no válido");
        p.setDetail("El cuerpo de la petición no es un JSON válido o tiene datos de un tipo equivocado.");
        return p;
    }

    /**
     * Un identificador de la ruta o un parámetro con un valor del tipo
     * equivocado («abc» donde va un número). Se nombra el parámetro, que es
     * del código, y nunca lo escrito, que es del cliente.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail valorNoValido(MethodArgumentTypeMismatchException e) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Valor no válido");
        p.setDetail("El valor de «" + e.getName() + "» no es válido.");
        return p;
    }

    /** Traduce un parámetro obligatorio de la dirección que no llegó a un 400 «Falta un dato». */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail parametroAusente(MissingServletRequestParameterException e) {
        return datoAusente(e.getParameterName());
    }

    /** Lo mismo cuando lo que falta es una parte de un envío con archivo. */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ProblemDetail parteAusente(MissingServletRequestPartException e) {
        return datoAusente(e.getRequestPartName());
    }

    /** Arma el 400 «Falta un dato» nombrando el parámetro o la parte que faltó. */
    private static ProblemDetail datoAusente(String nombre) {
        ProblemDetail p = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        p.setTitle("Falta un dato");
        p.setDetail("Falta el dato obligatorio «" + nombre + "».");
        return p;
    }
}

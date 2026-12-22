package co.com.bspstore.sgip.config;

import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.VigenciaDePrueba;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

/**
 * El modo de consulta de la RN-15, en un solo punto (RF-03).
 *
 * Cubre dos casos con la misma respuesta: la empresa DESACTIVADA y la que
 * sigue en PRUEBA con su prueba vencida (RF-04, ADR-0031). La segunda no
 * cambia de estado en la base: no hay tarea programada que la pase a
 * DESACTIVADA, y es este filtro, con el reloj y {@code fin_prueba}, el que la
 * trata como sin escritura desde las 00:00:00 de Bogotá del día siguiente al
 * último. Solo cambia el detalle del mensaje, para que el usuario sepa por qué.
 *
 * «Un usuario de empresa desactivada obtiene 200 en toda operación de
 * lectura y 403 en toda operación de escritura». La parte difícil de esa
 * frase es «toda»: si la comprobación viviera en cada servicio, el
 * requisito se cumpliría en los que alguien se acordó de tocar y se
 * incumpliría en el siguiente que se escriba. Y se incumpliría en
 * silencio, porque una empresa desactivada que puede escribir no produce
 * ningún error: produce datos.
 *
 * Por eso está aquí, delante de todo, y por eso decide con el método
 * HTTP en lugar de con una lista de rutas. Una lista de rutas hay que
 * mantenerla; el método HTTP ya distingue leer de escribir en cada
 * endpoint que exista o se añada.
 *
 * ## A quién no afecta
 *
 * <ul>
 *   <li><b>El cierre del turno de caja.</b> Es el POST exacto a
 *       {@code /api/v1/caja/turnos/actual/cierre}. Cerrar no trae dinero nuevo, solo
 *       cuadra el cajón, y una empresa que pasó a consulta con un turno abierto no
 *       tendría cómo cerrarlo (ADR-0015).</li>
 *   <li><b>Las peticiones sin autenticar.</b> El ingreso es un POST y
 *       tiene que seguir funcionando: un usuario de empresa desactivada
 *       entra, porque si no pudiera entrar no podría consultar nada, y
 *       consultarlo todo es justo lo que la regla le conserva.</li>
 *   <li><b>El super administrador.</b> No pertenece a ninguna empresa
 *       (RN-17), de modo que no hay estado que mirar. Además es quien
 *       reactiva: un filtro que lo bloqueara dejaría a la empresa
 *       desactivada para siempre.</li>
 * </ul>
 *
 * ## Lo que cuesta
 *
 * Una consulta de una fila por cada petición de escritura, y una segunda
 * (el {@code fin_prueba} de su suscripción) solo si la empresa está en
 * PRUEBA. Las lecturas
 * no consultan nada —el método se mira antes— de modo que el catálogo,
 * que es lo que más se pide, no paga nada. Se podría guardar el estado
 * en la sesión al ingresar y ahorrarse la consulta, y no se hace a
 * propósito: entonces una desactivación no surtiría efecto hasta que el
 * usuario volviera a entrar, y el super administrador que suspende un
 * comercio por falta de pago espera que deje de facturar ahora.
 */
@Component
public class FiltroEmpresaActiva extends OncePerRequestFilter {

    /**
     * Lo que no escribe. Se enumera lo seguro en lugar de enumerar lo
     * peligroso: así un método HTTP que nadie previó —PATCH llegó al
     * proyecto después que PUT— cae del lado que rechaza.
     */
    private static final Set<String> LECTURAS = Set.of(
            HttpMethod.GET.name(),
            HttpMethod.HEAD.name(),
            HttpMethod.OPTIONS.name(),
            HttpMethod.TRACE.name());

    /** Los dos detalles son textos fijos: no llevan eco de ningún dato. */
    private static final String DETALLE_DESACTIVADA = "La empresa está desactivada. Puedes consultar "
            + "toda tu información, y no registrar cambios, hasta que la plataforma la reactive.";
    private static final String DETALLE_PRUEBA = "La prueba gratuita terminó. Puedes consultar "
            + "toda tu información, pero no registrar cambios.";

    private static final String RUTA_CIERRE_DE_TURNO = "/api/v1/caja/turnos/actual/cierre";
    private static final String RUTA_SOLICITUD_DE_PLAN = "/api/v1/empresa/plan/solicitud";

    private final RepositorioPlataforma plataforma;
    private final Clock reloj;

    /**
     * El reloj es el de la aplicación ({@code ConfiguracionSeguridad}): el
     * vencimiento de una prueba se decide con el mismo instante con que el
     * contador del encabezado lo calcula.
     */
    public FiltroEmpresaActiva(RepositorioPlataforma plataforma, Clock reloj) {
        this.plataforma = plataforma;
        this.reloj = reloj;
    }

    /**
     * Decide si una petición puede continuar según el estado de la empresa del usuario: las lecturas siempre pasan;
     * las escrituras solo si la empresa está activa (o en prueba vigente). Si no, responde 403 sin llegar al
     * controlador.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest peticion,
                                    HttpServletResponse respuesta,
                                    FilterChain cadena)
            throws ServletException, IOException {

        // 1. Las lecturas (GET, HEAD...) pasan sin consultar nada: el método HTTP basta para distinguir leer de
        //    escribir.
        if (LECTURAS.contains(peticion.getMethod())) {
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // 2. Las rutas de la cuenta (cambiar clave, salir, recuperar, registrar un negocio nuevo) pasan siempre.
        if (FiltroCambioClave.esRutaDeLaCuenta(peticion)) {
            // Cambiar la propia contraseña, salir y recuperarla son del usuario, no del
            // negocio. Bloquearlos atraparía a quien tiene la clave inicial en una empresa
            // desactivada: el otro filtro le exige cambiarla. Registrar otro negocio tampoco escribe en este.
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // 3. El cierre del turno de caja pasa siempre.
        if (esCierreDeTurno(peticion)) {
            // Cerrar el turno no trae dinero nuevo: solo cuadra el cajón con lo contado. Negarlo dejaría el turno
            // que la empresa dejó abierto sin poder cerrarse mientras dure el modo de consulta (ADR-0015).
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // 4. Averiguar la empresa de la sesión; sin autenticar o de plataforma no hay estado que mirar.
        Optional<Integer> empresa = ContextoEmpresa.actual()
                .filter(u -> !u.esDePlataforma())
                .map(UsuarioAutenticado::empresaId);

        if (empresa.isEmpty()) {
            // Sin autenticar o usuario de plataforma: aquí no se decide.
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // Falla cerrado. Si la empresa de la sesión no está en la base, no
        // es un caso que convenga dejar escribir «por si acaso»: es una
        // sesión que apunta a un comercio que no existe.
        // 5. Leer el estado de la empresa en la base (una fila) en cada escritura, para que una desactivación valga al
        //    instante.
        EstadoEmpresa estado = plataforma.estadoDe(empresa.get())
                .orElse(EstadoEmpresa.DESACTIVADA);

        // La prueba vence sin tarea programada (ADR-0031): el estado sigue en
        // PRUEBA y es el reloj el que dice si ya terminó. Solo entonces se lee
        // fin_prueba, de modo que una empresa activa no paga la segunda consulta.
        // 6. Si está en prueba, leer también cuándo termina para saber si ya venció.
        LocalDate finPrueba = estado == EstadoEmpresa.PRUEBA
                ? plataforma.finDePruebaDe(empresa.get()).orElse(null)
                : null;

        // 7. Si el estado y la fecha permiten escribir, la petición continúa.
        if (VigenciaDePrueba.permiteEscritura(estado, finPrueba, reloj.instant())) {
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // 8. La prueba terminada es justo cuando la empresa necesita pedir un plan: esa solicitud, y solo ella,
        //    pasa. La empresa desactivada por la plataforma no: ahí la decisión fue de la plataforma.
        if (estado == EstadoEmpresa.PRUEBA && esSolicitudDePlan(peticion)) {
            cadena.doFilter(peticion, respuesta);
            return;
        }

        // 9. Si no, 403 en modo de consulta, con el mensaje de desactivada o de prueba terminada.
        rechazar(respuesta, estado == EstadoEmpresa.PRUEBA ? DETALLE_PRUEBA : DETALLE_DESACTIVADA);
    }

    /**
     * Si la petición es exactamente el POST que cierra el turno del cajero. Una ruta, no un prefijo: abrir otro
     * turno, vender, cobrar y devolver mueven dinero y siguen bloqueados. Se compara la ruta tal como llegó, sin
     * decodificar, como en {@link FiltroCambioClave#esRutaDeLaCuenta}.
     */
    private static boolean esCierreDeTurno(HttpServletRequest peticion) {
        return esPostA(peticion, RUTA_CIERRE_DE_TURNO);
    }

    /**
     * Si la petición es exactamente el POST con que el administrador pide otro plan. Una ruta, no un prefijo:
     * editar los datos de la empresa o subir el logo siguen bloqueados. Solo se consulta con la prueba vencida.
     */
    private static boolean esSolicitudDePlan(HttpServletRequest peticion) {
        return esPostA(peticion, RUTA_SOLICITUD_DE_PLAN);
    }

    /** Si es un POST a esa ruta exacta, comparada tal como llegó (sin decodificar, con el contexto quitado). */
    private static boolean esPostA(HttpServletRequest peticion, String rutaExacta) {
        if (!HttpMethod.POST.name().equals(peticion.getMethod())) {
            return false;
        }
        String uri = peticion.getRequestURI();
        String contexto = peticion.getContextPath();
        if (uri == null) {
            return false;
        }
        String ruta = (contexto != null && !contexto.isEmpty() && uri.startsWith(contexto))
                ? uri.substring(contexto.length())
                : uri;
        return rutaExacta.equals(ruta);
    }

    /**
     * El cuerpo se escribe a mano y no se lanza una excepción para que la
     * recoja {@code ManejadorErrores}, porque a esta altura de la cadena
     * todavía no hay un controlador del que colgar el manejador: una
     * excepción aquí sale como un 500 del contenedor.
     *
     * El formato es el mismo ProblemDetail que el resto de la API
     * devuelve, de modo que el cliente no tiene que distinguir de dónde
     * vino el error.
     */
    private void rechazar(HttpServletResponse respuesta, String detalle) throws IOException {
        respuesta.setStatus(HttpStatus.FORBIDDEN.value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        respuesta.setCharacterEncoding("UTF-8");
        respuesta.getWriter().write("""
                {"type":"about:blank",\
                "title":"Empresa en modo de consulta",\
                "status":403,\
                "detail":"%s"}""".formatted(detalle));
    }

    /**
     * Que el despacho de error no vuelva a pasar por aquí.
     *
     * Es lo contrario de lo que hace {@link FiltroSesion}, y por un
     * motivo distinto: aquel tiene que correr en el error para que el
     * contexto de seguridad siga puesto y el fallo no se confunda con un
     * 401. Este solo decide si una escritura entra, y la escritura ya se
     * decidió antes de que hubiera un error que despachar. Volver a
     * decidirlo sobre /error solo añadiría una consulta por cada
     * petición fallida.
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }
}

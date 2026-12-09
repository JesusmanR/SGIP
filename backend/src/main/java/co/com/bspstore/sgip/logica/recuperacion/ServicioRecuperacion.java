package co.com.bspstore.sgip.logica.recuperacion;

import co.com.bspstore.sgip.api.dto.MensajeRecuperacion;
import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion;
import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion.CodigoVigente;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.CodigoDeRecuperacionInvalidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.correo.EnviadorDeCorreo;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import co.com.bspstore.sgip.modelo.MotivoRechazo;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Hoy;
import co.com.bspstore.sgip.util.Seguridad;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * La recuperación de la contraseña por correo (RF-65, §5.3 y §5.4 de la spec), del lado de quien
 * llama.
 *
 * <h2>Pedir el código</h2>
 *
 * {@link #solicitar} normaliza lo que llega, entrega el trabajo a {@link TareaDeRecuperacion} (que
 * corre en otro hilo) y responde siempre lo mismo. No toca la base: que la respuesta no dependa de
 * si el correo existe, ni en su texto ni en lo que tarda, es la razón de ser de ese camino.
 *
 * <h2>Confirmarlo</h2>
 *
 * {@link #confirmar} sí es síncrono y transaccional: quien confirma espera la respuesta, y lo que
 * decide (el intento sumado, la fila de la bitácora, la contraseña nueva) debe quedar o no quedar
 * junto. Sus decisiones, en el orden de la spec:
 *
 * <ol>
 *   <li>La contraseña nueva se valida antes de buscar nada: no revela nada del correo.
 *   <li>El usuario se lee con su fila tomada ({@code FOR UPDATE}), como primera lectura, y luego se toma la del código: dos confirmaciones
 *       a la vez se ordenan, y la segunda ve lo que la primera dejó confirmado.
 *   <li>Toda causa de rechazo (sin usuario, inactivo, sin código, código agotado o cuenta con
 *       demasiados fallos) gasta <b>un</b> {@link Seguridad#verificar} contra
 *       {@link Seguridad#HASH_FICTICIO}, igual que la rama que sí compara. El código nunca se
 *       compara con {@code equals}: solo con el verificador, que compara en tiempo constante.
 *   <li>Un código errado suma un intento. Todos los rechazos dejan la fila de bitácora
 *       {@code RECUPERACION_CODIGO_INVALIDO}, que cuenta para el tope de fallos de la cuenta.
 *   <li>Un código correcto se usa, cambia la contraseña, desbloquea la cuenta y cierra todas sus
 *       sesiones; el aviso por correo sale después del commit.
 * </ol>
 *
 * <h2>Transacción</h2>
 *
 * {@code READ_COMMITTED}: con el REPEATABLE READ por omisión de MySQL, la lectura de los fallos de
 * la cuenta usaría la foto de la primera consulta, anterior a esperar el turno, y no vería el
 * fallo que la otra confirmación acaba de dejar. {@code noRollbackFor}: el 400 no puede revertir el
 * intento ni la bitácora que lo causaron; sin eso, adivinar el código no tendría límite.
 *
 * <h2>Lo que nunca se escribe</h2>
 *
 * Ningún log lleva el código, la contraseña ni el correo.
 */
@Service
public class ServicioRecuperacion {

    private static final Logger log = LoggerFactory.getLogger(ServicioRecuperacion.class);

    static final String MENSAJE =
            "Si el correo está registrado, te enviamos un código. Revisa también la carpeta de spam.";

    static final String MENSAJE_CONFIRMADA = "Listo. Ya puedes entrar con tu contraseña nueva.";

    static final String ASUNTO_AVISO = "Se cambió tu contraseña de SGIP";

    /** Un código con 5 intentos fallidos ya no se acepta, ni siquiera el correcto. */
    static final int INTENTOS_MAXIMOS = 5;

    /** Los dígitos del código que se envía. */
    static final int LARGO_DEL_CODIGO = 6;

    /** Lo que se registra cuando no llega correo: la bitácora no admite nulos en esa columna. */
    static final String CORREO_VACIO = "(vacío)";

    private static final String ORIGEN_DESCONOCIDO = "(desconocido)";
    private static final int CORREO_MAXIMO = 120;
    private static final int ORIGEN_MAXIMO = 60;
    private static final DateTimeFormatter FECHA_DEL_AVISO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final TareaDeRecuperacion tarea;
    private final UsuarioRepositorio usuarios;
    private final AuditoriaAccesoRepositorio auditoria;
    private final RepositorioCodigosRecuperacion codigos;
    private final ServicioSesion sesiones;
    private final EnviadorDeCorreo enviador;
    private final Clock reloj;

    public ServicioRecuperacion(TareaDeRecuperacion tarea, UsuarioRepositorio usuarios,
                                AuditoriaAccesoRepositorio auditoria, RepositorioCodigosRecuperacion codigos,
                                ServicioSesion sesiones, EnviadorDeCorreo enviador, Clock reloj) {
        this.tarea = tarea;
        this.usuarios = usuarios;
        this.auditoria = auditoria;
        this.codigos = codigos;
        this.sesiones = sesiones;
        this.enviador = enviador;
        this.reloj = reloj;
    }

    /**
     * Pide un código de recuperación para un correo. Responde siempre lo mismo (exista o no el correo); el trabajo
     * real lo hace {@link TareaDeRecuperacion} en segundo plano, para que ni el contenido ni el tiempo de la respuesta
     * revelen si el correo está registrado.
     */
    public MensajeRecuperacion solicitar(String correo, String origen) {
        // El origen se recorta aquí, una sola vez: es el valor que la bitácora guarda y el mismo con
        // el que se cuenta el tope por IP. Si se recortara solo al guardar, el conteo no lo vería.
        tarea.procesar(normalizar(correo), recortarOrigen(origen));
        return new MensajeRecuperacion(MENSAJE);
    }

    /**
     * Confirma el código y pone la contraseña nueva; ver la descripción de la clase para el orden y
     * las razones.
     *
     * @param origen sin recortar: se recorta aquí con {@link #recortarOrigen}, el mismo valor con el
     *               que la solicitud guarda y cuenta el tope por IP
     * @throws co.com.bspstore.sgip.logica.ClaveNuevaInvalidaException si la contraseña es corta
     * @throws CodigoDeRecuperacionInvalidoException por cualquier causa de rechazo; es siempre la
     *                                               misma y no dice cuál fue
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = CodigoDeRecuperacionInvalidoException.class)
    public MensajeRecuperacion confirmar(String correo, String codigo, String nueva, String origen) {
        // 1. La contraseña nueva, antes de buscar nada: así el 400 por una clave corta no dice si el
        // correo existe, y un código bueno no se gasta con una contraseña que igual se rechazaría.
        ServicioAutenticacion.exigirLargoDeClaveNueva(nueva);

        // El correo, el origen y la hora se fijan una vez; el código escrito se acota para que un texto enorme no cueste más de derivar.
        String correoNormalizado = normalizar(correo);
        String origenRecortado = recortarOrigen(origen);
        LocalDateTime ahora = Hoy.ahora(reloj);
        // Con un nulo, verificar vuelve sin calcular nada; con un texto vacío cuesta lo mismo que cualquiera.
        // Un código de más de 6 caracteres no puede ser el correcto: cuenta como errado, sin otra
        // excepción, y se recorta a 7 para que un texto enorme no cueste más de derivar.
        String candidato = codigo == null ? "" : codigo.trim();
        if (candidato.length() > LARGO_DEL_CODIGO) {
            candidato = candidato.substring(0, LARGO_DEL_CODIGO + 1);
        }

        // 2. El usuario, leído con su fila tomada y antes que la del código: ese es el turno de las
        // confirmaciones de una misma cuenta. Es la primera lectura de la transacción a propósito:
        // si otra transacción tenía la fila (un administrador que desactiva la cuenta, un ingreso
        // fallido que la bloquea), aquí se espera y se decide con lo que ella confirmó. «Activo» se
        // comprueba después de esa espera, no antes.
        Usuario usuario = usuarios.bloquearPorCorreo(correoNormalizado).orElse(null);
        if (usuario == null || !usuario.isActivo()) {
            throw rechazarSinComparar(usuario, correoNormalizado, candidato, origenRecortado);
        }

        // 3. El código vigente, con su fila tomada hasta el final de la transacción.
        Optional<CodigoVigente> vigente = codigos.bloquearVigente(usuario.getId(), ahora);

        // 4. Los rechazos que no comparan: sin código, código agotado o cuenta con demasiados fallos.
        if (vigente.isEmpty() || vigente.get().intentos() >= INTENTOS_MAXIMOS
                || codigos.contarFallosDeRecuperacion(usuario.getId(), ahora.minusHours(24))
                >= TareaDeRecuperacion.FALLOS_POR_DIA) {
            throw rechazarSinComparar(usuario, correoNormalizado, candidato, origenRecortado);
        }

        // 5. La comprobación. Un solo cálculo, igual de caro que el de las ramas de arriba.
        CodigoVigente codigoVigente = vigente.get();
        if (!Seguridad.verificar(candidato, codigoVigente.hash())) {
            codigos.sumarIntento(codigoVigente.id());
            auditoria.save(AuditoriaAcceso.evento(usuario, correoNormalizado, false,
                    MotivoRechazo.RECUPERACION_CODIGO_INVALIDO, origenRecortado));
            throw new CodigoDeRecuperacionInvalidoException();
        }

        // 6. El código acertó: se gasta, cambia la contraseña, se desbloquea la cuenta y se cierran
        // todas sus sesiones. Todo junto o nada: de otro modo la clave quedaría cambiada con abiertas
        // las sesiones de quien la tenía, que es justo lo que se quiere impedir.
        codigos.marcarUsado(codigoVigente.id(), ahora);
        usuario.cambiarClave(Seguridad.derivar(nueva));
        usuario.desbloquear();
        sesiones.cerrarLasDe(usuario.getId());
        auditoria.save(AuditoriaAcceso.evento(usuario, correoNormalizado, true,
                MotivoRechazo.RECUPERACION_EXITOSA, origenRecortado));

        // 7. Se avisa por correo del cambio, pero solo si la transacción se confirma.
        String destino = usuario.getCorreo();
        String aviso = "Tu contraseña de SGIP se cambió el " + FECHA_DEL_AVISO.format(ahora)
                + ". Si no fuiste tú, avisa de inmediato al administrador de tu empresa.";
        despuesDelCommit(() -> enviarAviso(destino, aviso));
        return new MensajeRecuperacion(MENSAJE_CONFIRMADA);
    }

    /**
     * El rechazo de las ramas en las que no hay un código que comparar: gasta una verificación
     * contra el hash ficticio para que tarde lo mismo que la que compara, y deja la fila de la
     * bitácora. Devuelve la excepción para que quien llama la lance y el compilador lo vea.
     */
    private CodigoDeRecuperacionInvalidoException rechazarSinComparar(Usuario usuarioONull, String correo,
                                                                      String candidato, String origen) {
        Seguridad.verificar(candidato, Seguridad.HASH_FICTICIO);
        auditoria.save(AuditoriaAcceso.evento(usuarioONull, correo, false,
                MotivoRechazo.RECUPERACION_CODIGO_INVALIDO, origen));
        return new CodigoDeRecuperacionInvalidoException();
    }

    /** Ejecuta la acción cuando la transacción confirma (o de inmediato si no hay transacción): si se revierte, no se envía nada. */
    private void despuesDelCommit(Runnable accion) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // Sin transacción todo lo anterior ya quedó escrito: no hay nada que esperar.
            accion.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                accion.run();
            }
        });
    }

    /**
     * El contrato del enviador es no lanzar; esto es el cinturón. Un fallo en afterCommit llegaría a
     * quien confirmó como un error aunque la contraseña ya cambió. Se anota solo la clase del error:
     * ni el correo, ni el texto, ni el código.
     */
    private void enviarAviso(String destino, String texto) {
        try {
            enviador.enviar(destino, ASUNTO_AVISO, texto);
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el aviso de cambio de contraseña ({}).", e.getClass().getName());
        }
    }

    /**
     * Quita espacios, pasa a minúsculas y recorta a lo que cabe en la bitácora. Se recorta al final
     * porque al bajar ciertas mayúsculas el texto puede alargarse. Un correo ausente se registra
     * como «(vacío)». Es pública porque la confirmación del código busca al usuario con el mismo
     * criterio.
     */
    public static String normalizar(String correo) {
        String normalizado = correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
        if (normalizado.isEmpty()) {
            return CORREO_VACIO;
        }
        return normalizado.length() <= CORREO_MAXIMO ? normalizado : normalizado.substring(0, CORREO_MAXIMO);
    }

    /**
     * El origen tal como se guarda en la bitácora y se cuenta para el tope por IP: a lo sumo 60
     * caracteres, y «(desconocido)» si no llega. Es pública para que la confirmación registre y
     * cuente con el mismo valor.
     */
    public static String recortarOrigen(String origen) {
        if (origen == null || origen.isBlank()) {
            return ORIGEN_DESCONOCIDO;
        }
        return origen.length() <= ORIGEN_MAXIMO ? origen : origen.substring(0, ORIGEN_MAXIMO);
    }
}

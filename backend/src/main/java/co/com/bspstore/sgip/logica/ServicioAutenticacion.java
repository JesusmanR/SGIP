package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.CuentaNoUsableGoogleException;
import co.com.bspstore.sgip.logica.google.IdentidadGoogle;
import co.com.bspstore.sgip.logica.google.SinCuentaGoogleException;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import co.com.bspstore.sgip.modelo.MotivoRechazo;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Seguridad;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class ServicioAutenticacion {

    /** El mismo mínimo que el alta de usuario y el inicializador. */
    private static final int CLAVE_MINIMA = 8;

    /**
     * Un tope por arriba: una clave sin límite haría que derivarla fuera un gasto a gusto de quien pide.
     * Es el mismo de las altas y de {@code SolicitudCambioClave} (100); una prueba lo compara con ellos.
     */
    public static final int CLAVE_MAXIMA = 100;

    private final UsuarioRepositorio usuarios;
    private final AuditoriaAccesoRepositorio auditoria;
    private final ServicioSesion sesiones;
    private final Clock reloj;
    private final int intentosMaximos;
    private final PoliticaDeBloqueo bloqueo;

    /**
     * El instante del bloqueo y su vencimiento se miden con el reloj de la
     * aplicación, el mismo en los dos lados: la columna solo guarda el instante
     * y la base nunca decide si venció (ADR-0028). El plazo lo dice
     * {@link PoliticaDeBloqueo}, el mismo que usa la lista de usuarios de la plataforma.
     */
    public ServicioAutenticacion(UsuarioRepositorio usuarios,
                                 AuditoriaAccesoRepositorio auditoria,
                                 ServicioSesion sesiones,
                                 Clock reloj,
                                 @Value("${sgip.seguridad.intentos-maximos:5}") int intentosMaximos,
                                 PoliticaDeBloqueo bloqueo) {
        this.usuarios = usuarios;
        this.auditoria = auditoria;
        this.sesiones = sesiones;
        this.reloj = reloj;
        this.intentosMaximos = intentosMaximos;
        this.bloqueo = bloqueo;
    }

    /**
     * El largo mínimo y máximo de una contraseña nueva, con el mismo texto cuando la cambia quien tiene la
     * sesión abierta y cuando la pone quien la recuperó por correo.
     */
    public static void exigirLargoDeClaveNueva(String nueva) {
        if (nueva == null || nueva.length() < CLAVE_MINIMA) {
            throw new ClaveNuevaInvalidaException(
                    "La contraseña nueva debe tener al menos " + CLAVE_MINIMA + " caracteres.");
        }
        if (nueva.length() > CLAVE_MAXIMA) {
            throw new ClaveNuevaInvalidaException(
                    "La contraseña nueva no puede pasar de " + CLAVE_MAXIMA + " caracteres.");
        }
    }

    /** El resultado de un ingreso: quién entró y el token de la sesión que se le abrió. */
    public record Ingreso(Usuario usuario, String token) {
        /** Un registro imprime todos sus campos; el token no debe llegar a un log por accidente. */
        @Override
        public String toString() {
            return "Ingreso[***]";
        }
    }

    /**
     * El ingreso entero (CU-01): comprueba las credenciales y abre la sesión en UNA sola transacción.
     *
     * La fila del usuario se toma con {@code SELECT ... FOR UPDATE} al empezar y se suelta al
     * confirmar. Así un ingreso con la clave vieja que comprueba la clave mientras otra transacción
     * la cambia (la confirmación de una recuperación, {@link #cambiarClave}) espera su turno y
     * decide con lo que aquella dejó confirmado; y la sesión que abre después queda dentro de su
     * turno, no después de que la otra cerró todas las sesiones. Con dos transacciones (comprobar y
     * luego abrir) esa sesión sobrevivía al cambio de clave.
     *
     * La misma toma de la fila ordena los fallos: el que decide un bloqueo parte del contador que
     * dejó el último confirmado, y la bitácora y el usuario se escriben bajo un mismo bloqueo, sin
     * el interbloqueo de tomar primero la compartida (la llave foránea de la bitácora) y luego la
     * exclusiva.
     *
     * {@code READ_COMMITTED}: tras esperar, lo que se lee es lo confirmado, no una foto de antes.
     * {@code noRollbackFor}: un ingreso fallido tiene que confirmar su contador y su bitácora pese
     * a la excepción; si se revirtieran, la clave se podría adivinar sin límite.
     *
     * Costo aceptado (ADR-0036): dos ingresos de la misma cuenta se atienden uno tras otro durante
     * el cálculo de la clave, unos 100 ms. Cuentas distintas no se estorban.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = CredencialesInvalidasException.class)
    public Ingreso ingresar(String correo, String clave, String origen, String dispositivo) {
        // 1. Se comprueban las credenciales (con la fila del usuario bloqueada) y, si valen, se abre la sesión en la misma transacción.
        Usuario usuario = autenticar(correo, clave, origen);
        // 2. Se abre la sesión y se obtiene su token; solo el hash del token se guarda.
        String token = sesiones.abrir(usuario, origen, dispositivo);
        return new Ingreso(usuario, token);
    }

    /**
     * La entrada con Google: la credencial ya la verificó quien llama, fuera de esta transacción, para no tener la fila
     * tomada mientras se espera a Google.
     *
     * El vínculo es el {@code sub} de Google, nunca solo el correo (toma anticipada). La fila se toma con
     * {@code SELECT ... FOR UPDATE} como primera lectura, igual que en {@link #ingresar}: un cambio de clave, una
     * desactivación o un bloqueo en curso se esperan y se decide con lo confirmado. Las reglas de cuenta usable son las
     * mismas del ingreso con clave; no hay clave que derivar.
     *
     * Sin cuenta vinculada no se escribe nada: si el correo ya tiene cuenta (con clave), {@link CuentaConClaveException};
     * si no, {@link SinCuentaGoogleException}, para que el front lleve al registro.
     *
     * {@code noRollbackFor}: el rechazo de una cuenta inactiva o bloqueada confirma su bitácora pese a la excepción.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = CuentaNoUsableGoogleException.class)
    public Ingreso ingresarConGoogle(IdentidadGoogle identidad, String origen, String dispositivo) {
        // 1. La cuenta vinculada a ese sub, con su fila tomada.
        Usuario usuario = usuarios.bloquearPorGoogleSub(identidad.sub()).orElse(null);
        if (usuario == null) {
            if (usuarios.existsByCorreo(identidad.correo())) {
                throw new CuentaConClaveException();
            }
            throw new SinCuentaGoogleException(identidad.correo(), identidad.nombre());
        }
        // 2. Inactiva, vencimiento del bloqueo y bloqueada, como en el ingreso con clave.
        exigirCuentaUsable(usuario, motivo -> {
            auditoria.save(AuditoriaAcceso.fallido(usuario, usuario.getCorreo(), motivo, origen));
            return new CuentaNoUsableGoogleException();
        });
        // 3. Ingreso correcto: se limpian los intentos, queda en la bitácora y se abre la sesión.
        usuario.registrarIngresoExitoso();
        auditoria.save(AuditoriaAcceso.exitoso(usuario, origen));
        String token = sesiones.abrir(usuario, origen, dispositivo);
        return new Ingreso(usuario, token);
    }

    /**
     * Las credenciales, sin transacción propia: se ejecuta dentro de la de {@link #ingresar}. Por eso
     * no es pública. Leer al usuario con {@code bloquearPorCorreo} tiene que ser la PRIMERA lectura
     * de la transacción: si la entidad ya estuviera en el contexto de persistencia, Hibernate
     * devolvería esa foto y no la fila bloqueada.
     */
    Usuario autenticar(String correo, String clave, String origen) {
        // 1. El correo se normaliza: sin espacios y en minúsculas.
        String normalizado = correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);

        // 2. Se busca al usuario con su fila bloqueada. Todos los rechazos (inexistente, inactiva, bloqueada, clave errada)
        //    lanzan la misma excepción, para no revelar qué correos existen.
        Usuario usuario = usuarios.bloquearPorCorreo(normalizado).orElse(null);
        if (usuario == null) {
            throw rechazarSinClave(null, normalizado, MotivoRechazo.USUARIO_INEXISTENTE, clave, origen);
        }
        // 3. Inactiva, vencimiento del bloqueo y bloqueada: las reglas que comparte con la entrada con Google.
        exigirCuentaUsable(usuario, motivo -> rechazarSinClave(usuario, normalizado, motivo, clave, origen));
        // 4. Se comprueba la clave; un fallo suma un intento y puede bloquear la cuenta.
        if (!comprobarClave(clave, usuario.getClaveHash())) {
            usuario.registrarIntentoFallido(intentosMaximos, ahora());
            throw rechazar(usuario, normalizado, MotivoRechazo.CLAVE_INCORRECTA, origen);
        }

        // 5. Ingreso correcto: se limpian los intentos y se deja constancia en la auditoría.
        usuario.registrarIngresoExitoso();
        auditoria.save(AuditoriaAcceso.exitoso(usuario, origen));
        return usuario;
    }

    /**
     * Cómo rechaza cada puerta de ingreso una cuenta que no se puede usar: deja la bitácora y devuelve la excepción,
     * que {@link #exigirCuentaUsable} lanza. Devolverla, y no lanzarla dentro, hace que el compilador garantice que
     * el rechazo corta el ingreso. La del ingreso con clave gasta antes el tiempo de derivar una clave ficticia; la de
     * Google no tiene clave que derivar.
     */
    @FunctionalInterface
    interface Rechazo {
        RuntimeException rechazar(MotivoRechazo motivo);
    }

    /**
     * Las reglas de cuenta usable, en un solo lugar para el ingreso con clave y la entrada con Google: inactiva,
     * vencimiento del bloqueo y bloqueada, en ese orden. Al vencer el plazo la cuenta se limpia antes de seguir: los
     * intentos vuelven a cero y un error no la bloquea de inmediato otra vez.
     */
    private void exigirCuentaUsable(Usuario usuario, Rechazo rechazo) {
        if (!usuario.isActivo()) {
            throw rechazo.rechazar(MotivoRechazo.CUENTA_INACTIVA);
        }
        if (bloqueo.vencido(usuario, ahora())) {
            usuario.desbloquear();
        }
        if (usuario.isBloqueado()) {
            throw rechazo.rechazar(MotivoRechazo.CUENTA_BLOQUEADA);
        }
    }

    /**
     * Levanta el bloqueo por intentos fallidos. Devuelve false si el
     * usuario no existe, para que la capa web conteste 404 sin que esta
     * clase tenga que saber de códigos HTTP.
     */
    @Transactional
    /**
     * Levanta el bloqueo de una cuenta de la propia empresa (RF-12).
     *
     * El identificador llega por la ruta, de modo que el usuario se busca
     * acotado por la empresa de quien pide y no por {@code findById}. Con
     * el buscador heredado, el administrador de un comercio podía
     * desbloquear a un usuario de otro: el identificador es único en toda
     * la plataforma y la anotación de rol del controlador solo comprueba
     * que quien pide sea administrador, no de qué empresa. Es la RN-16
     * aplicada a la tabla de usuarios.
     *
     * Devuelve falso tanto si el usuario no existe como si es de otra
     * empresa, y el controlador responde 404 en los dos casos. No es
     * descuido: un 403 para lo ajeno confirmaría que ese usuario existe,
     * que es más de lo que quien pregunta tiene derecho a saber.
     */
    public boolean desbloquear(Integer usuarioId) {
        return usuarios.findByIdAndEmpresaId(usuarioId, ContextoEmpresa.empresaActual())
                .map(u -> {
                    u.desbloquear();
                    return true;
                })
                .orElse(false);
    }

    /**
     * Cambia la contraseña de quien tiene la sesión abierta y le quita la
     * obligación de cambiarla.
     *
     * El identificador sale de la sesión autenticada y no de la petición,
     * así que no se acota por empresa: el super administrador no tiene
     * ninguna y también debe poder cambiar la suya. Lo que se busca es la
     * identidad de quien pide, no un recurso ajeno.
     *
     * Pedir la actual no es un trámite. Con la sesión robada, la
     * contraseña nueva le daría al ladrón una cuenta propia; por eso
     * equivocarse cuenta como un intento fallido y a los mismos intentos
     * que el ingreso la cuenta se bloquea. Y por eso la transacción no se
     * revierte con esa excepción: si lo hiciera, el contador nunca
     * avanzaría y se podría adivinar sin límite.
     *
     * Cambiar la clave y cerrar las demás sesiones (todas menos la del
     * {@code tokenActual}) es una sola unidad: van en esta transacción, y
     * {@link ServicioSesion#cerrarLasDemasDe} se une a ella. Si el cierre falla, la
     * clave no cambia; de otro modo quedaría cambiada con abiertas las sesiones de
     * quien la conocía, que es justo lo que el cierre quiere impedir.
     *
     * Ningún mensaje ni registro lleva la contraseña, ni la actual ni la
     * nueva.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED,
            noRollbackFor = {ClaveActualIncorrectaException.class, CuentaBloqueadaException.class})
    public void cambiarClave(Integer usuarioId, String actual, String nueva, String origen,
                             String tokenActual) {
        // Con su fila tomada y como primera lectura: un ingreso con la clave vieja que esté
        // comprobándola espera aquí, y la sesión que abra después queda cerrada por esta
        // transacción; si entra antes, la clave vieja ya no vale. Ver ingresar.
        // 1. Se toma al usuario de la sesión con su fila bloqueada.
        Usuario usuario = usuarios.bloquearPorId(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El usuario no existe."));

        // 2. El bloqueo por intentos: se aplica su vencimiento y, si la cuenta sigue bloqueada, se rechaza sin contar intento.
        // El mismo vencimiento que en el ingreso: al cumplirse el plazo, los
        // intentos vuelven a cero también por esta puerta.
        if (bloqueo.vencido(usuario, ahora())) {
            usuario.desbloquear();
        }
        // El bloqueo no cierra las sesiones abiertas (ADR-0028), así que esta
        // puerta se alcanza con la cuenta bloqueada y tiene que cerrarla ella:
        // con la actual correcta, de otro modo, la contraseña se cambiaría. No
        // cuenta intento ni alarga el plazo, y queda en la auditoría como en el
        // ingreso.
        if (usuario.isBloqueado()) {
            auditoria.save(AuditoriaAcceso.fallido(usuario, usuario.getCorreo(),
                    MotivoRechazo.CUENTA_BLOQUEADA, origen));
            throw new CuentaBloqueadaException(bloqueo.minutos());
        }
        // 3. La clave actual debe ser la correcta: un fallo cuenta como intento y puede bloquear la cuenta.
        if (!Seguridad.verificar(actual, usuario.getClaveHash())) {
            usuario.registrarIntentoFallido(intentosMaximos, ahora());
            // Queda en la misma auditoría que los fallos del ingreso: es la
            // misma adivinanza, hecha desde una sesión abierta.
            auditoria.save(AuditoriaAcceso.fallido(usuario, usuario.getCorreo(),
                    MotivoRechazo.CLAVE_INCORRECTA, origen));
            throw new ClaveActualIncorrectaException();
        }
        // 4. La clave nueva debe cumplir el largo permitido y ser distinta de la actual.
        exigirLargoDeClaveNueva(nueva);
        if (nueva.equals(actual)) {
            throw new ClaveNuevaInvalidaException(
                    "La contraseña nueva debe ser distinta de la actual.");
        }

        usuario.registrarIngresoExitoso();
        // 5. Se guarda solo la clave derivada (hash) y se cierran las demás sesiones del usuario en la misma transacción.
        usuario.cambiarClave(Seguridad.derivar(nueva));
        sesiones.cerrarLasDemasDe(usuarioId, tokenActual);
    }

    /**
     * Único punto por el que el ingreso gasta el tiempo de derivar la clave.
     * Es visible en el paquete para que las pruebas comprueben que cada rama
     * pasa por aquí sin medir tiempos, que serían frágiles.
     */
    boolean comprobarClave(String clave, String hash) {
        return Seguridad.verificar(clave, hash);
    }

    /**
     * Rechaza una rama en la que no hay clave que comprobar, tras gastar el
     * mismo tiempo que la rama de la clave errada. Lo que se audita no cambia.
     * Devuelve la excepción para que quien llama la lance.
     */
    private CredencialesInvalidasException rechazarSinClave(Usuario usuario, String correo, MotivoRechazo motivo,
                                                            String clave, String origen) {
        comprobarClave(clave, Seguridad.HASH_FICTICIO);
        return rechazar(usuario, correo, motivo, origen);
    }

    /**
     * Deja el intento fallido en la auditoría y devuelve la excepción única de credenciales inválidas, para que quien
     * llama la lance.
     */
    private CredencialesInvalidasException rechazar(Usuario usuario, String correo, MotivoRechazo motivo,
                                                    String origen) {
        auditoria.save(AuditoriaAcceso.fallido(usuario, correo, motivo, origen));
        return new CredencialesInvalidasException(bloqueo.minutos());
    }

    /** La hora actual según el reloj de la aplicación. */
    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }
}
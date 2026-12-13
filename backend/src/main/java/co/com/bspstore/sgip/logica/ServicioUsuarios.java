package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.SolicitudEdicionUsuario;
import co.com.bspstore.sgip.api.dto.SolicitudUsuario;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.RolRepositorio;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Seguridad;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Los usuarios del propio negocio, administrados por su administrador
 * (RF-12).
 *
 * Dos garantías gobiernan toda la clase, y las dos se consiguen por
 * omisión antes que por validación:
 *
 * <ul>
 *   <li><b>La empresa sale del contexto, nunca de la petición.</b> Las
 *       solicitudes no tienen campo de empresa, de modo que no hay
 *       número que mandar para crear o mover un usuario a otro comercio.
 *       Omitir el campo es más fuerte que comprobarlo.</li>
 *   <li><b>Lo ajeno se responde como lo inexistente.</b> Cada búsqueda
 *       va acotada por empresa y devuelve vacío, que el controlador
 *       traduce a 404. Un 403 confirmaría que ese usuario existe en
 *       alguna parte, que es más de lo que quien pregunta tiene derecho
 *       a saber.</li>
 * </ul>
 */
@Service
public class ServicioUsuarios {

    /**
     * Los roles que un administrador de empresa puede repartir.
     *
     * SUPER_ADMIN no está, y es la línea más importante del archivo. Ese
     * rol gobierna el ciclo de vida de todas las empresas y los datos
     * tributarios del país; si un administrador pudiera asignarlo, se
     * daría a sí mismo —o a un cómplice— el mando de la plataforma desde
     * la pantalla de usuarios de su propia tienda. El requisito no lo
     * dice porque no se le ocurrió que hiciera falta decirlo; la RN-17 sí
     * lo implica, al reservar ese papel a quien opera la plataforma.
     *
     * Se enumera lo permitido y no lo prohibido: un rol nuevo que alguien
     * añada mañana no se reparte hasta que se decida que se reparte.
     */
    private static final Set<String> ROLES_ASIGNABLES =
            Set.of("ADMINISTRADOR", "VENDEDOR", "CLIENTE");

    private static final String ROL_ADMINISTRADOR = "ADMINISTRADOR";

    private final UsuarioRepositorio usuarios;
    private final RolRepositorio roles;
    private final RepositorioPlataforma plataforma;
    private final ServicioPlan planes;

    public ServicioUsuarios(UsuarioRepositorio usuarios, RolRepositorio roles,
                            RepositorioPlataforma plataforma, ServicioPlan planes) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.plataforma = plataforma;
        this.planes = planes;
    }

    /** Los usuarios de la empresa de la sesión, ordenados por nombre. */
    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return usuarios.findByEmpresaIdOrderByNombre(ContextoEmpresa.empresaActual());
    }

    /** Un usuario de la empresa de la sesión; vacío si no existe o es de otra empresa (el controlador responde 404). */
    @Transactional(readOnly = true)
    public Optional<Usuario> buscar(Integer usuarioId) {
        return usuarios.findByIdAndEmpresaId(usuarioId, ContextoEmpresa.empresaActual());
    }

    /**
     * Crea un usuario en la empresa de la sesión. El correo debe ser único en toda la plataforma y el rol uno de los
     * que un administrador puede repartir; la clave se guarda derivada (hash), nunca en claro. No se crea si el plan
     * de la empresa ya tiene todos los usuarios activos que permite.
     *
     * Va en READ COMMITTED: con el REPEATABLE READ de la base, la primera lectura corriente de la transacción fija
     * la «foto» y el conteo, hecho tras esperar el turno de otra alta, no vería lo que esa alta confirmó. Con READ
     * COMMITTED cada lectura ve lo ya confirmado (como en {@code ServicioRecuperacion}).
     *
     * @throws LimitePlanException si el plan no deja otro usuario activo
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Usuario crear(SolicitudUsuario solicitud) {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 0. El tope del plan, con el turno de la suscripción tomado antes de contar (en esta misma transacción).
        exigirCupo(empresa);
        // 1. El correo se normaliza (sin espacios, en minúsculas) para que la unicidad no dependa de cómo se escriba.
        String correo = solicitud.correo().trim().toLowerCase(Locale.ROOT);

        // 2. Se rechaza un correo que ya use cualquier usuario de la plataforma.
        // La unicidad del correo es de toda la plataforma, no de la
        // empresa: es la credencial con la que se entra y el ingreso no
        // sabe todavía a qué comercio pertenece quien escribe.
        if (usuarios.existsByCorreo(correo)) {
            throw new CorreoRepetidoException(
                    "El correo " + correo + " ya pertenece a un usuario de la plataforma.");
        }

        // 3. Se valida el rol y se crea el usuario con la clave derivada, ligado a la empresa de la sesión.
        Rol rol = rolAsignable(solicitud.rol());
        Usuario nuevo = new Usuario(rol, solicitud.nombre().trim(), correo,
                Seguridad.derivar(solicitud.clave()));
        nuevo.asignarEmpresa(empresa);
        return usuarios.save(nuevo);
    }

    /**
     * Cambia el nombre y el rol. Vacío si el usuario no es de esta
     * empresa.
     *
     * Bajar de rol al último administrador activo se niega por lo mismo
     * que desactivarlo: dejaría la empresa sin nadie que pueda
     * administrarla.
     */
    @Transactional
    public Optional<Usuario> actualizar(Integer usuarioId, SolicitudEdicionUsuario solicitud) {
        // 1. Se busca al usuario dentro de la empresa de la sesión; lo ajeno se trata como inexistente.
        Integer empresa = ContextoEmpresa.empresaActual();
        Optional<Usuario> encontrado = usuarios.findByIdAndEmpresaId(usuarioId, empresa);
        if (encontrado.isEmpty()) {
            return Optional.empty();
        }
        Usuario usuario = encontrado.get();
        // 2. Se valida el rol pedido y se mira si el cambio dejaría a la empresa sin administrador activo.
        Rol rol = rolAsignable(solicitud.rol());

        boolean dejaDeSerAdministrador = ROL_ADMINISTRADOR.equals(usuario.getRol().getNombre())
                && !ROL_ADMINISTRADOR.equals(rol.getNombre())
                && usuario.isActivo();
        if (dejaDeSerAdministrador) {
            exigirOtroAdministrador(empresa,
                    "Es el único administrador activo de la empresa. "
                            + "Nombra otro antes de cambiarle el rol.");
        }

        // 3. Se guarda el nombre y el rol nuevos.
        usuario.reasignar(solicitud.nombre().trim(), rol);
        return Optional.of(usuarios.save(usuario));
    }

    /**
     * Desactiva una cuenta, que no es borrarla: la auditoría de accesos
     * y todo lo que esa persona registró siguen apuntando a ella.
     *
     * Se niega en dos casos. Contra uno mismo, porque quien se desactiva
     * pierde la sesión a mitad de la operación y no tiene cómo
     * deshacerla. Y contra el último administrador activo, porque la
     * empresa quedaría sin nadie que pueda crear usuarios —eso es cosa de
     * su administrador, y el super administrador no entra en los
     * comercios (RN-17)—, de modo que recuperarla pediría intervenir la
     * base a mano.
     *
     * @return la cuenta desactivada; vacío si no es de esta empresa
     */
    @Transactional
    public Optional<Usuario> desactivar(Integer usuarioId) {
        // 1. Se busca al usuario dentro de la empresa de la sesión; lo ajeno se trata como inexistente.
        Integer empresa = ContextoEmpresa.empresaActual();
        Optional<Usuario> encontrado = usuarios.findByIdAndEmpresaId(usuarioId, empresa);
        if (encontrado.isEmpty()) {
            return Optional.empty();
        }
        Usuario usuario = encontrado.get();

        // 2. Nadie desactiva su propia cuenta.
        if (usuarioId.equals(quienPregunta())) {
            throw new UltimoAdministradorException(
                    "No puedes desactivar tu propia cuenta: perderías la sesión sin "
                            + "poder deshacerlo. Pídeselo a otro administrador.");
        }
        // 3. Ni deja a la empresa sin administrador activo.
        if (ROL_ADMINISTRADOR.equals(usuario.getRol().getNombre()) && usuario.isActivo()) {
            exigirOtroAdministrador(empresa,
                    "Es el único administrador activo de la empresa. "
                            + "Nombra otro antes de desactivarlo.");
        }

        // 4. Se desactiva y se guarda.
        usuario.desactivar();
        return Optional.of(usuarios.save(usuario));
    }

    /**
     * Vuelve a habilitar una cuenta desactivada de la empresa. Vacío si no es de esta empresa.
     *
     * Reactivar suma un usuario activo, así que pasa por el tope del plan; reactivar a quien ya está activo no
     * suma a nadie y no lo comprueba (un cupo lleno no debe hacer fallar una repetición inofensiva).
     *
     * Va en READ COMMITTED por lo mismo que {@link #crear}: la cuenta se lee antes de esperar el turno.
     *
     * @throws LimitePlanException si la cuenta está inactiva y el plan no deja otro usuario activo
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<Usuario> activar(Integer usuarioId) {
        Integer empresa = ContextoEmpresa.empresaActual();
        return usuarios.findByIdAndEmpresaId(usuarioId, empresa)
                .map(u -> {
                    if (!u.isActivo()) {
                        exigirCupo(empresa);
                    }
                    u.activar();
                    return usuarios.save(u);
                });
    }

    /**
     * El rol pedido, si es uno de los que un administrador reparte.
     *
     * Un rol desconocido y un rol no asignable se distinguen en el
     * mensaje pero acaban en el mismo sitio: el administrador no puede
     * usarlo. No se filtra el que exista pero no se reparta diciendo «no
     * existe», porque entonces nadie entendería por qué «SUPER_ADMIN» no
     * funciona.
     */
    private Rol rolAsignable(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim().toUpperCase(Locale.ROOT);
        if (!ROLES_ASIGNABLES.contains(limpio)) {
            throw new RolNoAsignableException(
                    "El administrador de una empresa puede asignar "
                            + String.join(", ", ordenados()) + ". El rol «" + limpio
                            + "» no está entre ellos.");
        }
        return roles.findByNombre(limpio).orElseThrow(() -> new IllegalStateException(
                "El rol " + limpio + " no está en la base. La semilla de la V7 no se aplicó."));
    }

    /** Ordenados para que el mensaje de error no cambie entre llamadas. */
    private static List<String> ordenados() {
        return ROLES_ASIGNABLES.stream().sorted().toList();
    }

    /**
     * Falla si sumar un usuario activo pasaría el tope del plan que rige hoy (el efectivo: con la prueba vigente,
     * Pro). Toma antes la fila de la suscripción: dos altas a la vez con un solo cupo se ordenan ahí, y la
     * segunda cuenta ya al primero. Tiene que llamarse dentro de la transacción que luego guarda.
     */
    private void exigirCupo(Integer empresa) {
        plataforma.bloquearSuscripcion(empresa);
        Plan plan = planes.planEfectivo(empresa);
        if (usuarios.countByEmpresaIdAndActivoTrue(empresa) >= plan.maxUsuarios()) {
            throw LimitePlanException.deUsuarios(plan);
        }
    }

    /** Falla con {@code mensaje} si la empresa tiene un solo administrador activo (el que se está tocando). */
    private void exigirOtroAdministrador(Integer empresa, String mensaje) {
        long administradores = usuarios.countByEmpresaIdAndRol_NombreAndActivoTrue(
                empresa, ROL_ADMINISTRADOR);
        if (administradores <= 1) {
            throw new UltimoAdministradorException(mensaje);
        }
    }

    /** El id del usuario que hace la petición, tomado del contexto de seguridad. */
    private Integer quienPregunta() {
        return ContextoEmpresa.actual()
                .map(UsuarioAutenticado::usuarioId)
                .orElseThrow(() -> new IllegalStateException(
                        "Operación sin usuario en el contexto. Revise la cadena de seguridad."));
    }
}

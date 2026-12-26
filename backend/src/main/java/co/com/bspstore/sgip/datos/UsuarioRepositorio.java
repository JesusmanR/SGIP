package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.Usuario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Acceso a los usuarios ({@code usuarios}). Los métodos de consulta llevan la empresa para que un administrador no
 * pueda tocar usuarios de otro comercio; los que bloquean la fila se usan en las puertas que cambian o adivinan una
 * clave (ingreso, cambio y recuperación).
 */
public interface UsuarioRepositorio extends JpaRepository<Usuario, Integer> {

    /** Si ya hay un usuario con ese correo en toda la plataforma (el correo es único global). */
    boolean existsByCorreo(String correo);

    /**
     * El usuario con su fila tomada ({@code SELECT ... FOR UPDATE}) hasta el final de la transacción
     * de quien llama, que debe tener una abierta.
     *
     * Lo usan la recuperación de la contraseña (solicitud y confirmación) y el ingreso; el cambio de
     * la propia contraseña ({@code cambiarClave}) usa {@link #bloquearPorId} para lo mismo. Es el turno
     * de las puertas que cambian o adivinan la clave de una cuenta: dos de ellas sobre una misma
     * cuenta se ordenan aquí, y lo que se lee es lo que la anterior dejó confirmado. Por eso debe ser
     * la PRIMERA lectura del usuario en la transacción: si el usuario ya estuviera en el contexto de
     * persistencia, Hibernate devolvería esa foto y no la fila bloqueada, y una cuenta desactivada o
     * bloqueada mientras se espera se decidiría con datos viejos.
     * Un correo sin usuario no toma ningún bloqueo (con READ COMMITTED no hay bloqueo de huecos).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.correo = :correo")
    Optional<Usuario> bloquearPorCorreo(@Param("correo") String correo);

    /**
     * Lo mismo que {@link #bloquearPorCorreo}, por el identificador de la cuenta de Google ({@code google_sub}, V59):
     * la entrada con Google toma la fila antes de decidir, como el ingreso con clave. También debe ser la PRIMERA
     * lectura del usuario en la transacción. Solo lo tienen las cuentas creadas con Google.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.googleSub = :sub")
    Optional<Usuario> bloquearPorGoogleSub(@Param("sub") String sub);

    /**
     * Lo mismo que {@link #bloquearPorCorreo} para quien ya sabe su identificador (el de su sesión):
     * el cambio de la propia contraseña toma la fila antes de cambiar la clave y cerrar las demás
     * sesiones. También debe ser la PRIMERA lectura del usuario en la transacción.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> bloquearPorId(@Param("id") Integer id);

    /**
     * Un usuario de una empresa concreta.
     *
     * Existe para que nadie resuelva por {@code findById} un usuario cuyo
     * identificador llegó en la ruta. Con el heredado, el administrador de
     * un comercio puede operar sobre un usuario de otro: el identificador
     * es único en toda la plataforma y la anotación de rol solo comprueba
     * que quien pide sea administrador, no de quién. Es la RN-16 aplicada
     * a la tabla de usuarios.
     */
    Optional<Usuario> findByIdAndEmpresaId(Integer id, Integer empresaId);

    /** Los usuarios del propio negocio, activos y desactivados (RF-12). */
    List<Usuario> findByEmpresaIdOrderByNombre(Integer empresaId);

    /**
     * Los usuarios de una empresa con su rol, en una sola consulta.
     *
     * El rol es EAGER: con un método derivado, Hibernate lo busca después con
     * una consulta por cada rol distinto. Aquí viene unido y la lista cuesta
     * lo mismo con dos usuarios que con doscientos.
     */
    @Query("select u from Usuario u join fetch u.rol where u.empresaId = :empresaId order by u.nombre")
    List<Usuario> listarConRolDeLaEmpresa(@Param("empresaId") Integer empresaId);

    /**
     * Cuántos administradores activos le quedan a una empresa.
     *
     * Existe para no dejarla sin ninguno. Una empresa cuyo último
     * administrador se desactiva queda sin nadie que pueda crear
     * usuarios, porque eso es cosa de su administrador y el super
     * administrador no entra en los comercios (RN-17): haría falta
     * intervenir la base a mano.
     */
    long countByEmpresaIdAndRol_NombreAndActivoTrue(Integer empresaId, String rol);

    /** Los usuarios activos de la empresa, administradores incluidos: lo que cuenta contra el tope del plan. */
    long countByEmpresaIdAndActivoTrue(Integer empresaId);
}

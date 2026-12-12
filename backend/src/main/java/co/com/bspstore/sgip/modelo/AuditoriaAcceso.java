package co.com.bspstore.sgip.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import co.com.bspstore.sgip.util.Texto;

import java.time.LocalDateTime;

/**
 * Una fila de la bitácora de accesos ({@code auditoria_accesos}): quién intentó entrar, con qué resultado y desde
 * dónde.
 *
 * Es una entidad JPA de solo escritura: la capa de lógica ({@code ServicioAutenticacion}, PIN y recuperación de
 * clave) crea una fila por intento y el repositorio de datos la guarda; nada la modifica después. La fecha la pone
 * la base ({@code insertable = false}). El motivo del rechazo se guarda como texto del enum {@link MotivoRechazo}.
 */
@Entity
@Table(name = "auditoria_accesos")
public class AuditoriaAcceso {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "acceso_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(name = "correo", nullable = false, length = 120)
    private String correo;

    @Column(name = "exitoso", nullable = false)
    private boolean exitoso;

    @Column(name = "motivo", length = 60)
    private String motivo;

    @Column(name = "origen", length = 60)
    private String origen;

    @Column(name = "fecha", insertable = false, updatable = false)
    private LocalDateTime fecha;

    protected AuditoriaAcceso() {
        // Requerido por JPA
    }

    private AuditoriaAcceso(Usuario usuario, String correo, boolean exitoso,
                            MotivoRechazo motivo, String origen) {
        this.usuario = usuario;
        // Correo y origen vienen de quien llama a la API, y la bitácora tiene que poder anotar siempre:
        // si la columna los rechazara por largos, el ingreso daría 400 en vez de 401 y quedaría sin auditar.
        this.correo = Texto.recortar(correo, 120);
        this.exitoso = exitoso;
        this.motivo = motivo == null ? null : motivo.name();
        this.origen = Texto.recortar(origen, 60);
    }

    /** Fila de un ingreso correcto; el correo se toma del propio usuario. */
    public static AuditoriaAcceso exitoso(Usuario usuario, String origen) {
        return new AuditoriaAcceso(usuario, usuario.getCorreo(), true, null, origen);
    }

    /**
     * Fila de un ingreso rechazado. El usuario puede ser nulo si el correo no existe; el motivo dice por qué
     * falló.
     */
    public static AuditoriaAcceso fallido(Usuario usuario, String correo,
                                          MotivoRechazo motivo, String origen) {
        return new AuditoriaAcceso(usuario, correo, false, motivo, origen);
    }

    /**
     * Un hecho de la bitácora que no es un ingreso, como los de la recuperación de
     * la contraseña. A diferencia de las otras dos fábricas acepta que no haya
     * usuario (el correo pedido puede no existir) y deja que el motivo diga si fue
     * un éxito o un rechazo. El correo y el origen vienen de quien llama a la API
     * y la columna no los admite más largos: el constructor los recorta, para que un correo
     * escrito a propósito muy largo no haga fallar la inserción de la auditoría.
     */
    public static AuditoriaAcceso evento(Usuario usuarioONull, String correo, boolean exitoso,
                                         MotivoRechazo motivo, String origen) {
        return new AuditoriaAcceso(usuarioONull, correo, exitoso, motivo, origen);
    }

    public Long getId() { return id; }
    public String getCorreo() { return correo; }
    public boolean isExitoso() { return exitoso; }
    public String getMotivo() { return motivo; }
    public String getOrigen() { return origen; }
}
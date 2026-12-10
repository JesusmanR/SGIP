package co.com.bspstore.sgip.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Rol de un usuario (tabla {@code roles}): ADMINISTRADOR, VENDEDOR, SUPER_ADMIN.
 *
 * Entidad JPA de catálogo. {@link Usuario} apunta a un rol, y el filtro de sesión lo convierte en la autoridad
 * con que Spring Security autoriza cada endpoint.
 */
@Entity
@Table(name = "roles")
public class Rol {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "rol_id")
    private Integer id;

    @Column(name = "nombre", nullable = false, length = 30, unique = true)
    private String nombre;

    @Column(name = "descripcion", length = 120)
    private String descripcion;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    protected Rol() {
        // Requerido por JPA
    }

    /** Crea un rol activo con nombre y descripción. */
    public Rol(String nombre, String descripcion) {
        this.nombre = nombre;
        this.descripcion = descripcion;
    }

    public Integer getId() { return id; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public boolean isActivo() { return activo; }

    /** Marca el rol como inactivo. */
    public void desactivar() {
        this.activo = false;
    }
}
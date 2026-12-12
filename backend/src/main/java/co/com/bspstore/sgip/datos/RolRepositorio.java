package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.Rol;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Acceso a los roles ({@code roles}). Los roles son un catálogo global (no llevan empresa). */
public interface RolRepositorio extends JpaRepository<Rol, Integer> {

    /** Un rol por su nombre, por ejemplo {@code ADMINISTRADOR} o {@code VENDEDOR}. */
    Optional<Rol> findByNombre(String nombre);
}
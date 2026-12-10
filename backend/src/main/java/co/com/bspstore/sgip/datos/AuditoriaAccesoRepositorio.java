package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la bitácora de accesos ({@code auditoria_accesos}). Solo se usa para guardar: la lógica de autenticación,
 * de PIN y de recuperación de clave anota cada intento con {@code save}.
 */
public interface AuditoriaAccesoRepositorio extends JpaRepository<AuditoriaAcceso, Long> {
}
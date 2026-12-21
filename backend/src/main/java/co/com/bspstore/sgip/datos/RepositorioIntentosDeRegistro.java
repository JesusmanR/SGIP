package co.com.bspstore.sgip.datos;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/**
 * Cuenta en la bitácora de accesos los intentos de registro de un origen, para el tope de {@code TopeDeRegistro}.
 *
 * Por JDBC y no con una consulta de JPA por lo mismo que {@link RepositorioCodigosRecuperacion}: la {@code fecha} la
 * pone la base en la hora de Bogotá (ADR-0030) y {@code desde} se compara tal cual, sin conversión de zona.
 */
@Repository
public class RepositorioIntentosDeRegistro {

    private final JdbcClient jdbc;

    public RepositorioIntentosDeRegistro(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Los intentos que dejó este origen desde {@code desde}, inclusive, hayan terminado en alta o no. */
    public int contarDesde(String origen, LocalDateTime desde) {
        return jdbc.sql("""
                        SELECT COUNT(*)
                          FROM auditoria_accesos
                         WHERE origen = :origen
                           AND motivo = 'REGISTRO_INTENTO'
                           AND fecha >= :desde
                        """)
                .param("origen", origen)
                .param("desde", desde)
                .query(Integer.class)
                .single();
    }
}

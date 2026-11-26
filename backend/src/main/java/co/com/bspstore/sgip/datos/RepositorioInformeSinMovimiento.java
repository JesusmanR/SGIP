package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.api.dto.InformeSinMovimiento.Fila;
import co.com.bspstore.sgip.logica.informes.Periodo;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Consumer;

/** Provisional (rojo): lo implementa el commit siguiente. */
@Repository
public class RepositorioInformeSinMovimiento {

    /** Las dos cifras de arriba. */
    public record Totales(long referencias, BigDecimal capital) {
    }

    private final JdbcClient jdbc;

    public RepositorioInformeSinMovimiento(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public InformeSinMovimiento pagina(Integer empresa, Periodo periodo, Integer categoriaId, int pagina,
                                       int tamano) {
        throw new UnsupportedOperationException("pendiente");
    }

    public Totales totales(Integer empresa, Periodo periodo, Integer categoriaId) {
        throw new UnsupportedOperationException("pendiente");
    }

    public void recorrer(Integer empresa, Periodo periodo, Integer categoriaId, Consumer<Fila> fila) {
        throw new UnsupportedOperationException("pendiente");
    }

    public Optional<String> nombreDeCategoria(Integer empresa, Integer categoriaId) {
        throw new UnsupportedOperationException("pendiente");
    }
}

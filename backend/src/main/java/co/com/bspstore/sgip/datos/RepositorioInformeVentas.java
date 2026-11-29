package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.function.Consumer;

/** Provisional (rojo): lo implementa el commit siguiente. */
@Repository
public class RepositorioInformeVentas {

    /** Los totales y cuántas filas tiene la tabla completa. */
    public record Resumen(InformeVentas.Totales totales, long filas) {
    }

    private final JdbcClient jdbc;

    public RepositorioInformeVentas(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public InformeVentas pagina(Integer empresa, Periodo periodo, Agrupacion agrupar, int pagina, int tamano) {
        throw new UnsupportedOperationException("pendiente");
    }

    public Resumen resumen(Integer empresa, Periodo periodo, Agrupacion agrupar) {
        throw new UnsupportedOperationException("pendiente");
    }

    public void recorrer(Integer empresa, Periodo periodo, Agrupacion agrupar, Consumer<Fila> fila) {
        throw new UnsupportedOperationException("pendiente");
    }
}

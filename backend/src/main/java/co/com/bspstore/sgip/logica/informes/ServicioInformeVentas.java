package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.datos.RepositorioInformeVentas;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;

/** Provisional (rojo): lo implementa el commit siguiente. */
@Service
public class ServicioInformeVentas {

    private final RepositorioInformeVentas repositorio;
    private final Clock reloj;

    public ServicioInformeVentas(RepositorioInformeVentas repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    public Periodo periodo(String desde, String hasta) {
        throw new UnsupportedOperationException("pendiente");
    }

    public InformeVentas pagina(Periodo periodo, Agrupacion agrupar, int pagina, int tamano) {
        throw new UnsupportedOperationException("pendiente");
    }

    public void escribirExcel(Periodo periodo, Agrupacion agrupar, OutputStream salida) throws IOException {
        throw new UnsupportedOperationException("pendiente");
    }

    public String nombreDeArchivo(Periodo periodo) {
        throw new UnsupportedOperationException("pendiente");
    }
}

package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.datos.RepositorioInformeSinMovimiento;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;

/** Provisional (rojo): lo implementa el commit siguiente. */
@Service
public class ServicioInformeSinMovimiento {

    private final RepositorioInformeSinMovimiento repositorio;
    private final Clock reloj;

    public ServicioInformeSinMovimiento(RepositorioInformeSinMovimiento repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    public Periodo periodo(String desde, String hasta) {
        throw new UnsupportedOperationException("pendiente");
    }

    public InformeSinMovimiento pagina(Periodo periodo, Integer categoriaId, int pagina, int tamano) {
        throw new UnsupportedOperationException("pendiente");
    }

    public void escribirExcel(Periodo periodo, Integer categoriaId, OutputStream salida) throws IOException {
        throw new UnsupportedOperationException("pendiente");
    }

    public String nombreDeArchivo(Periodo periodo) {
        throw new UnsupportedOperationException("pendiente");
    }
}

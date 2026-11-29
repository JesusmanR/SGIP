package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformePendientes;
import co.com.bspstore.sgip.datos.RepositorioEncargos;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Clock;

/** Provisional (rojo): lo implementa el commit siguiente. */
@Service
public class ServicioInformePendientes {

    static final int TAMANO_POR_OMISION = 50;
    static final int TAMANO_MAXIMO = 200;

    private final RepositorioEncargos repositorio;
    private final Clock reloj;

    public ServicioInformePendientes(RepositorioEncargos repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    public InformePendientes pagina(EstadoDeReposicion estado, int pagina, int tamano) {
        throw new UnsupportedOperationException("pendiente");
    }

    public void escribirExcel(EstadoDeReposicion estado, OutputStream salida) throws IOException {
        throw new UnsupportedOperationException("pendiente");
    }

    public String nombreDeArchivo() {
        throw new UnsupportedOperationException("pendiente");
    }
}

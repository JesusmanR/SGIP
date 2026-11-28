package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.RepositorioInformeSinMovimiento;
import co.com.bspstore.sgip.datos.RepositorioInformeSinMovimiento.Totales;
import co.com.bspstore.sgip.logica.informes.LibroDeInforme.Formato;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import static co.com.bspstore.sgip.logica.informes.LibroDeInforme.celda;

/**
 * Los productos sin movimiento (RF-58): la pantalla y el Excel.
 *
 * ## El período
 *
 * Se resuelve aparte, con {@link #periodo}, para que quien llama lo valide antes de abrir nada (una descarga
 * con un período mal escrito debe ser un 400 y no un adjunto a medias) y para que la pantalla y el nombre
 * del archivo usen las mismas fechas. Por omisión son los últimos 90 días, hasta hoy.
 *
 * ## Una sola lectura
 *
 * Los totales y la tabla se leen dentro de una transacción {@code REPEATABLE_READ} de solo lectura: una venta
 * que entre mientras se arma la respuesta no puede hacer que las cifras de arriba y las filas de abajo
 * cuenten historias distintas. En el Excel la transacción cubre también el recorrido con cursor.
 *
 * La empresa sale de la sesión ({@link ContextoEmpresa}), nunca de un parámetro.
 */
@Service
public class ServicioInformeSinMovimiento {

    static final int TAMANO_POR_OMISION = 50;
    static final int TAMANO_MAXIMO = 200;

    /** Cuántos días atrás empieza el período cuando no se pide {@code desde}. */
    static final int DIAS_POR_OMISION = 90;

    private static final String TITULO = "Productos sin movimiento";

    private final RepositorioInformeSinMovimiento repositorio;
    private final Clock reloj;

    public ServicioInformeSinMovimiento(RepositorioInformeSinMovimiento repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    /**
     * El período pedido, o el de por omisión en lo que falte: {@code hasta} es hoy y {@code desde} son 90 días
     * antes de {@code hasta}. Con solo {@code hasta} el período mira 90 días hacia atrás desde esa fecha, no
     * desde hoy: un {@code hasta} de hace 200 días no puede dar un {@code desde} posterior.
     *
     * @throws PeriodoInvalidoException si una fecha no se entiende, si están invertidas o si pasan de un año
     */
    public Periodo periodo(String desde, String hasta) {
        LocalDate hoy = Hoy.de(reloj);
        // El fin se resuelve primero (y se valida con el mismo texto de error) porque el inicio por omisión
        // depende de él.
        LocalDate fin = hasta == null || hasta.isBlank() ? hoy : Periodo.de(hasta, hasta, hoy, hoy).hasta();
        return Periodo.de(desde, hasta, fin.minusDays(DIAS_POR_OMISION), hoy);
    }

    /**
     * Los totales y una página de la tabla. {@code tamano} se acota a 1..200 (lo que no es positivo usa el
     * tamaño por omisión, 50) y una {@code pagina} negativa es la primera.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InformeSinMovimiento pagina(Periodo periodo, Integer categoriaId, int pagina, int tamano) {
        int tamanoAplicado = tamano <= 0 ? TAMANO_POR_OMISION : Math.min(tamano, TAMANO_MAXIMO);
        return repositorio.pagina(ContextoEmpresa.empresaActual(), periodo, categoriaId,
                Math.max(pagina, 0), tamanoAplicado);
    }

    /**
     * Escribe el libro completo, sin paginar, en {@code salida}: los filtros usados, los totales y la tabla.
     * Las filas llegan con un cursor y se escriben a medida que llegan. Si algo falla antes de terminar no se
     * escribe ni un byte (ver {@link LibroDeInforme#escribir}).
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void escribirExcel(Periodo periodo, Integer categoriaId, OutputStream salida) throws IOException {
        Integer empresa = ContextoEmpresa.empresaActual();
        Totales t = repositorio.totales(empresa, periodo, categoriaId);
        String categoria = categoriaId == null ? "Todas"
                : repositorio.nombreDeCategoria(empresa, categoriaId).orElse("Categoría " + categoriaId);

        LibroDeInforme.escribir(salida, TITULO, libro -> {
            libro.filtro("Desde", periodo.desde().toString());
            libro.filtro("Hasta", periodo.hasta().toString());
            libro.filtro("Categoría", categoria);
            libro.total("Referencias sin movimiento", BigDecimal.valueOf(t.referencias()), Formato.UNIDADES);
            libro.total("Capital inmovilizado", t.capital(), Formato.PESOS);
            libro.encabezados("Código", "Producto", "Existencia", "Costo", "Capital", "Última venta");
            repositorio.recorrer(empresa, periodo, categoriaId, f -> libro.fila(
                    f.codigo(), f.nombre(), f.existencia(),
                    celda(f.costo(), Formato.PESOS), celda(f.capital(), Formato.PESOS),
                    f.ultimaVenta() == null ? "Nunca" : f.ultimaVenta()));
        });
    }

    /** {@code informe-sin-movimiento-<desde>-<hasta>.xlsx}. */
    public String nombreDeArchivo(Periodo periodo) {
        return LibroDeInforme.nombreDeArchivo("sin-movimiento", periodo, Hoy.de(reloj));
    }
}

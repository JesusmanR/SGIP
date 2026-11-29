package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Totales;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.RepositorioInformeVentas;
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
 * Las ventas netas (RF-59): la pantalla y el Excel.
 *
 * ## El período
 *
 * Se resuelve aparte, con {@link #periodo}, para que quien llama lo valide antes de abrir nada (una descarga
 * con un período mal escrito debe ser un 400 y no un adjunto a medias) y para que la pantalla y el nombre
 * del archivo usen las mismas fechas. Por omisión es del primer día del mes a hoy.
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
public class ServicioInformeVentas {

    static final int TAMANO_POR_OMISION = 50;
    static final int TAMANO_MAXIMO = 200;

    private static final String TITULO = "Ventas netas";

    private final RepositorioInformeVentas repositorio;
    private final Clock reloj;

    public ServicioInformeVentas(RepositorioInformeVentas repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    /**
     * El período pedido, o el de por omisión en lo que falte: {@code hasta} es hoy y {@code desde} es el
     * primer día del mes de {@code hasta}. Con solo {@code hasta} el período empieza el primer día del mes de
     * esa fecha, no el de este mes: un {@code hasta} de hace meses no puede dar un {@code desde} posterior.
     *
     * @throws PeriodoInvalidoException si una fecha no se entiende, si están invertidas o si pasan de un año
     */
    public Periodo periodo(String desde, String hasta) {
        LocalDate hoy = Hoy.de(reloj);
        // El fin se resuelve primero (y se valida con el mismo texto de error) porque el inicio por omisión
        // depende de él.
        LocalDate fin = hasta == null || hasta.isBlank() ? hoy : Periodo.de(hasta, hasta, hoy, hoy).hasta();
        return Periodo.de(desde, hasta, fin.withDayOfMonth(1), hoy);
    }

    /**
     * Los totales y una página de la tabla. {@code tamano} se acota a 1..200 (lo que no es positivo usa el
     * tamaño por omisión, 50) y una {@code pagina} negativa es la primera.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InformeVentas pagina(Periodo periodo, Agrupacion agrupar, int pagina, int tamano) {
        int tamanoAplicado = tamano <= 0 ? TAMANO_POR_OMISION : Math.min(tamano, TAMANO_MAXIMO);
        return repositorio.pagina(ContextoEmpresa.empresaActual(), periodo, agrupar,
                Math.max(pagina, 0), tamanoAplicado);
    }

    /**
     * Escribe el libro completo, sin paginar, en {@code salida}: los filtros usados, los totales y la tabla.
     * Las filas llegan con un cursor y se escriben a medida que llegan. Si algo falla antes de terminar no se
     * escribe ni un byte (ver {@link LibroDeInforme#escribir}).
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void escribirExcel(Periodo periodo, Agrupacion agrupar, OutputStream salida) throws IOException {
        Integer empresa = ContextoEmpresa.empresaActual();
        Totales t = repositorio.resumen(empresa, periodo, agrupar).totales();
        String dimension = agrupar == Agrupacion.VENDEDOR ? "Vendedor" : "Producto";

        LibroDeInforme.escribir(salida, TITULO, libro -> {
            libro.filtro("Desde", periodo.desde().toString());
            libro.filtro("Hasta", periodo.hasta().toString());
            libro.filtro("Agrupar por", dimension);
            libro.total("Unidades vendidas", BigDecimal.valueOf(t.vendidas()), Formato.UNIDADES);
            libro.total("Unidades devueltas", BigDecimal.valueOf(t.devueltas()), Formato.UNIDADES);
            libro.total("Subtotal", t.subtotal(), Formato.PESOS);
            libro.total("Descuentos", t.descuentos(), Formato.PESOS);
            libro.total("IVA", t.iva(), Formato.PESOS);
            libro.total("Vendido (con IVA)", t.vendido(), Formato.PESOS);
            libro.total("Devoluciones", t.devoluciones(), Formato.PESOS);
            libro.total("Ingreso neto", t.neto(), Formato.PESOS);
            libro.encabezados(dimension, "Vendidas", "Devueltas", "Subtotal", "Descuentos", "IVA", "Vendido",
                    "Devoluciones", "Neto");
            repositorio.recorrer(empresa, periodo, agrupar, f -> libro.fila(
                    f.nombre(), f.vendidas(), f.devueltas(),
                    celda(f.subtotal(), Formato.PESOS), celda(f.descuentos(), Formato.PESOS),
                    celda(f.iva(), Formato.PESOS), celda(f.vendido(), Formato.PESOS),
                    celda(f.devoluciones(), Formato.PESOS), celda(f.neto(), Formato.PESOS)));
        });
    }

    /** {@code informe-ventas-netas-<desde>-<hasta>.xlsx}. */
    public String nombreDeArchivo(Periodo periodo) {
        return LibroDeInforme.nombreDeArchivo("ventas-netas", periodo, Hoy.de(reloj));
    }
}

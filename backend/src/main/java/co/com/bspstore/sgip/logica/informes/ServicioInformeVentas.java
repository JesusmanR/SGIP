package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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

    private static final String TITULO = "Ventas netas";

    private final RepositorioInformeVentas repositorio;
    private final Clock reloj;

    /** El repositorio de donde se leen las cifras y el reloj con que se fija «hoy» (hora de Bogotá). */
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
        return Periodo.delMesCorrido(desde, hasta, Hoy.de(reloj));
    }

    /**
     * Los totales y una página de la tabla. {@code tamano} se acota a 1..200 (lo que no es positivo usa el
     * tamaño por omisión, 50) y una {@code pagina} negativa es la primera.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InformeVentas pagina(Periodo periodo, Agrupacion agrupar, int pagina, int tamano) {
        return repositorio.pagina(ContextoEmpresa.empresaActual(), periodo, agrupar,
                ParametrosComunes.pagina(pagina), ParametrosComunes.tamano(tamano));
    }

    /**
     * Escribe el libro completo, sin paginar, en {@code salida}: los filtros usados, los totales y la tabla.
     * Las filas llegan con un cursor y se escriben a medida que llegan. Si algo falla antes de terminar no se
     * escribe ni un byte (ver {@link LibroDeInforme#escribir}).
     *
     * El total y la columna «Impuesto al consumo» salen solo si el período tiene INC: un negocio que no lo
     * cobra recibe las columnas de siempre (el neto en la columna 8). Se decide con los totales del período,
     * así todas las filas tienen las mismas columnas.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void escribirExcel(Periodo periodo, Agrupacion agrupar, OutputStream salida) throws IOException {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 1. Los totales se leen antes de abrir el cursor de filas: con el cursor abierto la conexión no admite otra consulta.
        Totales t = repositorio.resumen(empresa, periodo, agrupar).totales();
        String dimension = agrupar == Agrupacion.VENDEDOR ? "Vendedor" : "Producto";
        boolean conInc = t.inc() != null && t.inc().signum() > 0;

        // 2. Se arma el libro: filtros usados, totales y, al final, la tabla con una fila por vendedor o producto leída con cursor.
        LibroDeInforme.escribir(salida, TITULO, libro -> {
            libro.filtro("Desde", periodo.desde().toString());
            libro.filtro("Hasta", periodo.hasta().toString());
            libro.filtro("Agrupar por", dimension);
            libro.total("Unidades vendidas", BigDecimal.valueOf(t.vendidas()), Formato.UNIDADES);
            libro.total("Unidades devueltas", BigDecimal.valueOf(t.devueltas()), Formato.UNIDADES);
            libro.total("Subtotal", t.subtotal(), Formato.PESOS);
            libro.total("Descuentos", t.descuentos(), Formato.PESOS);
            libro.total("IVA", t.iva(), Formato.PESOS);
            if (conInc) {
                libro.total("Impuesto al consumo", t.inc(), Formato.PESOS);
            }
            libro.total("Vendido (con impuestos)", t.vendido(), Formato.PESOS);
            libro.total("Devoluciones", t.devoluciones(), Formato.PESOS);
            libro.total("Ingreso neto", t.neto(), Formato.PESOS);
            if (conInc) {
                libro.encabezados(dimension, "Vendidas", "Devueltas", "Subtotal", "Descuentos", "IVA",
                        "Impuesto al consumo", "Vendido", "Devoluciones", "Neto");
            } else {
                libro.encabezados(dimension, "Vendidas", "Devueltas", "Subtotal", "Descuentos", "IVA",
                        "Vendido", "Devoluciones", "Neto");
            }
            repositorio.recorrer(empresa, periodo, agrupar, f -> libro.fila(celdasDe(f, conInc)));
        });
    }

    /** Las celdas de una fila de la tabla, con la de «Impuesto al consumo» solo si el período la lleva. */
    private static Object[] celdasDe(Fila f, boolean conInc) {
        List<Object> celdas = new ArrayList<>(Arrays.asList(f.nombre(), f.vendidas(), f.devueltas(),
                celda(f.subtotal(), Formato.PESOS), celda(f.descuentos(), Formato.PESOS), celda(f.iva(), Formato.PESOS)));
        if (conInc) {
            celdas.add(celda(f.inc(), Formato.PESOS));
        }
        celdas.addAll(Arrays.asList(celda(f.vendido(), Formato.PESOS), celda(f.devoluciones(), Formato.PESOS),
                celda(f.neto(), Formato.PESOS)));
        return celdas.toArray();
    }

    /** {@code informe-ventas-netas-<desde>-<hasta>.xlsx}. */
    public String nombreDeArchivo(Periodo periodo) {
        return LibroDeInforme.nombreDeArchivo("ventas-netas", periodo, Hoy.de(reloj));
    }
}

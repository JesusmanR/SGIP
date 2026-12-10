package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformePendientes;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.RepositorioEncargos;
import co.com.bspstore.sgip.datos.RepositorioEncargos.TotalesDePendientes;
import co.com.bspstore.sgip.logica.informes.LibroDeInforme.Formato;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;

/**
 * Los pendientes de reposición (RF-69): la pantalla y el Excel.
 *
 * ## Qué es un pendiente
 *
 * Un encargo: una línea vendida sin existencia que no se ha entregado, ni devuelto, y cuya venta no se anuló.
 * Es la misma definición de la lista de encargos de la caja ({@code RepositorioEncargos.ENCARGOS_ABIERTOS}); el
 * informe no la repite. Su estado se calcula con la existencia de hoy: {@code PENDIENTE} mientras siga en
 * negativo, {@code LLEGO} desde que es cero o más. No se guarda cuándo volvió la existencia a cero.
 *
 * ## Las tarjetas y la tabla
 *
 * Las tarjetas (encargos, unidades por reponer y unidades bajo cero) dicen lo que falta por reponer y no
 * cambian con el filtro; solo el total de filas sigue al estado pedido. Las «unidades bajo cero» son la cifra
 * del Panel y pueden diferir de las unidades por reponer: una recepción parcial deja la línea en 4 por reponer
 * con la existencia en −3.
 *
 * ## Una sola lectura
 *
 * Las tarjetas y la tabla se leen dentro de una transacción {@code REPEATABLE_READ} de solo lectura. En el
 * Excel la transacción cubre también el recorrido con cursor, y las tarjetas se leen antes de abrirlo: con el
 * cursor abierto la conexión no admite otra sentencia.
 *
 * La empresa sale de la sesión ({@link ContextoEmpresa}), nunca de un parámetro.
 */
@Service
public class ServicioInformePendientes {

    private static final String TITULO = "Pendientes de reposición";

    private final RepositorioEncargos repositorio;
    private final Clock reloj;

    public ServicioInformePendientes(RepositorioEncargos repositorio, Clock reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    /**
     * Las tarjetas y una página de la tabla. {@code tamano} se acota a 1..200 (lo que no es positivo usa el
     * tamaño por omisión, 50) y una {@code pagina} negativa es la primera.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InformePendientes pagina(EstadoDeReposicion estado, int pagina, int tamano) {
        Integer empresa = ContextoEmpresa.empresaActual();
        TotalesDePendientes t = repositorio.totalesParaInforme(empresa, estado.llego());
        List<InformePendientes.Fila> filas = repositorio.paginaParaInforme(empresa, estado.llego(),
                ParametrosComunes.pagina(pagina), ParametrosComunes.tamano(tamano));
        return new InformePendientes(estado.name(), t.encargos(), t.unidadesPorReponer(), t.unidadesBajoCero(),
                filas, t.filas());
    }

    /**
     * Escribe el libro completo, sin paginar, en {@code salida}: el filtro usado, las tarjetas y la tabla. Las
     * filas llegan con un cursor y se escriben a medida que llegan. Si algo falla antes de terminar no se
     * escribe ni un byte (ver {@link LibroDeInforme#escribir}).
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void escribirExcel(EstadoDeReposicion estado, OutputStream salida) throws IOException {
        Integer empresa = ContextoEmpresa.empresaActual();
        // 1. Las tarjetas se leen antes de abrir el cursor de filas.
        TotalesDePendientes t = repositorio.totalesParaInforme(empresa, estado.llego());

        // 2. Se arma el libro: el filtro usado, las tarjetas y la tabla de pendientes leída con cursor.
        LibroDeInforme.escribir(salida, TITULO, libro -> {
            libro.filtro("Estado", estado.rotulo());
            libro.total("Encargos pendientes", BigDecimal.valueOf(t.encargos()), Formato.UNIDADES);
            libro.total("Unidades por reponer", BigDecimal.valueOf(t.unidadesPorReponer()), Formato.UNIDADES);
            libro.total("Unidades bajo cero en bodega", BigDecimal.valueOf(t.unidadesBajoCero()), Formato.UNIDADES);
            libro.encabezados("Fecha", "Venta", "Cliente", "Código", "Producto", "Unidades", "Entrega estimada",
                    "Vendedor", "Autorizó");
            // El tipo de cada valor decide su formato: la fecha con hora, las unidades y la entrega estimada (una fecha).
            repositorio.recorrerParaInforme(empresa, estado.llego(), f -> libro.fila(
                    f.fecha(), f.venta(), f.cliente(), f.codigo(), f.producto(), f.unidades(), f.entregaEstimada(),
                    f.vendedor(), f.autorizo()));
        });
    }

    /** {@code informe-pendientes-reposicion-<hoy>.xlsx}. */
    public String nombreDeArchivo() {
        return LibroDeInforme.nombreDeArchivo("pendientes-reposicion", null, Hoy.de(reloj));
    }
}

package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.CategoriaDeVitrina;
import co.com.bspstore.sgip.api.dto.PaginaDeVitrina;
import co.com.bspstore.sgip.api.dto.ProductoDeVitrina;
import co.com.bspstore.sgip.api.dto.Vitrina;
import co.com.bspstore.sgip.datos.ConsultaVitrina;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.PuertaDeCatalogo;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.regex.Pattern;

/**
 * El catálogo que cualquiera con la clave del enlace puede ver, sin sesión (spec del catálogo QR, §4.4).
 *
 * La empresa sale solo de la clave, por la puerta, y cada método de aquí recibe todo como texto: lo que llega
 * por la dirección no se interpreta hasta que la puerta se abrió. Así un 400 por una página mal escrita no
 * delata que la clave existe, y un 404 no dice por qué. Ningún método de esta clase lee la sesión: el mismo
 * enlace se ve igual con la sesión de otro negocio, o sin ninguna.
 */
@Service
public class ServicioVitrina {

    /** Las páginas son de 24 productos y el cliente no lo elige: así cada respuesta está acotada. */
    static final int TAMANO_DE_PAGINA = 24;

    /** Lo más que se acepta teclear en la búsqueda; más es un 400. */
    static final int LARGO_MAXIMO_DE_BUSQUEDA = 60;

    /** La forma de una clave: 32 caracteres de base64url, la que genera {@code GeneradorDeClave}. */
    private static final Pattern FORMA_DE_CLAVE = Pattern.compile("[A-Za-z0-9_-]{32}");

    /** Un número entero no negativo de hasta nueve cifras, sin signo, espacios ni cifras de otros alfabetos. */
    private static final Pattern NUMERO = Pattern.compile("[0-9]{1,9}");

    private final ConsultaVitrina consulta;
    private final AlmacenArchivos almacen;
    private final Clock reloj;

    public ServicioVitrina(ConsultaVitrina consulta, AlmacenArchivos almacen, Clock reloj) {
        this.consulta = consulta;
        this.almacen = almacen;
        this.reloj = reloj;
    }

    /**
     * La puerta. Resuelve la clave con una sola consulta y deja pasar solo si se cumple todo a la vez:
     * <ol>
     *   <li>la clave tiene la forma de una clave (esto no toca la base) y existe;</li>
     *   <li>el negocio publicó el catálogo;</li>
     *   <li>la empresa no está en modo consulta: ni desactivada, ni con la prueba vencida. Un negocio que ya no
     *       puede escribir tampoco puede apagar su catálogo, y mostrarlo sería mostrar lo que no controla;</li>
     *   <li>el plan que rige hoy incluye el catálogo con QR: Pro con la prueba vigente y, si no, el guardado.</li>
     * </ol>
     * Cualquier otra cosa es {@link CatalogoNoDisponibleException}, siempre la misma.
     */
    public PuertaDeCatalogo puerta(String clave) {
        if (clave == null || !FORMA_DE_CLAVE.matcher(clave).matches()) {
            throw new CatalogoNoDisponibleException();
        }
        PuertaDeCatalogo puerta = consulta.puertaDe(clave).orElseThrow(CatalogoNoDisponibleException::new);
        var ahora = reloj.instant();
        boolean abierta = puerta.activo()
                && VigenciaDePrueba.permiteEscritura(puerta.estado(), puerta.finPrueba(), ahora)
                && ServicioPlan.efectivo(puerta.estado(), puerta.finPrueba(), puerta.plan(), ahora)
                        .incluye(Funcion.CATALOGO_QR);
        if (!abierta) {
            throw new CatalogoNoDisponibleException();
        }
        return puerta;
    }

    /** La cabecera del catálogo: el negocio, si tiene logo y las categorías con productos. */
    public Vitrina vitrina(String clave) {
        PuertaDeCatalogo puerta = puerta(clave);
        List<CategoriaDeVitrina> categorias = consulta.categorias(puerta.empresaId());
        return new Vitrina(puerta.negocio(), puerta.logoRuta() != null, categorias);
    }

    /**
     * Una página de productos. Los tres filtros llegan como texto y se validan después de la puerta: la
     * búsqueda de hasta 60 caracteres, la categoría y la página como enteros no negativos; si no, 400.
     * Una página pasada la última devuelve la lista vacía, y sin pedirla a la base: con el total basta.
     */
    public PaginaDeVitrina productos(String clave, String busqueda, String categoria, String pagina) {
        PuertaDeCatalogo puerta = puerta(clave);

        String texto = busqueda == null || busqueda.isBlank() ? null : busqueda.strip();
        if (texto != null && texto.length() > LARGO_MAXIMO_DE_BUSQUEDA) {
            throw new FiltroInvalidoException("La búsqueda admite hasta " + LARGO_MAXIMO_DE_BUSQUEDA
                    + " caracteres.");
        }
        Integer categoriaId = categoria == null || categoria.isBlank() ? null : numero(categoria, "La categoría");
        int numeroDePagina = pagina == null || pagina.isBlank() ? 0 : numero(pagina, "La página");

        long total = consulta.contarProductos(puerta.empresaId(), texto, categoriaId);
        long desde = (long) numeroDePagina * TAMANO_DE_PAGINA;
        List<ProductoDeVitrina> elementos = desde >= total
                ? List.of()
                : consulta.productos(puerta.empresaId(), texto, categoriaId, desde, TAMANO_DE_PAGINA);
        return new PaginaDeVitrina(elementos, total, numeroDePagina, TAMANO_DE_PAGINA);
    }

    /**
     * La miniatura guardada de la imagen principal de un producto activo de este negocio. Un identificador que
     * no es un número, un producto ajeno, inactivo o sin imagen, o un archivo que ya no está en el disco son lo
     * mismo que una clave que no sirve: el 404 de siempre.
     */
    public ArchivoDeVitrina imagen(String clave, String productoId) {
        PuertaDeCatalogo puerta = puerta(clave);
        if (productoId == null || !NUMERO.matcher(productoId).matches() || Integer.parseInt(productoId) == 0) {
            throw new CatalogoNoDisponibleException();
        }
        String ruta = consulta.miniaturaDe(puerta.empresaId(), Integer.parseInt(productoId))
                .orElseThrow(CatalogoNoDisponibleException::new);
        return leer(ruta);
    }

    /** El logo del negocio; sin logo, o con el archivo perdido, el mismo 404. */
    public ArchivoDeVitrina logo(String clave) {
        PuertaDeCatalogo puerta = puerta(clave);
        if (puerta.logoRuta() == null) {
            throw new CatalogoNoDisponibleException();
        }
        return leer(puerta.logoRuta());
    }

    private ArchivoDeVitrina leer(String ruta) {
        try {
            return new ArchivoDeVitrina(almacen.leer(ruta), almacen.tipoDe(ruta));
        } catch (IOException e) {
            // La fila existe y el archivo no: el disco y la base se desincronizaron. Para quien pide es un 404;
            // aquí no se registra la ruta, que lleva el identificador de la empresa.
            throw new CatalogoNoDisponibleException();
        }
    }

    private static int numero(String texto, String nombre) {
        if (!NUMERO.matcher(texto).matches()) {
            throw new FiltroInvalidoException(nombre + " debe ser un número entero, cero o mayor.");
        }
        return Integer.parseInt(texto);
    }
}

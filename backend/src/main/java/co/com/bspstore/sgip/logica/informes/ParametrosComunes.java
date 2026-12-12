package co.com.bspstore.sgip.logica.informes;

import java.util.Optional;
import java.util.function.Function;

/**
 * Lo que los cuatro informes resuelven igual con los parámetros de la dirección: el tamaño y el número de la
 * página, y cómo se escribe el filtro de categoría. Un solo lugar, para que ningún informe se separe de los demás.
 */
final class ParametrosComunes {

    /** El tamaño de página cuando no se pide uno válido. */
    static final int TAMANO_POR_OMISION = 50;
    /** El tope: nadie descarga más que esto de una vez por la pantalla (el Excel recorre todo con un cursor). */
    static final int TAMANO_MAXIMO = 200;

    // Clase de utilidades: no se instancia.
    private ParametrosComunes() {
        // Clase de utilidad: no se instancia
    }

    /** Lo que no es positivo usa el tamaño por omisión; lo demás se acota a {@link #TAMANO_MAXIMO}. */
    static int tamano(int pedido) {
        return pedido <= 0 ? TAMANO_POR_OMISION : Math.min(pedido, TAMANO_MAXIMO);
    }

    /** Una página negativa es la primera. */
    static int pagina(int pedida) {
        return Math.max(pedida, 0);
    }

    /**
     * Cómo se escribe el filtro de categoría en el Excel: «Todas» sin filtro; si no, su nombre, o «Categoría n» si
     * no se encuentra (ya no existe o es de otra empresa).
     */
    static String rotuloDeCategoria(Integer categoriaId, Function<Integer, Optional<String>> nombre) {
        return categoriaId == null ? "Todas" : nombre.apply(categoriaId).orElse("Categoría " + categoriaId);
    }
}

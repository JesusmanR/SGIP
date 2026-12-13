package co.com.bspstore.sgip.modelo;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Los tres planes que la landing vende y que el servidor hace cumplir (spec de planes y límites, §1 y §4.1).
 *
 * Los nombres son los valores de {@code suscripciones.plan} (V55, con su CHECK), igual que
 * {@link EstadoEmpresa} lo es de {@code empresas.estado}: un plan mal escrito lo rechaza el compilador y no
 * el motor en producción. Esta enumeración es la fuente de verdad de las cifras; una prueba las fija y otra
 * del front comprueba que los textos de venta de la landing coincidan.
 *
 * Los planes están ordenados de menor a mayor y {@link #incluye(Funcion)} depende de ese orden: quien añada
 * un plan en medio tiene que pensar qué incluye, y la prueba de funciones por plan se lo recordará.
 *
 * El plan guardado no es siempre el que rige: con la prueba gratuita vigente el negocio usa todo como Pro.
 * Eso lo decide {@code ServicioPlan}, no esta enumeración, que no sabe de fechas.
 */
public enum Plan {

    EMPRENDE("Emprende", 2, 1000),
    CRECE("Crece", 5, 5000),
    PRO("Pro", 15, null);

    private final String nombre;
    private final int maxUsuarios;
    private final Integer maxProductos;

    Plan(String nombre, int maxUsuarios, Integer maxProductos) {
        this.nombre = nombre;
        this.maxUsuarios = maxUsuarios;
        this.maxProductos = maxProductos;
    }

    /** Cómo se muestra al usuario («Emprende»), distinto del nombre de la columna («EMPRENDE»). */
    public String nombre() {
        return nombre;
    }

    /** Usuarios activos que caben, contando administradores. */
    public int maxUsuarios() {
        return maxUsuarios;
    }

    /** Productos activos que caben; vacío si el plan no pone tope. */
    public OptionalInt maxProductos() {
        return maxProductos == null ? OptionalInt.empty() : OptionalInt.of(maxProductos);
    }

    /** Si el plan trae la función: la trae desde su plan mínimo hacia arriba. */
    public boolean incluye(Funcion funcion) {
        return compareTo(funcion.planMinimo()) >= 0;
    }

    /**
     * El plan que nombra {@code texto}, sin mirar mayúsculas ni espacios en los bordes; vacío si no es uno
     * de los tres. Quien lee de la base cae a Emprende, y quien lee del cuerpo de una petición responde 400:
     * decidir qué hacer con lo desconocido es cosa del que llama.
     */
    public static Optional<Plan> de(String texto) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        String buscado = texto.trim().toUpperCase(Locale.ROOT);
        for (Plan plan : values()) {
            if (plan.name().equals(buscado)) {
                return Optional.of(plan);
            }
        }
        return Optional.empty();
    }
}

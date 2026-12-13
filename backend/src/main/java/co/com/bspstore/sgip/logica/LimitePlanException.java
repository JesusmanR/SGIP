package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.modelo.Plan;

import java.util.Locale;

/**
 * Crear un usuario activo o un producto más pasaría el tope del plan (spec de planes y límites, §4.4).
 *
 * Es un 409 con {@code codigo = LIMITE_PLAN} ({@code ManejadorErrores}). El mensaje es la plantilla de la
 * especificación tal cual y dice qué hacer: la pantalla lo muestra y añade el enlace a «Mi plan».
 *
 * Solo impide crear (o reactivar un usuario inactivo): bajar de plan con más de lo permitido no desactiva
 * nada, de modo que quien ya excede el tope sigue trabajando y solo se le niega sumar.
 */
public class LimitePlanException extends RuntimeException {

    private static final Locale COLOMBIA = Locale.forLanguageTag("es-CO");

    public LimitePlanException(String mensaje) {
        super(mensaje);
    }

    /** El plan ya tiene todos los usuarios activos que permite. */
    public static LimitePlanException deUsuarios(Plan plan) {
        return new LimitePlanException("Tu plan " + plan.nombre() + " permite " + miles(plan.maxUsuarios())
                + " usuarios activos. Desactiva uno o mejora tu plan.");
    }

    /** El plan ya tiene todos los productos activos que permite; solo se llama con un plan que tiene tope. */
    public static LimitePlanException deProductos(Plan plan) {
        return new LimitePlanException("Tu plan " + plan.nombre() + " permite "
                + miles(plan.maxProductos().orElseThrow()) + " productos. Mejora tu plan para crear más.");
    }

    /** Con el separador de miles de Colombia («1.000»), como se lee en la pantalla. */
    private static String miles(int n) {
        return String.format(COLOMBIA, "%,d", n);
    }
}

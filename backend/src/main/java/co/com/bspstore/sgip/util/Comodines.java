package co.com.bspstore.sgip.util;

/**
 * El texto que una persona escribe, como literal de un {@code LIKE}: la barra invertida, el porcentaje y el guion
 * bajo valen por sí mismos y no como comodines. La consulta que lo usa lleva el escape por omisión de MySQL
 * (la barra invertida); quien arma el patrón le agrega el {@code %} de «empieza por» o «contiene».
 */
public final class Comodines {

    private Comodines() {
        // Clase de utilidad: no se instancia
    }

    /** Antepone la barra a la barra, el porcentaje y el guion bajo (la barra, primero, para no duplicar lo escapado). */
    public static String escapar(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

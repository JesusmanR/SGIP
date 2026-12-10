package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.logica.FiltroInvalidoException;

import java.util.Locale;

/**
 * Cómo se agrupan las ventas netas: por producto o por vendedor.
 *
 * Es un enum y no el texto recibido para que la consulta elija entre dos fragmentos fijos y nunca
 * concatene lo que llegó por la dirección. Se resuelve antes de abrir una descarga, igual que el período.
 */
public enum Agrupacion {
    PRODUCTO, VENDEDOR;

    static final String NO_VALIDA = "Agrupa por producto o por vendedor.";

    /**
     * Lee el parámetro {@code agrupar}: sin valor (nulo o en blanco) es por producto; lo demás se compara sin
     * espacios ni mayúsculas ({@code Locale.ROOT}, para que no dependa de la configuración regional).
     *
     * @throws FiltroInvalidoException si no es {@code producto} ni {@code vendedor}
     */
    public static Agrupacion de(String texto) {
        // 1. Sin valor es por producto.
        if (texto == null || texto.isBlank()) {
            return PRODUCTO;
        }
        // 2. Con valor se compara normalizado; lo que no sea de las dos opciones es un 400.
        return switch (texto.trim().toLowerCase(Locale.ROOT)) {
            case "producto" -> PRODUCTO;
            case "vendedor" -> VENDEDOR;
            default -> throw new FiltroInvalidoException(NO_VALIDA);
        };
    }

    /** El valor con que el informe se identifica: {@code producto} o {@code vendedor}. */
    public String clave() {
        return name().toLowerCase(Locale.ROOT);
    }
}

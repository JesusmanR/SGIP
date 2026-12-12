package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.logica.FiltroInvalidoException;

import java.util.Locale;

/**
 * El filtro de los pendientes de reposición: lo que sigue sin llegar ({@link #PENDIENTE}, la existencia del
 * producto aún en negativo) o lo que ya llegó y está sin entregar ({@link #LLEGO}).
 *
 * Es un enum y no el texto recibido para que nada de lo que llegó por la dirección se acerque a la consulta, y
 * se resuelve antes de abrir una descarga, igual que la agrupación de las ventas netas. No es el
 * {@code ServicioEncargos.interpretar} de la caja: allí el estado es obligatorio; aquí, sin valor, es pendiente.
 */
public enum EstadoDeReposicion {
    PENDIENTE, LLEGO;

    static final String NO_VALIDO = "Filtra por estado pendiente o llegó.";

    /**
     * Lee el parámetro {@code estado}: sin valor (nulo o en blanco) es pendiente; lo demás se compara sin
     * espacios ni mayúsculas ({@code Locale.ROOT}, para que no dependa de la configuración regional) y con o sin
     * la tilde de «llegó».
     *
     * @throws FiltroInvalidoException si no es {@code pendiente} ni {@code llego}
     */
    public static EstadoDeReposicion de(String texto) {
        // 1. Sin valor es pendiente.
        if (texto == null || texto.isBlank()) {
            return PENDIENTE;
        }
        // 2. Con valor se compara normalizado (con o sin tilde); lo demás es un 400.
        return switch (texto.trim().toLowerCase(Locale.ROOT)) {
            case "pendiente" -> PENDIENTE;
            case "llego", "llegó" -> LLEGO;
            default -> throw new FiltroInvalidoException(NO_VALIDO);
        };
    }

    /** Verdadero para {@code LLEGO}: es lo que la consulta compara con {@code existencia >= 0}. */
    public boolean llego() {
        return this == LLEGO;
    }

    /** Cómo se escribe en el Excel. */
    String rotulo() {
        return this == LLEGO ? "Ya llegó" : "Pendiente";
    }
}

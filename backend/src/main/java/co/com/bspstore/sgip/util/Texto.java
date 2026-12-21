package co.com.bspstore.sgip.util;

/** Ayudas para texto que va a una columna de largo fijo. */
public final class Texto {

    private Texto() {
        // Clase de utilidad: no se instancia
    }

    /**
     * Recorta a lo más {@code maximo} caracteres. Si el corte caería entre las dos mitades de un par
     * sustituto UTF-16 (un emoji, por ejemplo), lo deja fuera entero en vez de guardar media letra.
     */
    public static String recortar(String texto, int maximo) {
        if (texto == null || texto.length() <= maximo) {
            return texto;
        }
        int corte = maximo;
        if (corte > 0 && Character.isHighSurrogate(texto.charAt(corte - 1))) {
            corte--;
        }
        return texto.substring(0, corte);
    }

    /** Quita los espacios de los bordes y convierte el vacío en nulo, que es lo que admite una columna opcional. */
    public static String oNulo(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim();
        return limpio.isEmpty() ? null : limpio;
    }
}

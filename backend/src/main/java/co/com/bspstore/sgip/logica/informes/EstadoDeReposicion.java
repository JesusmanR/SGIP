package co.com.bspstore.sgip.logica.informes;

/** Provisional (rojo): lo implementa el commit siguiente. */
public enum EstadoDeReposicion {
    PENDIENTE, LLEGO;

    static final String NO_VALIDO = "Filtra por estado pendiente o llegó.";

    public static EstadoDeReposicion de(String texto) {
        throw new UnsupportedOperationException("pendiente");
    }

    /** Verdadero para {@code LLEGO}. */
    public boolean llego() {
        return this == LLEGO;
    }
}

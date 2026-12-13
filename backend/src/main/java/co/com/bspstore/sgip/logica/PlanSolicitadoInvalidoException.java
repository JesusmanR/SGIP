package co.com.bspstore.sgip.logica;

/**
 * El administrador pidió un plan que no tiene sentido pedir: el que su empresa ya tiene. Es un 400
 * ({@code ManejadorErrores}); la petición está bien formada pero no hay nada que solicitar.
 *
 * La lanza {@code ServicioMiPlan}.
 */
public class PlanSolicitadoInvalidoException extends RuntimeException {

    /** @param mensaje el texto que verá quien usa la pantalla, sin repetir lo enviado */
    public PlanSolicitadoInvalidoException(String mensaje) {
        super(mensaje);
    }
}

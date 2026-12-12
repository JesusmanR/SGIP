package co.com.bspstore.sgip.logica;

/**
 * Un dato del turno que el servicio no admite (hoy, la base de efectivo). Es un 400. El
 * mensaje es un texto fijo que nombra la regla y no repite lo que se envió.
 *
 * La lanza {@code ServicioTurnos} al abrir, cerrar o listar turnos (montos, observación o rango de fechas que no sirven).
 */
public class DatoDeTurnoInvalidoException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public DatoDeTurnoInvalidoException(String mensaje) {
        super(mensaje);
    }
}

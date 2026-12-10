package co.com.bspstore.sgip.logica;

/**
 * El administrador de una empresa pidió un rol que no le toca repartir
 * (RF-12).
 *
 * El caso que importa es SUPER_ADMIN. Ese rol gobierna el ciclo de vida
 * de todas las empresas y los datos tributarios del país, y si un
 * administrador pudiera asignarlo se daría el mando de la plataforma
 * desde la pantalla de usuarios de su propia tienda. La RN-17 lo reserva
 * a quien opera la plataforma.
 *
 * La lanza {@code ServicioUsuarios} al asignar el rol; {@code ManejadorErrores} la responde con 403.
 */
public class RolNoAsignableException extends RuntimeException {
    /**
     * @param mensaje el texto para quien administra los usuarios
     */
    public RolNoAsignableException(String mensaje) {
        super(mensaje);
    }
}

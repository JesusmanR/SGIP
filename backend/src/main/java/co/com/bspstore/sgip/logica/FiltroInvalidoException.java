package co.com.bspstore.sgip.logica;

/**
 * Un filtro de consulta trae un valor que no existe.
 *
 * Se distingue de los datos inválidos de un cuerpo porque llega por la
 * dirección y no por el cuerpo, de modo que la validación declarativa
 * de Jakarta no lo ve. El manejador la traduce a 400.
 *
 * La lanzan los servicios y controladores que leen filtros de la dirección ({@code ServicioProducto},
 * {@code ServicioClientes}, {@code ServicioCajaProductos}, {@code InformesControlador}, {@link Agrupacion}, etc.).
 */
public class FiltroInvalidoException extends RuntimeException {
    /**
     * @param mensaje qué valor del filtro no existe, redactado para quien usa la pantalla
     */
    public FiltroInvalidoException(String mensaje) {
        super(mensaje);
    }
}

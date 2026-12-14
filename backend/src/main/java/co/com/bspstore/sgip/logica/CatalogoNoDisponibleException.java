package co.com.bspstore.sgip.logica;

/**
 * El catálogo público no está disponible, por la causa que sea: la clave no tiene la forma de una clave o no
 * existe, el negocio no lo publicó, está desactivado o en modo consulta, su plan no lo incluye, o lo pedido
 * (un producto, su imagen, el logo) no existe o no es de ese negocio.
 *
 * Es una sola excepción, sin mensaje y sin datos, a propósito: quien sondea claves no debe poder distinguir
 * una causa de otra, y ningún texto puede repetir lo que escribió. Por eso tampoco extiende
 * {@link RecursoNoEncontradoException}, cuyo manejador devuelve el mensaje que lleve la excepción.
 * {@code ManejadorErrores} la responde con un 404 de cuerpo fijo.
 */
public class CatalogoNoDisponibleException extends RuntimeException {

    public CatalogoNoDisponibleException() {
        // Sin mensaje, sin causa y sin traza: cada petición a una clave que no existe lanzaría una, y la traza
        // no dice nada que no diga el sitio donde se lanza.
        super(null, null, false, false);
    }
}

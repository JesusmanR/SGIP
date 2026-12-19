package co.com.bspstore.sgip.logica;

/**
 * El domicilio o su cliente no sirven: faltan la dirección, el teléfono o quien recibe, o el
 * cliente identificado no tiene nombre o identificación. El «Consumidor final» sí sirve: es un
 * domicilio sin factura, que se entrega a nombre de quien recibe.
 * Es un 400: la venta que
 * lo pide está mal armada, sea cual sea el estado de la empresa.
 *
 * La lanzan {@code NormalizadorDeVenta}, {@code RegistradorDeVenta} y {@code ServicioClientes}.
 */
public class DatosDeDomicilioIncompletosException extends RuntimeException {

    /**
     * @param mensaje el texto que verá quien usa la pantalla; nombra la regla y no repite lo enviado
     */
    public DatosDeDomicilioIncompletosException(String mensaje) {
        super(mensaje);
    }
}

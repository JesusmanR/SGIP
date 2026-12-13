package co.com.bspstore.sgip.modelo;

/**
 * Lo que un plan puede incluir o no (spec de planes y límites, §1 y §4.1).
 *
 * Solo están las funciones que existen hoy y que alguna vez se niegan. Lo que todos los planes traen
 * (caja con recibo, clientes y proveedores, cotizaciones, control de inventario, panel) no es una
 * {@code Funcion}: un valor que ningún plan niega no sirve para decidir nada. El catálogo con código QR
 * tampoco está hasta que exista.
 *
 * Cada función sabe desde qué plan se incluye. Es el único sitio donde se escribe esa decisión:
 * {@link Plan#incluye(Funcion)}, el mensaje de «Disponible en el plan X» y el candado de la pantalla
 * salen de {@link #planMinimo()}, de modo que no pueden contradecirse.
 */
public enum Funcion {

    IMPORTAR_PRECIOS(Plan.CRECE, "importar listas de precios"),
    INFORMES(Plan.CRECE, "informes en Excel"),
    DOMICILIOS(Plan.CRECE, "domicilios"),
    ENCARGOS(Plan.CRECE, "encargos"),
    ORDENES_COMPRA(Plan.PRO, "órdenes de compra");

    private final Plan planMinimo;
    private final String texto;

    Funcion(Plan planMinimo, String texto) {
        this.planMinimo = planMinimo;
        this.texto = texto;
    }

    /** El plan más barato que la incluye; los de arriba también. */
    public Plan planMinimo() {
        return planMinimo;
    }

    /** Cómo se nombra en una frase («Tu plan Emprende no incluye domicilios»), en minúscula y sin artículo. */
    public String texto() {
        return texto;
    }
}

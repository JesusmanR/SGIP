package co.com.bspstore.sgip.logica.registro;

/**
 * La versión vigente de los términos y la política de datos que se muestran en {@code /terminos}: la fecha del texto.
 *
 * Todo cambio del texto cambia la versión, también completar los datos del responsable: si no, una misma versión
 * señalaría dos textos y la aceptación guardada en {@code usuarios.terminos_version} dejaría de decir qué se aceptó.
 * Una prueba del front lee esta constante y la compara con la de la página.
 */
public final class TerminosDelServicio {

    public static final String VERSION = "2026-12-21";

    private TerminosDelServicio() {
        // Clase de constantes: no se instancia
    }
}

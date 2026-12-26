package co.com.bspstore.sgip.logica.google;

/**
 * Ni la cuenta de Google ni su correo tienen cuenta en SGIP. Se responde 404 {@code SIN_CUENTA} con el correo y el
 * nombre, para que el front lleve a la persona al registro sin volver a elegir la cuenta. Solo lo sabe quien acaba de
 * probar que el correo es suyo.
 */
public class SinCuentaGoogleException extends RuntimeException {

    private final String correo;
    private final String nombre;

    public SinCuentaGoogleException(String correo, String nombre) {
        super("Sin cuenta para esa cuenta de Google");
        this.correo = correo;
        this.nombre = nombre;
    }

    public String getCorreo() {
        return correo;
    }

    public String getNombre() {
        return nombre;
    }
}

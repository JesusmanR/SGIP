package co.com.bspstore.sgip.logica.google;

/**
 * El correo de la cuenta de Google ya tiene una cuenta en SGIP que no se creó con Google. No se vincula: quien creó
 * antes una cuenta de Google con el correo de otra persona entraría a la cuenta de esa persona (toma anticipada). Se
 * responde 409 {@code CUENTA_CON_CLAVE}.
 */
public class CuentaConClaveException extends RuntimeException {

    public CuentaConClaveException() {
        super("El correo ya tiene una cuenta con contraseña");
    }
}

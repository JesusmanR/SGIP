package co.com.bspstore.sgip.logica.google;

/**
 * La cuenta vinculada a esa cuenta de Google está inactiva o bloqueada. La bitácora guarda el motivo; la respuesta
 * (401 {@code CUENTA_NO_USABLE}) no lo dice. La transacción del ingreso no se revierte con esta excepción, para que
 * la bitácora quede.
 */
public class CuentaNoUsableGoogleException extends RuntimeException {

    public CuentaNoUsableGoogleException() {
        super("La cuenta no se puede usar");
    }
}

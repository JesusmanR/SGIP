package co.com.bspstore.sgip.logica.google;

import java.util.Optional;

/**
 * Confirma que una credencial (el ID token que entrega el botón de Google) es de Google, para SGIP y vigente.
 *
 * Es una interfaz para que el controlador y sus pruebas no dependan de Google: las pruebas usan uno falso, y la
 * verificación real ({@link VerificadorGoogleJwt}) se prueba con llaves generadas en la prueba.
 */
public interface VerificadorGoogle {

    /**
     * @return la identidad de la cuenta de Google
     * @throws CredencialGoogleInvalidaException si la credencial no sirve, o si no hay ID de cliente
     * @throws CorreoSinAutoridadGoogleException si el correo no es de Gmail ni de un Workspace que Google respalde
     */
    IdentidadGoogle verificar(String credencial);

    /** El ID de cliente público, o vacío si no hay: sin él el front no muestra ningún botón de Google. */
    Optional<String> clienteId();
}

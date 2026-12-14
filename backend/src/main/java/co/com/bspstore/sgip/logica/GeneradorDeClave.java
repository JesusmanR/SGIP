package co.com.bspstore.sgip.logica;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * La clave del enlace del catálogo público: 24 bytes de {@link SecureRandom} en base64url sin relleno, que
 * son 32 caracteres de {@code [A-Za-z0-9_-]}. Quien tenga el enlace ve el catálogo, así que la clave no puede
 * ser adivinable.
 */
@Component
public class GeneradorDeClave {

    private static final int BYTES = 24;

    private final SecureRandom azar = new SecureRandom();

    public String nueva() {
        byte[] bytes = new byte[BYTES];
        azar.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

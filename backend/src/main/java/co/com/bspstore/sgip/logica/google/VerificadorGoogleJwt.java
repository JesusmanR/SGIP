package co.com.bspstore.sgip.logica.google;

import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.util.Optional;

public class VerificadorGoogleJwt implements VerificadorGoogle {

    static final int CREDENCIAL_MAXIMA = 4096;

    public VerificadorGoogleJwt(JwtDecoder decodificador, String clienteId) {
    }

    @Override
    public IdentidadGoogle verificar(String credencial) {
        throw new UnsupportedOperationException("sin implementar");
    }

    @Override
    public Optional<String> clienteId() {
        return Optional.empty();
    }
}

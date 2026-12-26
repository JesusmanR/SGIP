package co.com.bspstore.sgip.logica.google;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class ConfiguracionGoogle {

    static final String LLAVES_DE_GOOGLE = "";

    @Bean
    VerificadorGoogle verificadorGoogle(@Value("${sgip.google.cliente-id:}") String clienteId) {
        return new VerificadorGoogleJwt(null, clienteId);
    }

    static RestTemplate clienteConTiempos() {
        return new RestTemplate();
    }
}

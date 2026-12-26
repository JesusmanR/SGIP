package co.com.bspstore.sgip.logica.google;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.client.RestOperations;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * El verificador de las credenciales de Google (ADR-0041).
 *
 * El ID de cliente sale de {@code sgip.google.cliente-id}; Spring también lo toma de la variable de entorno
 * {@code SGIP_GOOGLE_CLIENTE_ID}. Vacío o en blanco es «sin ID»: el verificador existe igual, no acepta nada y la
 * configuración pública responde {@code null}, así el front no muestra ningún botón.
 *
 * El decodificador lee las llaves públicas de Google la primera vez que las necesita, no al arrancar, y las guarda en
 * caché. No se expone como bean: un {@code JwtDecoder} en el contexto invitaría a usarlo para otra cosa.
 */
@Configuration
public class ConfiguracionGoogle {

    static final String LLAVES_DE_GOOGLE = "https://www.googleapis.com/oauth2/v3/certs";
    /** Si Google no responde, el ingreso falla pronto con un 401 en vez de dejar el hilo esperando. */
    private static final Duration ESPERA = Duration.ofSeconds(5);

    @Bean
    VerificadorGoogle verificadorGoogle(@Value("${sgip.google.cliente-id:}") String clienteId) {
        return new VerificadorGoogleJwt(decodificador(clienteConTiempos()), clienteId);
    }

    static RestTemplate clienteConTiempos() {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(ESPERA);
        fabrica.setReadTimeout(ESPERA);
        return new RestTemplate(fabrica);
    }

    /** RS256, el algoritmo con que firma Google; sin descubrir algoritmos, que pediría las llaves al arrancar. */
    private static JwtDecoder decodificador(RestOperations cliente) {
        return NimbusJwtDecoder.withJwkSetUri(LLAVES_DE_GOOGLE).restOperations(cliente).build();
    }
}

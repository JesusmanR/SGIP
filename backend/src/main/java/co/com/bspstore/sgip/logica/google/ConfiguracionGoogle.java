package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.jwk.source.URLBasedJWKSetSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.time.Duration;

/**
 * El verificador de las credenciales de Google (ADR-0041).
 *
 * El ID de cliente sale de {@code sgip.google.cliente-id}; Spring también lo toma de la variable de entorno
 * {@code SGIP_GOOGLE_CLIENTE_ID}. Vacío o en blanco es «sin ID»: el verificador existe igual, no acepta nada y la
 * configuración pública responde {@code null}, así el front no muestra ningún botón.
 *
 * El decodificador lee las llaves públicas de Google la primera vez que las necesita, no al arrancar, las guarda en
 * caché y no las vuelve a pedir antes de 30 segundos, ni ante un {@code kid} desconocido. Si Google no responde, sigue
 * con las últimas que descargó. No se expone como bean: un {@code JwtDecoder} en el contexto invitaría a usarlo para
 * otra cosa.
 */
@Configuration
public class ConfiguracionGoogle {

    static final String LLAVES_DE_GOOGLE = "https://www.googleapis.com/oauth2/v3/certs";
    /** Si Google no responde, el ingreso falla pronto con un 401 en vez de dejar el hilo esperando. */
    private static final Duration ESPERA = Duration.ofSeconds(5);
    /** El juego de llaves de Google pesa unos pocos KB; lo que pase de aquí no se lee. */
    private static final int LLAVES_BYTES_MAXIMOS = 50 * 1024;
    /**
     * Cuánto se guardan las llaves. Google las rota cada pocos días y publica la nueva antes de firmar con ella, y un
     * {@code kid} desconocido ya adelanta la descarga: con Google disponible, este plazo solo decide cuánto se sigue
     * aceptando una llave que Google retiró. Una hora, lo que dura un ID token, son a lo sumo 24 descargas al día por
     * esta causa.
     */
    static final Duration VIGENCIA_DE_LAS_LLAVES = Duration.ofHours(1);
    /** La ventana del límite: corta, para que una llave nueva o un fallo de red no dejen a nadie fuera mucho rato. */
    static final Duration ENTRE_DESCARGAS = Duration.ofSeconds(30);
    /**
     * Cuánto se siguen usando las últimas llaves buenas si no se pueden descargar, contado desde la última descarga que
     * funcionó; la caché puede añadir hasta su propio plazo. Así una caída corta no deja a nadie sin entrar.
     */
    static final Duration TOLERANCIA_A_CAIDAS = Duration.ofHours(12);
    /**
     * Lo que un ingreso espera la descarga que ya hace otro antes de rendirse. No acota al que descarga: la espera de
     * lectura cuenta por cada lectura y la búsqueda DNS no tiene límite, así que puede tardar más de 10 segundos.
     */
    private static final Duration ESPERA_DE_TURNO = Duration.ofSeconds(15);

    @Bean
    VerificadorGoogle verificadorGoogle(@Value("${sgip.google.cliente-id:}") String clienteId) {
        return new VerificadorGoogleJwt(decodificador(LLAVES_DE_GOOGLE), clienteId);
    }

    static DefaultResourceRetriever recuperadorConTiempos() {
        int espera = (int) ESPERA.toMillis();
        return new DefaultResourceRetriever(espera, espera, LLAVES_BYTES_MAXIMOS);
    }

    /** RS256, el algoritmo con que firma Google; sin descubrir algoritmos, que pediría las llaves al arrancar. */
    static JwtDecoder decodificador(String urlDeLasLlaves) {
        return decodificador(urlDeLasLlaves, ENTRE_DESCARGAS, VIGENCIA_DE_LAS_LLAVES, TOLERANCIA_A_CAIDAS);
    }

    /** Con los plazos a la mano, para que las pruebas no esperen los de producción. */
    static JwtDecoder decodificador(String urlDeLasLlaves, Duration entreDescargas, Duration vigencia,
                                    Duration tolerancia) {
        return NimbusJwtDecoder.withJwkSource(llavesEnCache(urlDeLasLlaves, entreDescargas, vigencia, tolerancia))
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
    }

    /**
     * La caché de Nimbus sobre una descarga con tope. Sin su límite propio (ver {@link UnaDescargaPorIntervalo}) y sin
     * refresco adelantado, que abre un ejecutor de fondo para ahorrar la espera de un solo ingreso por hora.
     */
    private static JWKSource<SecurityContext> llavesEnCache(String urlDeLasLlaves, Duration entreDescargas,
                                                            Duration vigencia, Duration tolerancia) {
        URL url;
        try {
            url = URI.create(urlDeLasLlaves).toURL();
        } catch (MalformedURLException e) {
            throw new IllegalStateException("La dirección de las llaves de Google no es válida", e);
        }
        return JWKSourceBuilder.create(new UnaDescargaPorIntervalo(
                        new URLBasedJWKSetSource<>(url, recuperadorConTiempos()), entreDescargas,
                        System::currentTimeMillis))
                .cache(vigencia.toMillis(), ESPERA_DE_TURNO.toMillis())
                .outageTolerant(tolerancia.toMillis())
                .rateLimited(false)
                .refreshAheadCache(false)
                .build();
    }
}

package co.com.bspstore.sgip.logica.google;

import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * El verificador de producción: lee las llaves de Google con tiempos de espera acotados y, sin ID de cliente, existe
 * pero no acepta nada. Ninguna prueba llama a Google: construir el decodificador no lee las llaves.
 */
class ConfiguracionGoogleTest {

    private final ConfiguracionGoogle configuracion = new ConfiguracionGoogle();

    @Test
    void lasLlavesSeLeenConCincoSegundosDeConexionYCincoDeLectura() {
        RestTemplate cliente = ConfiguracionGoogle.clienteConTiempos();

        SimpleClientHttpRequestFactory fabrica =
                assertInstanceOf(SimpleClientHttpRequestFactory.class, cliente.getRequestFactory());
        assertEquals(5000, ReflectionTestUtils.getField(fabrica, "connectTimeout"));
        assertEquals(5000, ReflectionTestUtils.getField(fabrica, "readTimeout"));
    }

    @Test
    void lasLlavesSonLasPublicasDeGoogle() {
        assertEquals("https://www.googleapis.com/oauth2/v3/certs", ConfiguracionGoogle.LLAVES_DE_GOOGLE);
    }

    @Test
    void conElIdConfiguradoLoPublica() {
        VerificadorGoogle verificador = configuracion.verificadorGoogle("123-abc.apps.googleusercontent.com");

        assertEquals(Optional.of("123-abc.apps.googleusercontent.com"), verificador.clienteId());
    }

    @Test
    void sinIdExisteYNoAceptaNada() {
        VerificadorGoogle verificador = configuracion.verificadorGoogle("");

        assertEquals(Optional.empty(), verificador.clienteId());
        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador.verificar("a.b.c"));
    }
}

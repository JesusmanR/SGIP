package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.util.DefaultResourceRetriever;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * El verificador de producción: lee las llaves de Google con tiempos de espera acotados y, sin ID de cliente, existe
 * pero no acepta nada. Ninguna prueba llama a Google: construir el decodificador no lee las llaves.
 */
class ConfiguracionGoogleTest {

    private final ConfiguracionGoogle configuracion = new ConfiguracionGoogle();

    @Test
    void lasLlavesSeLeenConCincoSegundosDeConexionYCincoDeLecturaYConTope() {
        DefaultResourceRetriever recuperador = ConfiguracionGoogle.recuperadorConTiempos();

        assertEquals(5000, recuperador.getConnectTimeout());
        assertEquals(5000, recuperador.getReadTimeout());
        assertEquals(50 * 1024, recuperador.getSizeLimit());
    }

    @Test
    void lasLlavesSonLasPublicasDeGoogle() {
        assertEquals("https://www.googleapis.com/oauth2/v3/certs", ConfiguracionGoogle.LLAVES_DE_GOOGLE);
    }

    @Test
    void lasLlavesSeGuardanUnaHoraToleranDoceDeCaidaYNoSePidenAntesDeTreintaSegundos() {
        assertEquals(Duration.ofHours(1), ConfiguracionGoogle.VIGENCIA_DE_LAS_LLAVES);
        assertEquals(Duration.ofHours(12), ConfiguracionGoogle.TOLERANCIA_A_CAIDAS);
        assertEquals(Duration.ofSeconds(30), ConfiguracionGoogle.ENTRE_DESCARGAS);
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

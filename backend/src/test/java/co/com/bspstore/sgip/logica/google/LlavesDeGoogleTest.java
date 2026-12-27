package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * El decodificador de producción contra un servidor de llaves local que cuenta las descargas: ninguna credencial
 * puede hacer que SGIP le pida las llaves a Google más de una vez cada 30 segundos.
 */
class LlavesDeGoogleTest {

    private static RSAKey llave;
    private static RSAKey ajena;

    private final AtomicInteger descargas = new AtomicInteger();
    private HttpServer servidor;
    private ExecutorService hilos;
    private volatile int estado = 200;
    private volatile String respuesta;
    private volatile long demora;

    @BeforeAll
    static void generarLlaves() throws Exception {
        llave = new RSAKeyGenerator(2048).keyID("llave-vigente").generate();
        ajena = new RSAKeyGenerator(2048).keyID("llave-ajena").generate();
    }

    @BeforeEach
    void levantarServidorDeLlaves() throws Exception {
        respuesta = new JWKSet(llave.toPublicJWK()).toString();
        hilos = Executors.newCachedThreadPool();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/certs", intercambio -> {
            descargas.incrementAndGet();
            try {
                Thread.sleep(demora);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
            intercambio.close();
        });
        servidor.setExecutor(hilos);
        servidor.start();
    }

    @AfterEach
    void apagarServidorDeLlaves() {
        servidor.stop(0);
        hilos.shutdownNow();
    }

    private JwtDecoder decodificador() {
        return ConfiguracionGoogle.decodificador(
                "http://" + servidor.getAddress().getHostString() + ":" + servidor.getAddress().getPort() + "/certs");
    }

    private static String firmar(RSAKey con, String kid, JWSAlgorithm algoritmo, Instant vence) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(algoritmo).keyID(kid).build(),
                new JWTClaimsSet.Builder().subject("123").expirationTime(Date.from(vence)).build());
        jwt.sign(new RSASSASigner(con));
        return jwt.serialize();
    }

    private static String bueno() throws Exception {
        return firmar(llave, llave.getKeyID(), JWSAlgorithm.RS256, Instant.now().plusSeconds(3600));
    }

    private static String conKidInventado(int i) throws Exception {
        return firmar(ajena, "inventado-" + i, JWSAlgorithm.RS256, Instant.now().plusSeconds(3600));
    }

    @Test
    void construirElDecodificadorNoDescargaNada() {
        decodificador();

        assertEquals(0, descargas.get());
    }

    @Test
    void diezKidInventadosSeguidosProvocanUnaSolaDescarga() throws Exception {
        JwtDecoder decodificador = decodificador();

        for (int i = 0; i < 10; i++) {
            String token = conKidInventado(i);
            // Token malo, no «no se pudo leer las llaves»: así no deja un aviso en el registro por cada intento.
            assertThrows(BadJwtException.class, () -> decodificador.decode(token));
        }

        assertEquals(1, descargas.get());
    }

    @Test
    void unTokenValidoSeVerificaSinDescargaExtraAunqueLleguenKidInventados() throws Exception {
        JwtDecoder decodificador = decodificador();

        assertEquals("123", decodificador.decode(bueno()).getSubject());
        for (int i = 0; i < 10; i++) {
            String token = conKidInventado(i);
            assertThrows(BadJwtException.class, () -> decodificador.decode(token));
        }
        assertEquals("123", decodificador.decode(bueno()).getSubject());

        assertEquals(1, descargas.get());
    }

    @Test
    void losPrimerosIngresosSimultaneosCompartenLaDescarga() throws Exception {
        demora = 300;
        JwtDecoder decodificador = decodificador();
        String token = bueno();

        List<Future<String>> ingresos = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ingresos.add(hilos.submit(() -> decodificador.decode(token).getSubject()));
        }
        for (Future<String> ingreso : ingresos) {
            assertEquals("123", ingreso.get());
        }

        assertEquals(1, descargas.get());
    }

    @Test
    void siLasLlavesNoSePuedenLeerEsCredencialInvalidaYNoSeInsiste() throws Exception {
        estado = 500;
        VerificadorGoogle verificador = new VerificadorGoogleJwt(decodificador(), "123-abc");
        String token = bueno();

        for (int i = 0; i < 10; i++) {
            assertThrows(CredencialGoogleInvalidaException.class, () -> verificador.verificar(token));
        }

        assertEquals(1, descargas.get());
    }

    /** Las llaves de Google pesan unos pocos KB; 50 KB es el tope. */
    @Test
    void noLeeUnaRespuestaDeLlavesDesmedida() throws Exception {
        respuesta = respuesta + " ".repeat(60 * 1024);
        JwtDecoder decodificador = decodificador();
        String token = bueno();

        assertThrows(JwtException.class, () -> decodificador.decode(token));
    }

    @Test
    void rechazaUnTokenVencido() throws Exception {
        String token = firmar(llave, llave.getKeyID(), JWSAlgorithm.RS256, Instant.now().minusSeconds(600));
        JwtDecoder decodificador = decodificador();

        assertThrows(JwtValidationException.class, () -> decodificador.decode(token));
    }

    @Test
    void soloAceptaRs256() throws Exception {
        String token = firmar(llave, llave.getKeyID(), JWSAlgorithm.RS512, Instant.now().plusSeconds(3600));
        JwtDecoder decodificador = decodificador();

        assertThrows(BadJwtException.class, () -> decodificador.decode(token));
    }
}

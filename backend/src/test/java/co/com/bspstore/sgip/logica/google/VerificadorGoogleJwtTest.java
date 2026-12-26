package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * La verificación del ID token de Google sin llamar a Google: los tokens se firman con una llave RSA generada aquí y
 * el decodificador confía solo en ella ({@code NimbusJwtDecoder.withPublicKey}). Lo demás (emisor, audiencia,
 * correo verificado, autoridad sobre el correo) lo decide el verificador, igual que en producción.
 */
class VerificadorGoogleJwtTest {

    private static final String CLIENTE = "123-abc.apps.googleusercontent.com";

    private static RSAKey llave;
    private static RSAKey otraLlave;

    @BeforeAll
    static void generarLlaves() throws Exception {
        llave = new RSAKeyGenerator(2048).keyID("llave-de-prueba").generate();
        otraLlave = new RSAKeyGenerator(2048).keyID("llave-de-prueba").generate();
    }

    private static JwtDecoder decodificador() throws Exception {
        return NimbusJwtDecoder.withPublicKey(llave.toRSAPublicKey()).build();
    }

    private static VerificadorGoogleJwt verificador() throws Exception {
        return new VerificadorGoogleJwt(decodificador(), CLIENTE);
    }

    /** Los claims de un token de Google bueno para {@code x@gmail.com}; cada prueba cambia lo que le interesa. */
    private static JWTClaimsSet.Builder claims() {
        Instant ahora = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(CLIENTE)
                .subject("110169484474386276334")
                .issueTime(Date.from(ahora.minusSeconds(60)))
                .expirationTime(Date.from(ahora.plusSeconds(3600)))
                .claim("email", "x@gmail.com")
                .claim("email_verified", true)
                .claim("name", "Ana Pérez");
    }

    private static String firmar(JWTClaimsSet claims, RSAKey con) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(con.getKeyID())
                .type(JOSEObjectType.JWT).build(), claims);
        jwt.sign(new RSASSASigner(con));
        return jwt.serialize();
    }

    private static String token(Consumer<JWTClaimsSet.Builder> cambio) throws Exception {
        JWTClaimsSet.Builder b = claims();
        cambio.accept(b);
        return firmar(b.build(), llave);
    }

    private static String bueno() throws Exception {
        return token(b -> { });
    }

    // ---------------------------------------------------------------- lo que se acepta

    @Test
    void aceptaUnTokenValidoDeGmailYDevuelveLaIdentidad() throws Exception {
        IdentidadGoogle identidad = verificador().verificar(bueno());

        assertEquals(new IdentidadGoogle("x@gmail.com", "Ana Pérez", "110169484474386276334"), identidad);
    }

    @Test
    void elCorreoLlegaSinEspaciosYEnMinusculas() throws Exception {
        IdentidadGoogle identidad = verificador().verificar(token(b -> b.claim("email", " X.Ana@Gmail.COM ")));

        assertEquals("x.ana@gmail.com", identidad.correo());
    }

    @Test
    void aceptaElEmisorSinEsquema() throws Exception {
        verificador().verificar(token(b -> b.issuer("accounts.google.com")));
    }

    @Test
    void aceptaElCorreoVerificadoComoTexto() throws Exception {
        verificador().verificar(token(b -> b.claim("email_verified", "true")));
    }

    @Test
    void aceptaGooglemail() throws Exception {
        assertEquals("x@googlemail.com",
                verificador().verificar(token(b -> b.claim("email", "x@googlemail.com"))).correo());
    }

    @Test
    void sinNombreDevuelveElNombreVacio() throws Exception {
        assertEquals("", verificador().verificar(token(b -> b.claim("name", null))).nombre());
    }

    @Test
    void aceptaUnCorreoDeWorkspaceConSuDominio() throws Exception {
        IdentidadGoogle identidad = verificador().verificar(
                token(b -> b.claim("email", "x@empresa.co").claim("hd", "empresa.co")));

        assertEquals("x@empresa.co", identidad.correo());
    }

    @Test
    void elIdDeClienteSePublicaSinEspacios() {
        assertEquals(Optional.of(CLIENTE), new VerificadorGoogleJwt(mock(JwtDecoder.class), "  " + CLIENTE + " ")
                .clienteId());
    }

    // ---------------------------------------------------------------- lo que se rechaza

    @Test
    void rechazaLaFirmaDeOtraLlave() throws Exception {
        String ajeno = firmar(claims().build(), otraLlave);

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(ajeno));
    }

    @Test
    void rechazaOtraAudiencia() throws Exception {
        String t = token(b -> b.audience("otro.apps.googleusercontent.com"));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaSinAudiencia() throws Exception {
        String t = token(b -> b.audience((List<String>) null));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example.com", "accounts.google.com.evil.co", "http://accounts.google.com"})
    void rechazaOtroEmisor(String emisor) throws Exception {
        String t = token(b -> b.issuer(emisor));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaSinEmisor() throws Exception {
        String t = token(b -> b.issuer(null));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    /** Vencido hace diez minutos: más que la tolerancia de reloj del validador (60 s). */
    @Test
    void rechazaUnTokenVencido() throws Exception {
        Instant ahora = Instant.now();
        String t = token(b -> b.issueTime(Date.from(ahora.minusSeconds(4200)))
                .expirationTime(Date.from(ahora.minusSeconds(600))));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaUnTokenSinVencimiento() throws Exception {
        String t = token(b -> b.expirationTime(null));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "FALSE"})
    void rechazaElCorreoNoVerificadoComoTexto(String valor) throws Exception {
        String t = token(b -> b.claim("email_verified", valor));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaElCorreoNoVerificado() throws Exception {
        String t = token(b -> b.claim("email_verified", false));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaSinLaMarcaDeCorreoVerificado() throws Exception {
        String t = token(b -> b.claim("email_verified", null));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rechazaSinCorreo(String correo) throws Exception {
        String t = token(b -> b.claim("email", correo));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    /** La misma regla del registro (CORREO_CON_DOMINIO y 120 caracteres): la cuenta nacería sin poder entrar. */
    @ParameterizedTest
    @ValueSource(strings = {"juan@gmail", "juan perez@gmail.com", "an\u200Ba@gmail.com"})
    void rechazaUnCorreoQueElRegistroNoAceptaria(String correo) throws Exception {
        String t = token(b -> b.claim("email", correo));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaUnCorreoDeMasDe120Caracteres() throws Exception {
        String t = token(b -> b.claim("email", "a".repeat(111) + "@gmail.com"));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void rechazaSinSub(String sub) throws Exception {
        String t = token(b -> b.subject(sub));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaUnSubDeMasDe255Caracteres() throws Exception {
        String t = token(b -> b.subject("1".repeat(256)));

        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar(t));
    }

    @Test
    void rechazaBasuraQueNoEsUnToken() throws Exception {
        assertThrows(CredencialGoogleInvalidaException.class, () -> verificador().verificar("no-es-un-jwt"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void rechazaLaCredencialEnBlancoSinDecodificar(String credencial) {
        JwtDecoder decodificador = mock(JwtDecoder.class);

        assertThrows(CredencialGoogleInvalidaException.class,
                () -> new VerificadorGoogleJwt(decodificador, CLIENTE).verificar(credencial));
        verifyNoInteractions(decodificador);
    }

    @Test
    void rechazaLaCredencialDeMasDe4096CaracteresSinDecodificar() {
        JwtDecoder decodificador = mock(JwtDecoder.class);

        assertThrows(CredencialGoogleInvalidaException.class,
                () -> new VerificadorGoogleJwt(decodificador, CLIENTE).verificar("a".repeat(4097)));
        verifyNoInteractions(decodificador);
    }

    /** Las llaves de Google no se pudieron leer (red caída, tiempo agotado): es un 401 como cualquier otro. */
    @Test
    void siNoSePuedenLeerLasLlavesEsUnaCredencialInvalida() throws Exception {
        JwtDecoder decodificador = mock(JwtDecoder.class);
        when(decodificador.decode(any())).thenThrow(new JwtException("Couldn't retrieve remote JWK set"));

        String t = bueno();
        assertThrows(CredencialGoogleInvalidaException.class,
                () -> new VerificadorGoogleJwt(decodificador, CLIENTE).verificar(t));
    }

    // ---------------------------------------------------------------- la autoridad sobre el correo

    @Test
    void unCorreoAjenoSinDominioDeWorkspaceNoTieneAutoridad() throws Exception {
        String t = token(b -> b.claim("email", "x@yahoo.com"));

        assertThrows(CorreoSinAutoridadGoogleException.class, () -> verificador().verificar(t));
    }

    @Test
    void unCorreoDeWorkspaceConOtroDominioNoTieneAutoridad() throws Exception {
        String t = token(b -> b.claim("email", "x@empresa.co").claim("hd", "otra.co"));

        assertThrows(CorreoSinAutoridadGoogleException.class, () -> verificador().verificar(t));
    }

    @Test
    void unSubdominioNoEsElDominioDeWorkspace() throws Exception {
        String t = token(b -> b.claim("email", "x@ventas.empresa.co").claim("hd", "empresa.co"));

        assertThrows(CorreoSinAutoridadGoogleException.class, () -> verificador().verificar(t));
    }

    // ---------------------------------------------------------------- sin ID de cliente

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void sinIdDeClienteRechazaTodoYNoPublicaNada(String clienteId) throws Exception {
        JwtDecoder decodificador = mock(JwtDecoder.class);
        VerificadorGoogleJwt sinId = new VerificadorGoogleJwt(decodificador, clienteId);

        String t = bueno();
        assertThrows(CredencialGoogleInvalidaException.class, () -> sinId.verificar(t));
        assertEquals(Optional.empty(), sinId.clienteId());
        verifyNoInteractions(decodificador);
    }
}

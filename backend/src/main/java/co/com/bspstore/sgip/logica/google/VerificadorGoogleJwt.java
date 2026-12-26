package co.com.bspstore.sgip.logica.google;

import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Verifica el ID token de Google Identity Services (ADR-0041).
 *
 * El {@link JwtDecoder} comprueba la firma con las llaves públicas de Google y el vencimiento ({@code exp} y
 * {@code nbf}, con su tolerancia de reloj). Lo demás lo decide esta clase, para que valga igual con cualquier
 * decodificador, también el de las pruebas:
 * <ul>
 *   <li>el emisor es Google ({@code iss}, con o sin esquema, como lo emite Google);</li>
 *   <li>la audiencia incluye nuestro ID de cliente: un token emitido para otra app no sirve aquí;</li>
 *   <li>tiene vencimiento: el validador de tiempo deja pasar un token sin {@code exp};</li>
 *   <li>el correo existe, está verificado y cumple la misma regla que el registro;</li>
 *   <li>Google es la autoridad del correo: Gmail, o el dominio de Workspace ({@code hd}) igual al del correo.</li>
 * </ul>
 *
 * Sin ID de cliente, o con una credencial vacía o demasiado larga, rechaza sin decodificar. Ningún mensaje ni
 * registro lleva la credencial.
 */
public class VerificadorGoogleJwt implements VerificadorGoogle {

    private static final Logger LOG = LoggerFactory.getLogger(VerificadorGoogleJwt.class);

    /** Ningún ID token de Google se acerca a esto; el tope evita decodificar lo que llegue sin límite. */
    static final int CREDENCIAL_MAXIMA = 4096;
    /** El mismo tope que el correo del registro y la columna {@code usuarios.correo}. */
    private static final int CORREO_MAXIMO = 120;
    /** El de la columna {@code usuarios.google_sub} (V59). */
    private static final int SUB_MAXIMO = 255;

    private static final Set<String> EMISORES = Set.of("accounts.google.com", "https://accounts.google.com");
    private static final Set<String> DOMINIOS_DE_GMAIL = Set.of("gmail.com", "googlemail.com");
    private static final Pattern CORREO_CON_DOMINIO = Pattern.compile(SolicitudRegistro.CORREO_CON_DOMINIO);

    private final JwtDecoder decodificador;
    /** Nulo si no hay: una cadena vacía o en blanco es lo mismo que no tenerlo. */
    private final String clienteId;

    public VerificadorGoogleJwt(JwtDecoder decodificador, String clienteId) {
        this.decodificador = decodificador;
        this.clienteId = clienteId == null || clienteId.isBlank() ? null : clienteId.strip();
    }

    @Override
    public Optional<String> clienteId() {
        return Optional.ofNullable(clienteId);
    }

    @Override
    public IdentidadGoogle verificar(String credencial) {
        // 1. Lo que se rechaza sin decodificar: sin ID de cliente no hay audiencia contra la cual comprobar.
        if (clienteId == null || credencial == null || credencial.isBlank()
                || credencial.length() > CREDENCIAL_MAXIMA) {
            throw new CredencialGoogleInvalidaException();
        }
        // 2. La firma y el vencimiento.
        Jwt jwt;
        try {
            jwt = decodificador.decode(credencial);
        } catch (BadJwtException e) {
            throw new CredencialGoogleInvalidaException();
        } catch (JwtException e) {
            // No es el token: no se pudieron leer las llaves de Google (red, tiempo de espera). Se avisa en el log
            // para que se note si se repite; a quien entra le llega el mismo 401.
            LOG.warn("No se pudo verificar una credencial de Google: {}", e.getMessage());
            throw new CredencialGoogleInvalidaException();
        }
        // 3. Los claims. Un claim con un tipo inesperado no convierte: es una credencial que no sirve.
        try {
            return identidadDe(jwt);
        } catch (IllegalArgumentException e) {
            throw new CredencialGoogleInvalidaException();
        }
    }

    private IdentidadGoogle identidadDe(Jwt jwt) {
        // Set.of no admite preguntar por nulo: sin emisor, se rechaza antes.
        String emisor = jwt.getClaimAsString("iss");
        if (emisor == null || !EMISORES.contains(emisor)) {
            throw new CredencialGoogleInvalidaException();
        }
        List<String> audiencia = jwt.getAudience();
        if (audiencia == null || !audiencia.contains(clienteId)) {
            throw new CredencialGoogleInvalidaException();
        }
        if (jwt.getExpiresAt() == null) {
            throw new CredencialGoogleInvalidaException();
        }
        Object verificado = jwt.getClaims().get("email_verified");
        if (!Boolean.TRUE.equals(verificado) && !"true".equals(verificado)) {
            throw new CredencialGoogleInvalidaException();
        }

        String correo = correoDe(jwt);
        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank() || sub.length() > SUB_MAXIMO) {
            throw new CredencialGoogleInvalidaException();
        }
        exigirAutoridad(correo, jwt.getClaimAsString("hd"));

        String nombre = jwt.getClaimAsString("name");
        return new IdentidadGoogle(correo, nombre == null ? "" : nombre.strip(), sub);
    }

    /** El correo normalizado, con la misma regla que el registro: si no, la cuenta nacería sin poder volver a entrar. */
    private static String correoDe(Jwt jwt) {
        String correo = jwt.getClaimAsString("email");
        if (correo == null || correo.isBlank()) {
            throw new CredencialGoogleInvalidaException();
        }
        correo = correo.strip().toLowerCase(Locale.ROOT);
        if (correo.length() > CORREO_MAXIMO || !CORREO_CON_DOMINIO.matcher(correo).matches()) {
            throw new CredencialGoogleInvalidaException();
        }
        return correo;
    }

    /**
     * Una cuenta de Google se puede crear con un correo ajeno (de Yahoo, por ejemplo), y que Google lo marque
     * verificado no prueba que siga siendo de quien la usa. Solo se aceptan los correos de los que Google es la
     * autoridad: Gmail, o un Workspace cuyo dominio ({@code hd}) es exactamente el del correo.
     */
    private static void exigirAutoridad(String correo, String hd) {
        String dominio = correo.substring(correo.lastIndexOf('@') + 1);
        if (DOMINIOS_DE_GMAIL.contains(dominio)) {
            return;
        }
        if (hd == null || !hd.strip().toLowerCase(Locale.ROOT).equals(dominio)) {
            throw new CorreoSinAutoridadGoogleException();
        }
    }
}

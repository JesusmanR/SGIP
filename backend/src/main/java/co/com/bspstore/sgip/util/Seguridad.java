package co.com.bspstore.sgip.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Utilidades de seguridad de la capa de Java: hash de contraseñas y generación de tokens de sesión.
 *
 * Es una clase sin estado que usan la lógica de autenticación ({@code ServicioAutenticacion}, recuperación de
 * clave) y el filtro de sesión. Aquí no hay acceso a la base: solo criptografía de la JDK.
 * <ul>
 *   <li>Contraseñas: PBKDF2 con HMAC-SHA256, sal aleatoria y 120 000 iteraciones; se guardan como
 *       {@code pbkdf2$iteraciones$sal$hash} para poder subir el costo sin romper las claves viejas.</li>
 *   <li>Tokens de sesión: azar puro de 256 bits; en la base solo se guarda su SHA-256.</li>
 * </ul>
 */
public final class Seguridad {

    private static final String ALGORITMO = "PBKDF2WithHmacSHA256";
    private static final int ITERACIONES = 120_000;
    private static final int BYTES_SAL = 16;
    private static final int BITS_HASH = 256;
    private static final int BYTES_TOKEN = 32;
    private static final String PREFIJO = "pbkdf2";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    /**
     * Hash de una clave que nadie conoce, con el mismo costo que uno real. Sirve para que las
     * ramas que no tienen nada que comprobar (un usuario que no existe, un código que ya no vale)
     * gasten igual tiempo que la rama que sí compara: si no, lo que tarda la respuesta dice qué
     * correos existen y cuáles tienen un código vigente. Va después de {@code ALEATORIO}: derivar
     * lo necesita para la sal.
     */
    public static final String HASH_FICTICIO = derivar("clave-que-nadie-conoce");

    private Seguridad() {
        // Clase de utilidad: no se instancia
    }

    /**
     * Convierte una clave en el texto que se guarda en la base, con sal propia y el costo vigente.
     * @param clave la clave en claro
     * @return {@code pbkdf2$iteraciones$sal$hash}, con sal y hash en Base64 sin relleno
     */
    public static String derivar(String clave) {
        // 1. Sal aleatoria propia de esta clave: dos usuarios con la misma clave no comparten hash.
        byte[] sal = new byte[BYTES_SAL];
        ALEATORIO.nextBytes(sal);
        byte[] hash = pbkdf2(clave.toCharArray(), sal, ITERACIONES);
        // 2. Se empaquetan prefijo, costo, sal y hash para que {@link #verificar} sepa cómo repetir el cálculo.
        Base64.Encoder b64 = Base64.getEncoder().withoutPadding();
        return PREFIJO + "$" + ITERACIONES + "$"
                + b64.encodeToString(sal) + "$" + b64.encodeToString(hash);
    }

    /**
     * Comprueba una clave contra lo que hay guardado.
     * @param clave la clave que escribió la persona (puede ser nula)
     * @param almacenado el texto producido por {@link #derivar}
     * @return {@code true} solo si la clave deriva exactamente al mismo hash; cualquier dato mal formado da {@code
     *   false}
     */
    public static boolean verificar(String clave, String almacenado) {
        // 1. Sin clave o sin hash guardado no hay nada que comparar.
        if (clave == null || almacenado == null) {
            return false;
        }
        // 2. El formato debe ser exactamente prefijo$iteraciones$sal$hash; cualquier otra cosa se rechaza.
        String[] partes = almacenado.split("\\$");
        if (partes.length != 4 || !PREFIJO.equals(partes[0])) {
            return false;
        }
        // 3. Se recalcula el hash con la sal y las iteraciones guardadas (no las de ahora) y se compara en tiempo
        // constante, para que lo que tarda la comparación no revele en qué byte difieren.
        try {
            int iteraciones = Integer.parseInt(partes[1]);
            byte[] sal = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            byte[] calculado = pbkdf2(clave.toCharArray(), sal, iteraciones);
            return MessageDigest.isEqual(esperado, calculado);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Token de sesión: 256 bits de azar criptográfico en Base64 seguro
     * para URL. No lleva dentro ninguna información del usuario, de modo
     * que no hay nada que leer en él ni nada que verificar: vale si está
     * en la tabla de sesiones y no vale si no está.
     */
    public static String nuevoToken() {
        byte[] bytes = new byte[BYTES_TOKEN];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Hash del token para guardarlo. SHA-256 a secas, sin sal ni
     * iteraciones, y no es una incoherencia con el PBKDF2 de arriba: una
     * contraseña la elige una persona y se puede adivinar por fuerza
     * bruta, mientras que este token es azar puro de 256 bits. Estirarlo
     * no lo haría más difícil de adivinar y costaría en cada petición.
     *
     * Devuelve 64 caracteres hexadecimales, que es justo lo que la
     * columna token_hash declara como CHAR(64).
     */
    public static String hashToken(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en esta JVM", e);
        }
    }

    /**
     * Deriva el hash PBKDF2 de una clave con la sal y las iteraciones dadas.
     * @return {@code BITS_HASH / 8} bytes derivados
     * @throws IllegalStateException si la JVM no trae PBKDF2WithHmacSHA256
     */
    private static byte[] pbkdf2(char[] clave, byte[] sal, int iteraciones) {
        PBEKeySpec spec = new PBEKeySpec(clave, sal, iteraciones, BITS_HASH);
        try {
            return SecretKeyFactory.getInstance(ALGORITMO)
                    .generateSecret(spec)
                    .getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 no disponible en esta JVM", e);
        } finally {
            spec.clearPassword();
        }
    }
}
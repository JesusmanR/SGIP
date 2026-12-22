package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.util.Texto;

import java.net.Inet4Address;
import java.net.InetAddress;

/**
 * A quién se le cuentan los intentos de registro, a partir de la dirección de la petición.
 *
 * Una IPv4 se deja igual. Una IPv6 se reduce a su bloque {@code /64}: una sola conexión doméstica dispone de todas
 * las direcciones de su bloque, y contar cada una por separado sería no tener tope. El mismo valor se guarda en la
 * fila {@code REGISTRO_INTENTO} y se cuenta; la sesión y la fila del ingreso guardan la dirección completa.
 */
public final class OrigenDeRegistro {

    private static final String DESCONOCIDO = "(desconocido)";

    /** Largo de {@code auditoria_accesos.origen} y de {@code sesiones.origen}. */
    private static final int MAXIMO = 60;

    private static final int BYTES_DEL_BLOQUE = 8;

    private OrigenDeRegistro() {
        // Clase de utilidad: no se instancia
    }

    public static String de(String direccion) {
        if (direccion == null || direccion.isBlank()) {
            return DESCONOCIDO;
        }
        String texto = direccion.trim();
        if (texto.indexOf(':') < 0) {
            return Texto.recortar(texto, MAXIMO);
        }
        // La zona (fe80::1%eth0) nombra una interfaz de esta máquina, no a quien llama, y leerla puede fallar.
        int zona = texto.indexOf('%');
        try {
            // ofLiteral y no getByName: solo lee direcciones escritas con números, nunca consulta el DNS.
            InetAddress leida = InetAddress.ofLiteral(zona < 0 ? texto : texto.substring(0, zona));
            // Java entrega como IPv4 la que llega escrita «::ffff:203.0.113.7»: es la misma conexión.
            return leida instanceof Inet4Address ? leida.getHostAddress() : bloque(leida.getAddress());
        } catch (IllegalArgumentException e) {
            return Texto.recortar(texto, MAXIMO);
        }
    }

    /** Los primeros 64 bits, armados desde los bytes para que una misma red se escriba siempre igual. */
    private static String bloque(byte[] direccion) {
        StringBuilder bloque = new StringBuilder();
        for (int i = 0; i < BYTES_DEL_BLOQUE; i += 2) {
            int grupo = (direccion[i] & 0xff) << 8 | direccion[i + 1] & 0xff;
            bloque.append(Integer.toHexString(grupo)).append(':');
        }
        return bloque.append(":/64").toString();
    }
}

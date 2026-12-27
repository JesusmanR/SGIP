package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSetCacheRefreshEvaluator;
import com.nimbusds.jose.jwk.source.JWKSetSource;
import com.nimbusds.jose.jwk.source.JWKSetUnavailableException;
import com.nimbusds.jose.proc.SecurityContext;

import java.io.IOException;
import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Como máximo una descarga de llaves por intervalo, la pida quien la pida: un {@code kid} inventado no puede forzar
 * una llamada a Google por cada petición (ADR-0041).
 *
 * No se usa el {@code rateLimited} de Nimbus porque deja pasar dos descargas por ventana: con la caché vacía, un solo
 * {@code kid} inventado gastaba las dos.
 *
 * Dentro de la ventana devuelve las últimas llaves descargadas: el token queda sin llave que coincida y se rechaza
 * como cualquier token malo, sin un aviso en el registro por cada intento. Si la última descarga falló, lanza
 * {@code JWKSetUnavailableException}: la tolerancia a caídas de encima usa entonces las últimas llaves buenas y, si no
 * las hay, se avisa que no se pudieron leer.
 */
class UnaDescargaPorIntervalo implements JWKSetSource<SecurityContext> {

    private final JWKSetSource<SecurityContext> origen;
    private final long intervalo;
    private final LongSupplier reloj;
    /** Nulo mientras no se haya intentado ninguna descarga. */
    private Long ultimoIntento;
    /** Nulas si la última descarga falló. */
    private JWKSet ultimas;

    UnaDescargaPorIntervalo(JWKSetSource<SecurityContext> origen, Duration intervalo, LongSupplier reloj) {
        this.origen = origen;
        this.intervalo = intervalo.toMillis();
        this.reloj = reloj;
    }

    @Override
    public synchronized JWKSet getJWKSet(JWKSetCacheRefreshEvaluator evaluador, long ahora, SecurityContext contexto)
            throws KeySourceException {
        // El valor absoluto: si el reloj del servidor se atrasa, no se queda esperando a que alcance la hora anterior.
        // Un ingreso que esperó su turno trae una hora anterior a la del último intento y también cae dentro de la
        // ventana: funciona porque la espera del lock (15 s) es menor que la ventana (30 s). Un ingreso puede esperar dos
        // veces con la misma hora, así que al subir la espera, su doble no debe pasar de la ventana.
        if (ultimoIntento != null && Math.abs(ahora - ultimoIntento) < intervalo) {
            if (ultimas == null) {
                throw new JWKSetUnavailableException("la última descarga de las llaves falló hace poco");
            }
            return ultimas;
        }
        // Antes de descargar: un intento que falla también gasta la ventana.
        ultimoIntento = ahora;
        ultimas = null;
        ultimas = origen.getJWKSet(evaluador, ahora, contexto);
        return ultimas;
    }

    @Override
    public void close() throws IOException {
        origen.close();
    }
}

package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSetCacheRefreshEvaluator;
import com.nimbusds.jose.jwk.source.JWKSetSource;
import com.nimbusds.jose.jwk.source.JWKSetUnavailableException;
import com.nimbusds.jose.proc.SecurityContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
 * las hay, se avisa que no se pudieron leer. Como esa tolerancia oculta la caída a quien entra, cada descarga fallida
 * deja su aviso en el registro: a lo sumo uno por ventana.
 */
class UnaDescargaPorIntervalo implements JWKSetSource<SecurityContext> {

    private static final Logger LOG = LoggerFactory.getLogger(UnaDescargaPorIntervalo.class);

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
        // El reloj propio y no «ahora»: la caché toma esa hora antes de esperar su turno y llega atrasada.
        long instante = reloj.getAsLong();
        // Un transcurrido negativo es un reloj del servidor que se atrasó: se descarga en vez de esperar a que alcance.
        long transcurrido = ultimoIntento == null ? intervalo : instante - ultimoIntento;
        if (transcurrido >= 0 && transcurrido < intervalo) {
            if (ultimas == null) {
                throw new JWKSetUnavailableException("la última descarga de las llaves falló hace poco");
            }
            return ultimas;
        }
        // Antes de descargar: un intento que falla también gasta la ventana.
        ultimoIntento = instante;
        ultimas = null;
        try {
            ultimas = origen.getJWKSet(evaluador, ahora, contexto);
        } catch (KeySourceException | RuntimeException e) {
            LOG.warn("No se pudieron descargar las llaves de Google: {}", e.getMessage());
            throw e;
        }
        return ultimas;
    }

    @Override
    public void close() throws IOException {
        origen.close();
    }
}

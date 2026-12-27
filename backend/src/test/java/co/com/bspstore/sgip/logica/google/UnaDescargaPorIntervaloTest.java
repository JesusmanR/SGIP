package co.com.bspstore.sgip.logica.google;

import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSetCacheRefreshEvaluator;
import com.nimbusds.jose.jwk.source.JWKSetSource;
import com.nimbusds.jose.jwk.source.JWKSetUnavailableException;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** La ventana de 30 segundos entre descargas, con el reloj en la mano: sin esperas. */
class UnaDescargaPorIntervaloTest {

    private static final long INICIO = 1_000_000;

    private final JWKSet primeras = new JWKSet();
    private final JWKSet segundas = new JWKSet();

    @SuppressWarnings("unchecked")
    private final JWKSetSource<SecurityContext> google = mock(JWKSetSource.class);
    private final UnaDescargaPorIntervalo fuente = new UnaDescargaPorIntervalo(google, Duration.ofSeconds(30));

    @BeforeEach
    void dosJuegosDeLlaves() throws KeySourceException {
        when(google.getJWKSet(any(), anyLong(), any())).thenReturn(primeras, segundas);
    }

    private JWKSet pedir(long ahora) throws KeySourceException {
        return fuente.getJWKSet(JWKSetCacheRefreshEvaluator.forceRefresh(), ahora, null);
    }

    private void descargas(int veces) throws KeySourceException {
        verify(google, times(veces)).getJWKSet(any(), anyLong(), any());
    }

    @Test
    void dentroDeLaVentanaDevuelveLasYaDescargadas() throws Exception {
        assertSame(primeras, pedir(INICIO));
        assertSame(primeras, pedir(INICIO + 29_999));

        descargas(1);
    }

    /** Así entra una llave nueva de Google sin esperar a que venza la caché. */
    @Test
    void cumplidaLaVentanaVuelveADescargar() throws Exception {
        pedir(INICIO);

        assertSame(segundas, pedir(INICIO + 30_000));
        descargas(2);
    }

    @Test
    void unaDescargaFallidaTambienCuentaParaLaVentana() throws Exception {
        when(google.getJWKSet(any(), anyLong(), any()))
                .thenThrow(new KeySourceException("sin red")).thenReturn(segundas);

        assertThrows(KeySourceException.class, () -> pedir(INICIO));
        JWKSetUnavailableException aviso =
                assertThrows(JWKSetUnavailableException.class, () -> pedir(INICIO + 29_999));
        assertNotNull(aviso.getMessage(), "el registro tiene que decir por qué no se leyeron");
        descargas(1);

        assertSame(segundas, pedir(INICIO + 30_000));
    }

    /** Si el reloj del servidor se atrasa, no se queda sin descargar hasta que la hora alcance la anterior. */
    @Test
    void siElRelojSeAtrasaMasQueLaVentanaDescarga() throws Exception {
        pedir(INICIO);

        assertSame(segundas, pedir(INICIO - 3_600_000));
    }
}

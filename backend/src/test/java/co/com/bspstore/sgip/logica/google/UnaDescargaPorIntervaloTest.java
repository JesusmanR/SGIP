package co.com.bspstore.sgip.logica.google;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.JWKSetCacheRefreshEvaluator;
import com.nimbusds.jose.jwk.source.JWKSetSource;
import com.nimbusds.jose.jwk.source.JWKSetUnavailableException;
import com.nimbusds.jose.proc.SecurityContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** La ventana de 30 segundos entre descargas, con el reloj en la mano: sin esperas. */
class UnaDescargaPorIntervaloTest {

    private static final long INICIO = 10_000_000;

    private final JWKSet primeras = new JWKSet();
    private final JWKSet segundas = new JWKSet();
    private final AtomicLong reloj = new AtomicLong(INICIO);
    private final ListAppender<ILoggingEvent> registro = new ListAppender<>();

    @SuppressWarnings("unchecked")
    private final JWKSetSource<SecurityContext> google = mock(JWKSetSource.class);
    private final UnaDescargaPorIntervalo fuente =
            new UnaDescargaPorIntervalo(google, Duration.ofSeconds(30), reloj::get);

    @BeforeEach
    void dosJuegosDeLlaves() throws KeySourceException {
        when(google.getJWKSet(any(), anyLong(), any())).thenReturn(primeras, segundas);
        registro.start();
        ((Logger) LoggerFactory.getLogger(UnaDescargaPorIntervalo.class)).addAppender(registro);
    }

    @AfterEach
    void soltarElRegistro() {
        ((Logger) LoggerFactory.getLogger(UnaDescargaPorIntervalo.class)).detachAppender(registro);
    }

    /** Pide las llaves cuando el reloj marca {@code instante}, con la hora que trae la caché. */
    private JWKSet pedir(long instante, long horaDeLaCache) throws KeySourceException {
        reloj.set(instante);
        return fuente.getJWKSet(JWKSetCacheRefreshEvaluator.forceRefresh(), horaDeLaCache, null);
    }

    private JWKSet pedir(long instante) throws KeySourceException {
        return pedir(instante, instante);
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

    /** La hora de la caché se toma antes de esperar el turno: llega atrasada y no puede mover la ventana. */
    @Test
    void unaHoraAtrasadaDeLaCacheNoAbreOtraDescarga() throws Exception {
        pedir(INICIO, INICIO - 14_000);

        assertSame(primeras, pedir(INICIO + 20_000));
        assertSame(primeras, pedir(INICIO + 29_999, INICIO - 3_600_000));
        descargas(1);
    }

    @Test
    void unaHoraAdelantadaDeLaCacheTampoco() throws Exception {
        pedir(INICIO);

        assertSame(primeras, pedir(INICIO + 1, INICIO + 60_000));
        descargas(1);
    }

    @Test
    void unaDescargaFallidaTambienCuentaParaLaVentana() throws Exception {
        when(google.getJWKSet(any(), anyLong(), any()))
                .thenThrow(new KeySourceException("sin red")).thenReturn(segundas);

        assertThrows(KeySourceException.class, () -> pedir(INICIO));
        assertThrows(JWKSetUnavailableException.class, () -> pedir(INICIO + 29_999));
        descargas(1);

        assertSame(segundas, pedir(INICIO + 30_000));
    }

    /** Un aviso por descarga fallida, no por cada ingreso: la tolerancia a caídas la oculta a quien entra. */
    @Test
    void unaDescargaFallidaDejaUnSoloAvisoYSeRelanzaTalCual() throws Exception {
        KeySourceException fallo = new KeySourceException("sin red");
        when(google.getJWKSet(any(), anyLong(), any())).thenThrow(fallo);

        assertSame(fallo, assertThrows(KeySourceException.class, () -> pedir(INICIO)));
        assertThrows(JWKSetUnavailableException.class, () -> pedir(INICIO + 1));

        assertEquals(1, registro.list.size());
        assertEquals(Level.WARN, registro.list.getFirst().getLevel());
        assertTrue(registro.list.getFirst().getFormattedMessage().contains("sin red"));
    }

    /** Si el reloj del servidor se atrasa, no se queda sin descargar hasta que la hora alcance la anterior. */
    @Test
    void siElRelojSeAtrasaDescarga() throws Exception {
        pedir(INICIO);

        assertSame(segundas, pedir(INICIO - 3_600_000));
    }
}

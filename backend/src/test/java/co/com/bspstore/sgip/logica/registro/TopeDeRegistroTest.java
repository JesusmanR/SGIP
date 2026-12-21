package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.datos.RepositorioIntentosDeRegistro;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

/** El tope de intentos de registro: diez por hora y origen, contados después de anotar el propio. */
@ExtendWith(MockitoExtension.class)
class TopeDeRegistroTest {

    private static final String CORREO = "ana@tienda.co";
    private static final String ORIGEN = "203.0.113.7";

    // 03:30 UTC del 22 son las 22:30 del 21 en Bogotá: el día de la JVM de la CI y el de la aplicación difieren.
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-22T03:30:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime HACE_UNA_HORA = LocalDateTime.of(2026, 12, 21, 21, 30);

    @Mock AuditoriaAccesoRepositorio auditoria;
    @Mock RepositorioIntentosDeRegistro intentos;

    private TopeDeRegistro tope;

    @BeforeEach
    void preparar() {
        tope = new TopeDeRegistro(auditoria, intentos, RELOJ);
    }

    @Test
    void elDecimoIntentoPasa() {
        when(intentos.contarDesde(ORIGEN, HACE_UNA_HORA)).thenReturn(10);

        assertDoesNotThrow(() -> tope.exigir(CORREO, ORIGEN));
    }

    @Test
    void elUndecimoNoPasa() {
        when(intentos.contarDesde(ORIGEN, HACE_UNA_HORA)).thenReturn(11);

        LimiteDeRegistroException e = assertThrows(LimiteDeRegistroException.class,
                () -> tope.exigir(CORREO, ORIGEN));

        assertEquals("Hiciste muchos intentos de registro. Espera una hora y vuelve a intentarlo.", e.getMessage());
    }

    @Test
    void anotaElIntentoYDespuesCuentaConElMismoOrigen() {
        when(intentos.contarDesde(any(), any())).thenReturn(1);

        tope.exigir(CORREO, ORIGEN);

        ArgumentCaptor<AuditoriaAcceso> fila = ArgumentCaptor.forClass(AuditoriaAcceso.class);
        InOrder orden = inOrder(auditoria, intentos);
        orden.verify(auditoria).save(fila.capture());
        orden.verify(intentos).contarDesde(ORIGEN, HACE_UNA_HORA);
        assertEquals("REGISTRO_INTENTO", fila.getValue().getMotivo());
        assertFalse(fila.getValue().isExitoso());
        assertEquals(CORREO, fila.getValue().getCorreo());
        assertEquals(ORIGEN, fila.getValue().getOrigen());
        assertNull(ReflectionTestUtils.getField(fila.getValue(), "usuario"));
    }

    /** En una transacción, la fila quedaría sin confirmar y una ráfaga simultánea no vería la de los demás. */
    @Test
    void noEsTransaccional() throws NoSuchMethodException {
        assertNull(TopeDeRegistro.class.getAnnotation(Transactional.class));
        assertNull(TopeDeRegistro.class.getMethod("exigir", String.class, String.class)
                .getAnnotation(Transactional.class));
    }
}

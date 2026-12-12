package co.com.bspstore.sgip.datos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * La guarda de {@link RepositorioCostos#registrarCambio}: lee sin bloqueo los periodos a
 * cerrar y eso solo es correcto dentro de la edición, en una transacción READ COMMITTED que
 * ya bloqueó la fila del producto. Fuera de una transacción, o en otra con otro aislamiento,
 * se niega antes de tocar la base.
 *
 * El cliente de JDBC se simula: si la guarda desaparece o se mueve después de la primera
 * sentencia, estas pruebas fallan al ver que alguien tocó el cliente.
 */
class RepositorioCostosTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 7);

    private final JdbcClient jdbc = mock(JdbcClient.class, RETURNS_DEEP_STUBS);
    private final RepositorioCostos costos = new RepositorioCostos(jdbc);

    @AfterEach
    void sinTransaccion() {
        TransactionSynchronizationManager.setCurrentTransactionIsolationLevel(null);
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void fueraDeUnaTransaccionNoLlegaALaBase() {
        assertThrows(IllegalStateException.class,
                () -> costos.registrarCambio(3, 11, new BigDecimal("1200.00"), HOY));
        verifyNoInteractions(jdbc);
    }

    @Test
    void enUnaTransaccionQueNoEsReadCommittedNoLlegaALaBase() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        for (Integer aislamiento : java.util.Arrays.asList(null,
                TransactionDefinition.ISOLATION_REPEATABLE_READ)) {
            TransactionSynchronizationManager.setCurrentTransactionIsolationLevel(aislamiento);
            assertThrows(IllegalStateException.class,
                    () -> costos.registrarCambio(3, 11, new BigDecimal("1200.00"), HOY));
        }
        verifyNoInteractions(jdbc);
    }

    @Test
    void enReadCommittedEscribe() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.setCurrentTransactionIsolationLevel(
                TransactionDefinition.ISOLATION_READ_COMMITTED);

        costos.registrarCambio(3, 11, new BigDecimal("1200.00"), HOY);

        verify(jdbc, atLeastOnce()).sql(anyString());
    }
}

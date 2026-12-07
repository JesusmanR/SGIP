package co.com.bspstore.sgip.util;

import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Exige que la transacción en curso sea READ COMMITTED.
 *
 * La edición de un producto ({@code ServicioProducto.actualizar}) pone en fila a quienes
 * escriben el mismo producto bloqueando su fila ({@code bloquearProducto}) y, después,
 * lee sin bloqueo sus reglas de precio y su periodo de costo vigentes. Eso es correcto
 * solo en READ COMMITTED, donde cada sentencia ve lo último confirmado: en REPEATABLE READ
 * la lectura vería la foto de cuando empezó la transacción, de antes de esperar, y
 * escribiría sobre ella (una regla duplicada, o «no cambió nada» cuando sí cambió).
 *
 * Un {@code @Transactional} interior que se une a una transacción ya abierta no puede
 * cambiarle el aislamiento; por eso se comprueba en vez de suponerlo. Sin transacción
 * (las pruebas unitarias) no hay nada que comprobar.
 */
public final class LecturaConfirmada {

    private LecturaConfirmada() {
        // Clase de utilidad: no se instancia
    }

    public static void exigir(String operacion) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        Integer aislamiento = TransactionSynchronizationManager.getCurrentTransactionIsolationLevel();
        if (aislamiento == null || aislamiento != TransactionDefinition.ISOLATION_READ_COMMITTED) {
            throw new IllegalStateException(operacion + " debe ir en una transacción READ COMMITTED"
                    + " (la abre ServicioProducto.actualizar); esta tiene el aislamiento "
                    + (aislamiento == null ? "por omisión del motor" : aislamiento) + ".");
        }
    }
}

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
 * cambiarle el aislamiento; por eso se comprueba en vez de suponerlo.
 *
 * {@link #exigir} deja pasar a quien no está en ninguna transacción: un servicio
 * {@code @Transactional} que se llama sin proxy, como en las pruebas unitarias, no tiene
 * nada que comprobar. {@link #exigirEnTransaccion} es para el repositorio, que no abre la
 * suya: sin transacción cada sentencia iría por su lado y el bloqueo del producto no
 * duraría ni hasta la siguiente.
 */
public final class LecturaConfirmada {

    private LecturaConfirmada() {
        // Clase de utilidad: no se instancia
    }

    /**
     * Comprueba el aislamiento solo si ya hay una transacción abierta; si no la hay, no hace nada.
     * @param operacion nombre de la operación, para que el mensaje de error diga quién lo exigió
     * @throws IllegalStateException si hay transacción y no es READ COMMITTED
     */
    public static void exigir(String operacion) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            exigirAislamiento(operacion);
        }
    }

    /**
     * Como {@link #exigir}, pero además falla si no hay ninguna transacción abierta (es lo que necesita el
     * repositorio).
     * @param operacion nombre de la operación, para el mensaje de error
     * @throws IllegalStateException si no hay transacción o su aislamiento no es READ COMMITTED
     */
    public static void exigirEnTransaccion(String operacion) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(operacion + " debe ir dentro de una transacción READ COMMITTED"
                    + " (la abre ServicioProducto.actualizar), y no hay ninguna abierta.");
        }
        exigirAislamiento(operacion);
    }

    /**
     * Lee el nivel de aislamiento de la transacción actual y lanza si no es READ COMMITTED (o si es el del motor
     * por omisión).
     */
    private static void exigirAislamiento(String operacion) {
        Integer aislamiento = TransactionSynchronizationManager.getCurrentTransactionIsolationLevel();
        if (aislamiento == null || aislamiento != TransactionDefinition.ISOLATION_READ_COMMITTED) {
            throw new IllegalStateException(operacion + " debe ir en una transacción READ COMMITTED"
                    + " (la abre ServicioProducto.actualizar); esta tiene el aislamiento "
                    + (aislamiento == null ? "por omisión del motor" : aislamiento) + ".");
        }
    }
}

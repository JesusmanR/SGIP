package co.com.bspstore.sgip.logica;

import java.time.LocalDateTime;

/**
 * La fila de `cargas_precios`, sin las filas de detalle.
 *
 * Existe aparte del {@code ResumenCarga} que ve la pantalla porque son
 * dos consultas distintas: la cabecera sale de una tabla y la muestra de
 * otra, y juntarlas en una sola sentencia obligaría a repetir la
 * cabecera en cada fila de detalle para después descartarla.
 *
 * La lee {@code RepositorioImportacion} y la usa {@code ServicioImportacion} para armar el resumen de la carga.
 *
 * @param cargaId         identificador de la carga
 * @param proveedorId     proveedor de la lista
 * @param proveedor       nombre del proveedor
 * @param nombreArchivo   archivo tal como se subió
 * @param estado          estado de la carga (validada, aplicada, rechazada...)
 * @param fecha           cuándo se subió
 * @param fechaAplicacion cuándo se aplicó; nula si no se ha aplicado
 * @param leidos          filas leídas del archivo
 * @param aceptados       filas que pasaron la validación
 * @param rechazados      filas rechazadas, con su causa en el detalle
 */
public record CabeceraCarga(
        Long cargaId,
        Integer proveedorId,
        String proveedor,
        String nombreArchivo,
        String estado,
        LocalDateTime fecha,
        LocalDateTime fechaAplicacion,
        int leidos,
        int aceptados,
        int rechazados
) {}

package co.com.bspstore.sgip.logica;

import java.math.BigDecimal;

/**
 * Lo que una regla dice sobre el precio: un factor o una cifra, nunca los dos
 * (`ck_reglas_margen_factor_o_precio`). Es lo que hay que comparar para saber
 * si un cambio de precio cambió algo.
 *
 * La lee {@code RepositorioPrecios} y {@code ServicioPrecios} la compara antes de guardar un cambio.
 *
 * @param factor      factor de margen o recargo; nulo si la regla es de precio fijo
 * @param precioFijo   precio fijo; nulo si la regla es por factor
 * @param formaCalculo cómo se aplica el factor (margen sobre el precio o recargo sobre el costo)
 */
public record ReglaDePrecio(BigDecimal factor, BigDecimal precioFijo, String formaCalculo) {}

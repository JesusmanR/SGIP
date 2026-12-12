package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.DevolucionRegistrada;

/**
 * Una devolución y si ya existía: un reintento con la misma clave de idempotencia devuelve la devolución
 * registrada (200) en lugar de crear otra (201).
 *
 * Lo arma {@code RegistradorDeDevolucion} y {@code DevolucionesControlador} lo traduce a 200 o 201.
 *
 * @param devolucion la devolución registrada
 * @param yaExistia  verdadero si es un reintento con la misma clave de idempotencia
 */
public record ResultadoDeDevolucion(DevolucionRegistrada devolucion, boolean yaExistia) {
}

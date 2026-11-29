package co.com.bspstore.sgip.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * La cotización que una venta convierte (RF-37, diseño §5.5). Nunca lleva precios: el servidor los toma de las
 * líneas congeladas de la cotización o de la vista de precios de hoy.
 *
 * {@code preciosCongelados} dice con qué precios armó la caja el total que el cajero vio: {@code true} es el
 * triple congelado de la cotización vigente, {@code false} es el precio de hoy. Es lo que el cliente cree, no lo que
 * el servidor decide: una cotización vencida nunca cobra con precios congelados, venga lo que venga aquí.
 */
public record CotizacionEnVenta(

        @NotNull(message = "La cotización de la venta necesita su identificador")
        @Positive(message = "La cotización no es válida")
        Long id,

        @NotNull(message = "Falta indicar si la venta usa los precios de la cotización")
        Boolean preciosCongelados
) {
}

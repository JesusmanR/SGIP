package co.com.bspstore.sgip.api.dto;

import java.util.List;

/**
 * Una página de productos del catálogo público. {@code total} cuenta los productos que cumplen los filtros, sin
 * importar la página; {@code tamano} es siempre 24 y el cliente no lo elige.
 */
public record PaginaDeVitrina(List<ProductoDeVitrina> elementos, long total, int pagina, int tamano) {}

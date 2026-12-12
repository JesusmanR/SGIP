package co.com.bspstore.sgip.api.dto;

import java.util.List;

/**
 * Una página del catálogo (RF-16). {@code pagina} empieza en 0; {@code tamano} es el que se aplicó (el pedido,
 * que nunca pasa de 100: uno mayor es un 400, no se recorta); {@code total} cuenta todos los productos que cumplen
 * los filtros, no solo los de la página. Cada elemento es el producto completo para el administrador y la forma de
 * venta, sin costo ni proveedor, para cualquier otro rol.
 */
public record PaginaDeProductos(List<VistaDeProducto> elementos, int pagina, int tamano, long total) {}

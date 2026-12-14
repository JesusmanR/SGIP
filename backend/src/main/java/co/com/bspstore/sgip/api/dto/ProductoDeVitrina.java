package co.com.bspstore.sgip.api.dto;

import java.math.BigDecimal;

/**
 * Un producto en el catálogo público. Lista blanca: nada de costo, proveedor, existencia, SKU, código ni código
 * de barras, y de los identificadores internos solo el del producto, que sirve para pedir su imagen.
 *
 * {@code precio} es el total de contado con IVA, y es {@code null} cuando no hay regla de margen o cuando la
 * tributación de la empresa está sin configurar (ese total podría no traer el IVA y mostraría menos que el
 * mostrador). {@code disponible} es «hay existencia», no la cantidad. {@code tieneImagen} dice lo mismo que la
 * ruta de la imagen: que hay una miniatura guardada.
 */
public record ProductoDeVitrina(Integer productoId, String nombre, String presentacion, String categoria,
                                BigDecimal precio, boolean disponible, boolean tieneImagen) {}

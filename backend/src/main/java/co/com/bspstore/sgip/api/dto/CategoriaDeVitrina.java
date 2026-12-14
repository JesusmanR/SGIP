package co.com.bspstore.sgip.api.dto;

/** Una categoría del catálogo público: solo se muestran las que tienen al menos un producto activo. */
public record CategoriaDeVitrina(Integer categoriaId, String nombre) {}

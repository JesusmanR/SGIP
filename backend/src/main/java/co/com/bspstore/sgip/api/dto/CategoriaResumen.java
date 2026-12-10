package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Categoria;

/**
 * No expone empresa_id. El cliente no necesita saber a qué empresa
 * pertenece lo que pidió —sale de su propia sesión— y publicarlo solo
 * invita a que alguien intente enviarlo de vuelta.
 */
public record CategoriaResumen(Integer id, String nombre, String descripcion) {

    /** Copia al DTO los datos de una categoría de la base, sin exponer la entidad. */
    public static CategoriaResumen de(Categoria c) {
        return new CategoriaResumen(c.getId(), c.getNombre(), c.getDescripcion());
    }
}

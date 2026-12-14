package co.com.bspstore.sgip.api.dto;

import java.util.List;

/**
 * La cabecera del catálogo público: el nombre del negocio, si tiene logo (que se pide aparte) y las categorías
 * con productos. Se arma campo por campo: nada de la empresa sale de aquí salvo lo que está escrito.
 */
public record Vitrina(String negocio, boolean tieneLogo, List<CategoriaDeVitrina> categorias) {}

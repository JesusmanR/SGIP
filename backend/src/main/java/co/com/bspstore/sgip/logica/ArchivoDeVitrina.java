package co.com.bspstore.sgip.logica;

/** Los bytes de una imagen del catálogo público (una miniatura o el logo) y el tipo con que se sirven. */
public record ArchivoDeVitrina(byte[] bytes, String tipo) {}

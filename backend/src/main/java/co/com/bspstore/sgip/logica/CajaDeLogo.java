package co.com.bspstore.sgip.logica;

/**
 * El tamaño con que se dibuja un logo dentro de una caja máxima, en puntos de PDF.
 *
 * Una sola regla para el recibo y la cotización («contain»): el logo se escala, hacia arriba o hacia abajo,
 * hasta tocar el ancho o el alto de la caja, sin deformarse ni recortarse. Es una cuenta pura para probarla
 * aparte de PDFBox.
 */
public record CajaDeLogo(float ancho, float alto) {

    private static final float PUNTOS_POR_MILIMETRO = 72f / 25.4f;

    /** Milímetros a puntos de PDF (1 pt = 1/72 pulgada). */
    public static float mm(float milimetros) {
        return milimetros * PUNTOS_POR_MILIMETRO;
    }

    /**
     * Encaja una imagen de {@code anchoPx} x {@code altoPx} en una caja de {@code anchoMax} x {@code altoMax}
     * puntos conservando su proporción.
     *
     * @throws IllegalArgumentException si algún lado de la imagen o de la caja no es positivo
     */
    public static CajaDeLogo encajar(int anchoPx, int altoPx, float anchoMax, float altoMax) {
        if (anchoPx <= 0 || altoPx <= 0) {
            throw new IllegalArgumentException("La imagen debe medir más de 0 px por lado: " + anchoPx + "x" + altoPx);
        }
        if (anchoMax <= 0 || altoMax <= 0) {
            throw new IllegalArgumentException("La caja debe medir más de 0 por lado: " + anchoMax + "x" + altoMax);
        }
        float factor = Math.min(anchoMax / anchoPx, altoMax / altoPx);
        return new CajaDeLogo(anchoPx * factor, altoPx * factor);
    }
}

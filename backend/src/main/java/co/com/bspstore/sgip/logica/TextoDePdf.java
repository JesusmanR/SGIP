package co.com.bspstore.sgip.logica;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lo que comparten los PDF del sistema (el recibo de 80 mm y la cotización carta, ADR-0035): la fuente, la limpieza
 * del texto que teclea el usuario, el ajuste de renglones y el formato de los pesos.
 *
 * <h2>La fuente</h2>
 *
 * Liberation Sans Regular, que el propio jar de PDFBox trae ({@value #FUENTE}), incrustada en cada documento y
 * subconjunta: no se descarga nada, no se instala nada y no se usa el mapeador de fuentes de PDFBox, que recorre las
 * fuentes del sistema y escribe una caché en la carpeta personal. Cada documento carga la suya (un
 * {@code PDType0Font} guarda mapas que se llenan al usarlo y PDFBox no es seguro entre hilos).
 *
 * <b>Todo texto que se dibuja pasa por {@link #limpiar}.</b> PDFBox lanza una excepción con cualquier carácter que
 * la fuente no tenga, y los nombres y las observaciones los teclea el usuario: un emoji, un alfabeto no latino o un
 * espacio de ancho especial no puede tumbar el documento, así que lo que la fuente no tiene sale como «?».
 */
final class TextoDePdf {

    /** La fuente que trae el jar de pdfbox 3.0.x. */
    static final String FUENTE = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

    private TextoDePdf() {
    }

    /** Carga e incrusta en el documento la fuente que viene dentro del jar de PDFBox (no se descarga nada). */
    static PDFont cargarFuente(PDDocument documento) throws IOException {
        try (InputStream flujo = PDDocument.class.getResourceAsStream(FUENTE)) {
            if (flujo == null) {
                throw new IllegalStateException("El jar de PDFBox no trae la fuente " + FUENTE);
            }
            return PDType0Font.load(documento, flujo, true);
        }
    }

    /** Pesos colombianos con punto de miles; los centavos solo si los hay. */
    static String pesos(BigDecimal valor) {
        if (valor == null) {
            return "";
        }
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.ROOT);
        simbolos.setGroupingSeparator('.');
        simbolos.setDecimalSeparator(',');
        boolean entero = valor.stripTrailingZeros().scale() <= 0;
        return new DecimalFormat(entero ? "$#,##0" : "$#,##0.00", simbolos).format(valor);
    }

    /**
     * El texto tal como la fuente puede escribirlo: los espacios raros y los controles (tabulación, salto de
     * línea) pasan a un espacio, y cada carácter que la fuente no tiene (un emoji, un alfabeto no latino) pasa a
     * «?». Nunca lanza por el contenido.
     */
    static String limpiar(String texto, PDFont fuente) {
        if (texto == null) {
            return "";
        }
        String compuesto = Normalizer.normalize(texto, Normalizer.Form.NFC);
        StringBuilder limpio = new StringBuilder(compuesto.length());
        compuesto.codePoints().forEach(punto -> {
            if (Character.isSpaceChar(punto) || Character.isWhitespace(punto) || Character.isISOControl(punto)) {
                limpio.append(' ');
                return;
            }
            String letra = new String(Character.toChars(punto));
            try {
                fuente.encode(letra);
                limpio.append(letra);
            } catch (IOException | IllegalArgumentException noSePuedeEscribir) {
                limpio.append('?');
            }
        });
        return limpio.toString().strip();
    }

    /** El ancho en puntos que ocupa el texto con esa fuente y tamaño. */
    static float ancho(String texto, PDFont fuente, float tamano) {
        try {
            return fuente.getStringWidth(texto) / 1000f * tamano;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Parte el texto en renglones que caben en {@code maximo} puntos; una palabra más ancha se corta. */
    static List<String> renglones(String texto, PDFont fuente, float tamano, float maximo) {
        List<String> renglones = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        for (String palabra : texto.split(" ")) {
            if (palabra.isEmpty()) {
                continue;
            }
            String candidato = actual.isEmpty() ? palabra : actual + " " + palabra;
            if (ancho(candidato, fuente, tamano) <= maximo) {
                actual = new StringBuilder(candidato);
                continue;
            }
            if (!actual.isEmpty()) {
                renglones.add(actual.toString());
                actual = new StringBuilder();
            }
            // una palabra sola que no cabe se corta por letras
            StringBuilder trozo = new StringBuilder();
            for (int i = 0; i < palabra.length(); i++) {
                char letra = palabra.charAt(i);
                if (!trozo.isEmpty() && ancho(trozo.toString() + letra, fuente, tamano) > maximo) {
                    renglones.add(trozo.toString());
                    trozo = new StringBuilder();
                }
                trozo.append(letra);
            }
            actual = trozo;
        }
        if (!actual.isEmpty() || renglones.isEmpty()) {
            renglones.add(actual.toString());
        }
        return renglones;
    }
}

package co.com.bspstore.sgip.logica;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lee listas de precios en hoja de cálculo: .xlsx y .csv (RF-24).
 *
 * Apache POI solo se importa en las clases que leen y escriben hojas de
 * cálculo: esta, que lee, y {@link GeneradorPlantillaPrecios}, que escribe la
 * plantilla de precios. Esa acotación es la razón de ser de
 * {@link LectorListaPrecios} (ADR-0007): el resto del backend no sabe qué
 * biblioteca hay detrás de una hoja.
 *
 * ## Cómo encuentra las columnas
 *
 * El RF-25 —configurar por proveedor la correspondencia entre columnas
 * de origen y campos del sistema— es de la versión 1.1, de modo que
 * aquí el encabezado se reconoce por su texto, entre un puñado de
 * nombres habituales. No es adivinar: es la lista explícita de abajo, y
 * un encabezado que no cae en ella detiene la carga con su causa en vez
 * de leer la columna equivocada. Cuando exista `mapeos_proveedor` en uso,
 * esa tabla manda y esto queda como respaldo.
 *
 * El cotejo ignora mayúsculas, tildes y espacios de sobra, porque las
 * tres cosas cambian entre archivos del mismo proveedor sin que nadie lo
 * decida.
 */
@Component
public class LectorHojaDeCalculo implements LectorListaPrecios {

    /** Nombres de encabezado admitidos para cada campo. */
    private static final List<String> REFERENCIA =
            List.of("codigo", "referencia", "sku", "ref", "codigo producto", "item");
    private static final List<String> COSTO =
            List.of("costo", "precio", "valor", "costo unitario", "precio unitario",
                    "costo neto", "precio neto");
    private static final List<String> DESCRIPCION =
            List.of("descripcion", "nombre", "detalle", "producto");

    /**
     * Cuántas filas se miran buscando el encabezado.
     *
     * Las hojas de proveedor suelen traer el logotipo y un par de líneas
     * de texto antes de la tabla. Diez es holgado y acota el daño de un
     * archivo que no tiene encabezado en ninguna parte.
     */
    private static final int FILAS_PARA_BUSCAR_ENCABEZADO = 10;

    private final DataFormatter formateador = new DataFormatter(Locale.of("es", "CO"));

    /** Entiende los archivos por su extensión: {@code .xlsx} y {@code .csv}. */
    @Override
    public boolean entiende(String nombreArchivo) {
        String n = nombreArchivo == null ? "" : nombreArchivo.toLowerCase(Locale.ROOT);
        return n.endsWith(".xlsx") || n.endsWith(".csv");
    }

    /**
     * Lee el archivo según su extensión y devuelve sus filas de datos (referencia, descripción y costo tal como están escritos).
     *
     * @throws ArchivoInvalidoException si no es un .xlsx o .csv, no se puede abrir, no tiene encabezado o pasa del tope de filas
     */
    @Override
    public List<FilaLeida> leer(InputStream entrada, String nombreArchivo, int maximoFilas)
            throws IOException {
        // 1. Se rechaza lo que no sea .xlsx o .csv.
        // 2. Cada formato tiene su lector, y los dos devuelven el mismo tipo de fila.
        if (!entiende(nombreArchivo)) {
            throw new ArchivoInvalidoException(
                    "Solo se admiten archivos .xlsx y .csv, y llegó «" + nombreArchivo + "».");
        }
        return nombreArchivo.toLowerCase(Locale.ROOT).endsWith(".csv")
                ? leerSeparadoPorComas(entrada, maximoFilas)
                : leerLibro(entrada, maximoFilas);
    }


    // ---------------------------------------------------------------- .xlsx

    /** Lee un libro de Excel (.xlsx): busca el encabezado en las primeras filas y lee las filas de datos de la primera hoja. */
    private List<FilaLeida> leerLibro(InputStream entrada, int maximoFilas) throws IOException {
        // Abrir va aparte del resto a propósito. Ante algo que no es un
        // libro, POI lanza IOException o una de sus excepciones no
        // comprobadas según por dónde se dé cuenta, y las dos significan
        // lo mismo para quien subió el archivo. Fuera de esta llamada un
        // IOException sí es un fallo de lectura de verdad y debe subir
        // como tal.
        Workbook libro;
        try {
            libro = WorkbookFactory.create(entrada);
        } catch (IOException | RuntimeException e) {
            throw new ArchivoInvalidoException(
                    "El archivo no se pudo abrir como hoja de cálculo. "
                            + "¿Está completo y es realmente un .xlsx?");
        }
        try (libro) {
            if (libro.getNumberOfSheets() == 0) {
                throw new ArchivoInvalidoException("El archivo no tiene ninguna hoja.");
            }
            // 1. Se usa la primera hoja y se busca el encabezado (referencia y costo, y opcionalmente descripción)
            //    entre las primeras filas: las hojas de proveedor suelen traer un logotipo o texto antes de la tabla.
            Sheet hoja = libro.getSheetAt(0);

            int filaEncabezado = -1;
            Columnas columnas = null;
            int tope = Math.min(hoja.getLastRowNum(), FILAS_PARA_BUSCAR_ENCABEZADO - 1);
            for (int i = hoja.getFirstRowNum(); i <= tope; i++) {
                Row fila = hoja.getRow(i);
                if (fila == null) {
                    continue;
                }
                List<String> textos = new ArrayList<>();
                for (int c = 0; c < fila.getLastCellNum(); c++) {
                    textos.add(textoDe(fila.getCell(c)));
                }
                Columnas halladas = Columnas.desde(textos);
                if (halladas != null) {
                    filaEncabezado = i;
                    columnas = halladas;
                    break;
                }
            }
            if (columnas == null) {
                throw new ArchivoInvalidoException(encabezadoNoEncontrado());
            }

            // 2. Debajo del encabezado, cada fila con algo de contenido se convierte en una FilaLeida con su número real en la hoja.
            List<FilaLeida> filas = new ArrayList<>();
            for (int i = filaEncabezado + 1; i <= hoja.getLastRowNum(); i++) {
                Row fila = hoja.getRow(i);
                if (fila == null) {
                    continue;
                }
                String referencia = textoDe(fila.getCell(columnas.referencia()));
                String costo = textoDe(fila.getCell(columnas.costo()));
                String descripcion = columnas.descripcion() < 0
                        ? null : textoDe(fila.getCell(columnas.descripcion()));
                // Una fila del todo vacía no es un rechazo: es el relleno
                // que deja una hoja al borrar contenido sin borrar filas.
                if (referencia.isBlank() && costo.isBlank()) {
                    continue;
                }
                exigirTope(filas.size(), maximoFilas);
                filas.add(new FilaLeida(i + 1, referencia, vacioANulo(descripcion), costo));
            }
            return filas;
        } catch (ArchivoInvalidoException e) {
            throw e;
        } catch (RuntimeException e) {
            // Ya abierto, POI sigue pudiendo reventar al recorrer una
            // hoja con partes corruptas. Para quien subió el archivo es
            // lo mismo: el archivo no sirve.
            throw new ArchivoInvalidoException(
                    "El archivo se abrió pero no se pudo recorrer entero. "
                            + "Vuelve a exportarlo desde la hoja de cálculo.");
        }
    }


    // ---------------------------------------------------------------- .csv

    /** Lee un CSV: decide el separador con la primera línea, busca el encabezado y lee las filas de datos. */
    private List<FilaLeida> leerSeparadoPorComas(InputStream entrada, int maximoFilas)
            throws IOException {
        List<FilaLeida> filas = new ArrayList<>();
        Columnas columnas = null;
        int numero = 0;
        char separador = 0;

        try (BufferedReader lector = new BufferedReader(
                new InputStreamReader(entrada, StandardCharsets.UTF_8))) {
            String linea;
            while ((linea = lector.readLine()) != null) {
                numero++;
                // 1. Se limpia la marca de orden de bytes de la primera línea.
                if (numero == 1) {
                    // El indicador de orden de bytes que escribe Excel al
                    // guardar como CSV se pega al primer encabezado y lo
                    // haría irreconocible.
                    linea = linea.replace("﻿", "");
                }
                // 2. El separador (coma o punto y coma) se decide una sola vez, con la primera línea con contenido.
                if (separador == 0 && !linea.isBlank()) {
                    separador = separadorDe(linea);
                }
                // 3. Se parte la línea en celdas respetando las comillas.
                List<String> celdas = partir(linea, separador == 0 ? ',' : separador);
                if (columnas == null) {
                    if (numero > FILAS_PARA_BUSCAR_ENCABEZADO) {
                        throw new ArchivoInvalidoException(encabezadoNoEncontrado());
                    }
                    // 4. Mientras no se halle el encabezado (en las primeras filas), cada línea se prueba como tal.
                    columnas = Columnas.desde(celdas);
                    continue;
                }
                // 5. Ya con el encabezado, cada línea con algo de contenido es una fila de datos.
                String referencia = enPosicion(celdas, columnas.referencia());
                String costo = enPosicion(celdas, columnas.costo());
                String descripcion = enPosicion(celdas, columnas.descripcion());
                if (referencia.isBlank() && costo.isBlank()) {
                    continue;
                }
                exigirTope(filas.size(), maximoFilas);
                filas.add(new FilaLeida(numero, referencia, vacioANulo(descripcion), costo));
            }
        }
        if (columnas == null) {
            throw new ArchivoInvalidoException(encabezadoNoEncontrado());
        }
        return filas;
    }

    /**
     * Con qué carácter está separado este archivo.
     *
     * No se puede dar por hecho que sea la coma. Un Excel configurado en
     * español guarda el CSV con punto y coma, porque la coma es el
     * separador decimal: en esos archivos el costo viene como «1.850,00».
     * Partir por los dos caracteres a la vez —que es lo que hacía la
     * primera versión de esto— rompía ese costo en dos celdas y corría
     * todas las columnas de ahí en adelante, de modo que el costo se
     * leía de donde no era.
     *
     * Se decide una sola vez, con la primera línea con contenido, y se
     * respeta en todo el archivo: mezclar separadores dentro de un mismo
     * archivo no es algo que produzca ninguna hoja de cálculo.
     */
    private static char separadorDe(String linea) {
        int comas = 0;
        int puntoYComas = 0;
        boolean entreComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c == '"') {
                entreComillas = !entreComillas;
            } else if (!entreComillas && c == ',') {
                comas++;
            } else if (!entreComillas && c == ';') {
                puntoYComas++;
            }
        }
        return puntoYComas > comas ? ';' : ',';
    }

    /**
     * Parte una línea por su separador respetando las comillas dobles.
     *
     * Una descripción con coma dentro —«Tornillo 1/4", galvanizado»— es
     * lo corriente en una lista de ferretería, y partir a secas la
     * rompería en dos celdas y correría todas las demás, de modo que el
     * costo se leería de la columna equivocada. Dos comillas seguidas
     * dentro de un campo entrecomillado son una comilla literal, que es
     * como lo escribe cualquier hoja de cálculo.
     */
    private static List<String> partir(String linea, char separador) {
        List<String> celdas = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean entreComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (entreComillas) {
                if (c == '"') {
                    if (i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
                        actual.append('"');
                        i++;
                    } else {
                        entreComillas = false;
                    }
                } else {
                    actual.append(c);
                }
            } else if (c == '"') {
                entreComillas = true;
            } else if (c == separador) {
                celdas.add(actual.toString().trim());
                actual.setLength(0);
            } else {
                actual.append(c);
            }
        }
        celdas.add(actual.toString().trim());
        return celdas;
    }


    // ---------------------------------------------------------------- comunes

    /** Falla si ya se leyeron tantas filas como admite el tope. */
    private void exigirTope(int yaLeidas, int maximoFilas) {
        if (yaLeidas >= maximoFilas) {
            throw new ArchivoInvalidoException(
                    "El archivo supera las " + maximoFilas + " filas admitidas. "
                            + "Divídelo en varias listas.");
        }
    }

    /** El texto de una celda tal como se ve en la hoja (números y fechas con su formato), sin espacios al borde; vacío si no hay celda. */
    private String textoDe(Cell celda) {
        return celda == null ? "" : formateador.formatCellValue(celda).trim();
    }

    /** La celda en esa posición, o vacío si la posición no existe (columna opcional o línea corta). */
    private static String enPosicion(List<String> celdas, int indice) {
        return indice >= 0 && indice < celdas.size() ? celdas.get(indice) : "";
    }

    /** El texto, o nulo si está vacío. */
    private static String vacioANulo(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    /** El mensaje que dice qué columnas hacen falta y en cuántas filas se buscaron. */
    private static String encabezadoNoEncontrado() {
        return "No se encontró el encabezado. Hacen falta una columna de referencia ("
                + String.join(", ", REFERENCIA) + ") y una de costo ("
                + String.join(", ", COSTO) + "), en alguna de las primeras "
                + FILAS_PARA_BUSCAR_ENCABEZADO + " filas.";
    }

    /** En qué posición quedó cada campo dentro del encabezado. */
    private record Columnas(int referencia, int costo, int descripcion) {

        /** Null cuando esa fila no es un encabezado utilizable. */
        static Columnas desde(List<String> textos) {
            int ref = -1;
            int cos = -1;
            int des = -1;
            for (int i = 0; i < textos.size(); i++) {
                String t = normalizar(textos.get(i));
                if (ref < 0 && REFERENCIA.contains(t)) {
                    ref = i;
                } else if (cos < 0 && COSTO.contains(t)) {
                    cos = i;
                } else if (des < 0 && DESCRIPCION.contains(t)) {
                    des = i;
                }
            }
            return (ref >= 0 && cos >= 0) ? new Columnas(ref, cos, des) : null;
        }

        /** El título de columna en minúsculas, sin tildes ni espacios repetidos, para compararlo con los nombres admitidos. */
        private static String normalizar(String s) {
            if (s == null) {
                return "";
            }
            String t = s.trim().toLowerCase(Locale.ROOT);
            t = t.replace('á', 'a').replace('é', 'e').replace('í', 'i')
                 .replace('ó', 'o').replace('ú', 'u').replace('ñ', 'n');
            return t.replaceAll("\\s+", " ");
        }
    }
}

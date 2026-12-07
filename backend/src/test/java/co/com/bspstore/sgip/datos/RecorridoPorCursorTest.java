package co.com.bspstore.sgip.datos;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Los cuatro Excel de los informes se escriben fila a fila, con un cursor del conector de MySQL
 * ({@code withFetchSize(Integer.MIN_VALUE)}): sin él, el conector junta todo el resultado en memoria y un
 * informe de 10 000 referencias (o de cien mil líneas de venta) dejaría de tener la memoria acotada que la regla
 * de rendimiento exige. Quitar esa línea no rompe ninguna prueba de cifras, así que esta la vigila en el código,
 * al estilo de {@code EgresoSoloDeLaVentaTest}: cada método {@code recorrer*} de los repositorios de informes
 * debe llevarla en su cuerpo, y deben ser exactamente estos cuatro.
 */
class RecorridoPorCursorTest {

    private static final Path DATOS = Path.of("src", "main", "java", "co", "com", "bspstore", "sgip", "datos");

    private static final List<String> REPOSITORIOS = List.of("RepositorioInformeInventario.java",
            "RepositorioInformeSinMovimiento.java", "RepositorioInformeVentas.java", "RepositorioEncargos.java");

    private static final Pattern RECORRIDO = Pattern.compile("public\\s+void\\s+(recorrer\\w*)\\s*\\(");

    /** El cuerpo del método que empieza en {@code desde}: de su primera llave a la que la cierra. */
    private static String cuerpo(String fuente, int desde) {
        int abre = fuente.indexOf('{', desde);
        int nivel = 0;
        for (int i = abre; i < fuente.length(); i++) {
            char c = fuente.charAt(i);
            if (c == '{') {
                nivel++;
            } else if (c == '}' && --nivel == 0) {
                return fuente.substring(abre, i + 1);
            }
        }
        throw new AssertionError("no se cierra el método que empieza en " + desde);
    }

    @Test
    void losCuatroRecorridosDelExcelUsanUnCursor() throws IOException {
        assertTrue(Files.isDirectory(DATOS), "no se encuentra " + DATOS.toAbsolutePath()
                + ": la prueba debe correr desde la carpeta backend");
        List<String> encontrados = new ArrayList<>();
        for (String repositorio : REPOSITORIOS) {
            String fuente = Files.readString(DATOS.resolve(repositorio));
            Matcher m = RECORRIDO.matcher(fuente);
            while (m.find()) {
                String nombre = repositorio + "#" + m.group(1);
                encontrados.add(nombre);
                assertTrue(cuerpo(fuente, m.end()).contains(".withFetchSize(Integer.MIN_VALUE)"),
                        nombre + " debe leer con withFetchSize(Integer.MIN_VALUE): el Excel se escribe fila a fila");
            }
        }
        assertEquals(List.of("RepositorioInformeInventario.java#recorrer",
                        "RepositorioInformeSinMovimiento.java#recorrer", "RepositorioInformeVentas.java#recorrer",
                        "RepositorioEncargos.java#recorrerParaInforme"), encontrados,
                "los recorridos de los informes cambiaron: ajustar esta prueba y revisar que sigan con cursor");
    }

    @Test
    void elCuerpoSeDelimitaBien() {
        String fuente = "x { a { b } c } y { d }";
        assertEquals("{ a { b } c }", cuerpo(fuente, 0));
    }
}

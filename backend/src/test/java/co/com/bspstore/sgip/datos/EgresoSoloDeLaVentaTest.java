package co.com.bspstore.sgip.datos;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La regla del §5.2 del diseño de informes, vigilada en el código y sin base: hoy el único que escribe un
 * movimiento {@code EGRESO} en el kárdex es la venta, y por eso «sin movimiento» lee «sin egreso» como «sin
 * venta».
 *
 * Esta prueba recorre {@code src/main/java} y exige que cada forma de escribir un egreso aparezca solo donde
 * hoy aparece:
 * <ul>
 *   <li>el INSERT con el tipo {@code 'EGRESO'} y {@code registrarEgresos}: en {@code RepositorioInventario};</li>
 *   <li>quien llama a {@code registrarEgresos}: {@code RegistradorDeVenta}, el de la venta;</li>
 *   <li>{@code TipoMovimiento.EGRESO}: en ningún sitio (solo el enum lo declara). Quien lo use para escribir un
 *       movimiento por {@code ServicioInventario} abre una segunda puerta de egresos.</li>
 * </ul>
 * Si una prueba de aquí falla, no se arregla agregando el archivo a la lista: se decide si «sin movimiento»
 * sigue siendo correcto (por ejemplo, descontando de sus egresos los que no son ventas) y se actualizan
 * juntos el informe, esta lista y {@code InformeSinMovimientoConBaseTest.soloLaVentaEscribeEgreso}.
 */
class EgresoSoloDeLaVentaTest {

    private static final Path FUENTES = Path.of("src", "main", "java");

    /** Un INSERT en el kárdex que escribe el literal EGRESO en el mismo texto. */
    private static final Pattern INSERTA_EGRESO = Pattern.compile(
            "INSERT\\s+INTO\\s+movimientos_inventario[^;]*?'EGRESO'", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private static final Pattern USA_EL_TIPO_EGRESO = Pattern.compile("TipoMovimiento\\s*\\.\\s*EGRESO\\b");
    private static final Pattern LLAMA_REGISTRAR_EGRESOS = Pattern.compile("\\.registrarEgresos\\s*\\(");
    private static final Pattern DEFINE_REGISTRAR_EGRESOS = Pattern.compile("void\\s+registrarEgresos\\s*\\(");

    /** Los nombres de archivo (sin ruta) de {@code src/main/java} que cumplen el patrón. */
    private static Set<String> archivosCon(Pattern patron) throws IOException {
        assertTrue(Files.isDirectory(FUENTES), "no se encuentra " + FUENTES.toAbsolutePath()
                + ": la prueba debe correr desde la carpeta backend");
        Set<String> encontrados = new TreeSet<>();
        try (Stream<Path> todos = Files.walk(FUENTES)) {
            for (Path archivo : todos.filter(p -> p.toString().endsWith(".java")).toList()) {
                if (patron.matcher(Files.readString(archivo)).find()) {
                    encontrados.add(archivo.getFileName().toString());
                }
            }
        }
        return encontrados;
    }

    @Test
    void soloElRepositorioDelKardexInsertaUnEgreso() throws IOException {
        assertEquals(Set.of("RepositorioInventario.java"), archivosCon(INSERTA_EGRESO),
                "otra clase escribe un EGRESO en movimientos_inventario: revisar el §5.2 de informes");
    }

    @Test
    void soloElRegistradorDeLaVentaLlamaARegistrarEgresos() throws IOException {
        assertEquals(Set.of("RegistradorDeVenta.java"), archivosCon(LLAMA_REGISTRAR_EGRESOS),
                "otra clase registra egresos en el kárdex: revisar el §5.2 de informes");
        assertEquals(Set.of("RepositorioInventario.java"), archivosCon(DEFINE_REGISTRAR_EGRESOS));
    }

    @Test
    void nadieMasUsaElTipoEgresoParaEscribirMovimientos() throws IOException {
        assertEquals(Set.of(), archivosCon(USA_EL_TIPO_EGRESO),
                "alguien usa TipoMovimiento.EGRESO: es una segunda puerta de egresos; revisar el §5.2 de informes");
    }

    @Test
    void laBusquedaSiEncuentraLoQueBusca() {
        // Para que las pruebas de arriba no pasen por un patrón que no casa con nada.
        assertTrue(INSERTA_EGRESO.matcher("""
                INSERT INTO movimientos_inventario (a, b)
                VALUES (?, 'EGRESO', ?)""").find());
        assertTrue(USA_EL_TIPO_EGRESO.matcher("registrar(TipoMovimiento.EGRESO, 1)").find());
        assertTrue(LLAMA_REGISTRAR_EGRESOS.matcher("inventario.registrarEgresos(a, b)").find());
    }
}

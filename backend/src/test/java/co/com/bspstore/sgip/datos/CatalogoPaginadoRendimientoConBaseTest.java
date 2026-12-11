package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.ServicioProducto;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El catálogo pagina sobre 10 000 productos de una empresa en menos de un segundo (RF-16, Tabla 8).
 *
 * Mide el servicio, que es lo que pide la pantalla: la página y su total. Diez llamadas de calentamiento que no
 * cuentan y luego 200 en un orden fijo (50 sin filtro, 50 con texto, 50 por categoría, 50 por estado); el percentil
 * 95 es la muestra en la posición 190 de los 200 tiempos ordenados (base 1) y debe quedar por debajo de un segundo.
 *
 * Además afirma sobre el {@code EXPLAIN} de la sentencia real de la página que el motor entra a `productos` por un
 * índice que empieza por la empresa: sin eso el costo dependería de cuántos productos tengan las demás empresas.
 * Es la comprobación que no depende de la máquina; el reloj depende de la del CI.
 */
@Tag("conBase")
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogoPaginadoRendimientoConBaseTest {

    private static final int PRODUCTOS = 10_000;
    private static final int CALENTAMIENTO = 10;
    private static final int POR_GRUPO = 50;
    private static final int POSICION_DEL_PERCENTIL_95 = 190;
    private static final long UN_SEGUNDO_EN_NANOS = 1_000_000_000L;

    @Autowired RepositorioPlataforma plataforma;
    @Autowired ServicioProducto servicio;
    @Autowired JdbcClient jdbc;

    private SiembraDeCatalogo siembra;
    private SiembraDeCatalogo.Empresa empresa;

    @BeforeAll
    void sembrar() {
        siembra = new SiembraDeCatalogo(plataforma, jdbc);
        empresa = siembra.sembrar(PRODUCTOS, 1);
        siembra.analizar();
        comoAdministradorDe(empresa.id());
    }

    @AfterAll
    void borrar() {
        SecurityContextHolder.clearContext();
        siembra.borrar();
    }

    private static void comoAdministradorDe(Integer empresaId) {
        var usuario = new UsuarioAutenticado(1, "rendimiento@prueba.co", "ADMINISTRADOR", empresaId);
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(usuario, null, List.of()));
        SecurityContextHolder.setContext(contexto);
    }

    /** Una de las 200 peticiones; {@code i} va de 0 a 49 dentro de su grupo. */
    private interface Peticion {
        void hacer(int i);
    }

    private final Peticion sinFiltro = i -> servicio.pagina(null, null, null, null, i * 8, 25);

    // Los nombres son «Producto 000001»…: «Producto 00» más dos dígitos coincide con unos cien de ellos.
    private final Peticion conTexto = i ->
            servicio.pagina("Producto 00" + String.format("%02d", i), null, null, null, 0, 25);

    private final Peticion porCategoria = i ->
            servicio.pagina(null, i % 2 == 0 ? empresa.categoriaA() : empresa.categoriaB(), null, null, i % 10, 25);

    private final Peticion porEstado = i ->
            servicio.pagina(null, null, null, i % 2 == 0 ? "ACTIVO" : "CRITICO", 0, 25);

    @Test
    void elPercentil95DeDoscientasPaginasEsMenorDeUnSegundo() {
        for (int i = 0; i < CALENTAMIENTO; i++) {
            sinFiltro.hacer(i);
        }

        List<Long> tiempos = new ArrayList<>();
        for (Peticion peticion : List.of(sinFiltro, conTexto, porCategoria, porEstado)) {
            for (int i = 0; i < POR_GRUPO; i++) {
                long inicio = System.nanoTime();
                peticion.hacer(i);
                tiempos.add(System.nanoTime() - inicio);
            }
        }

        assertEquals(200, tiempos.size());
        long[] ordenados = tiempos.stream().mapToLong(Long::longValue).sorted().toArray();
        long p95 = ordenados[POSICION_DEL_PERCENTIL_95 - 1];
        assertTrue(p95 < UN_SEGUNDO_EN_NANOS,
                "El percentil 95 de 200 páginas fue " + p95 / 1_000_000 + " ms; el RF-16 pide menos de 1000 ms."
                        + " Los cinco más lentos: "
                        + Arrays.toString(Arrays.stream(ordenados, 195, 200).map(t -> t / 1_000_000).toArray()));
    }

    @Test
    void laPaginaSinFiltroEntraAProductosPorUnIndiceQueEmpiezaPorLaEmpresa() {
        String plan = jdbc.sql("EXPLAIN FORMAT=JSON " + ConsultaCatalogo.SQL_PAGINA)
                .param("empresa", empresa.id())
                .param("patron", null)
                .param("categoria", null)
                .param("proveedor", null)
                .param("estado", null)
                .param("desde", 0L)
                .param("tamano", 25)
                .query(String.class)
                .single();

        JsonNode mayor = elAccesoMayorAProductos(JsonMapper.builder().build().readTree(plan), null);

        assertTrue(mayor != null, "El plan no menciona la tabla productos: " + plan);
        JsonNode partes = mayor.path("used_key_parts");
        assertTrue(partes.size() > 0,
                "El acceso mayor a productos no usa ningún índice: " + mayor);
        assertEquals("empresa_id", partes.get(0).asString(),
                "El índice del acceso mayor a productos debe empezar por empresa_id: " + mayor);
    }

    /**
     * Entre todos los pasos del plan que leen `productos` (la vista la llama {@code p}), el que más filas lee: el
     * recorrido de la página. Los demás son búsquedas de una fila por clave dentro de las subconsultas.
     */
    private static JsonNode elAccesoMayorAProductos(JsonNode nodo, JsonNode mayorHastaAhora) {
        JsonNode mayor = mayorHastaAhora;
        if (nodo.isObject() && nodo.has("table_name")) {
            String tabla = nodo.path("table_name").asString();
            if (("p".equals(tabla) || "productos".equals(tabla))
                    && (mayor == null || filas(nodo) > filas(mayor))) {
                mayor = nodo;
            }
        }
        for (JsonNode hijo : nodo) {
            mayor = elAccesoMayorAProductos(hijo, mayor);
        }
        return mayor;
    }

    private static double filas(JsonNode paso) {
        return paso.path("rows_examined_per_scan").asDouble(0);
    }
}

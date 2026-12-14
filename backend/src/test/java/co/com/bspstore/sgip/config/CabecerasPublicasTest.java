package co.com.bspstore.sgip.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las tres cabeceras de las rutas públicas del catálogo (spec del catálogo QR, §4.4), sin Spring: se ponen
 * antes de que la cadena siga, para que también salgan del 401 y del 404, y solo en las cuatro plantillas.
 */
class CabecerasPublicasTest {

    private static final String CLAVE = "aB3_-".repeat(6) + "xy";
    private static final String BASE = "/api/v1/publico/catalogos/" + CLAVE;

    private final CabecerasPublicas filtro = new CabecerasPublicas();

    private MockHttpServletResponse pasar(String metodo, String uri, String contexto, List<String> vistas)
            throws Exception {
        var peticion = new MockHttpServletRequest(metodo, uri);
        peticion.setRequestURI(uri);
        peticion.setContextPath(contexto);
        var respuesta = new MockHttpServletResponse();
        FilterChain cadena = (rq, rs) -> vistas.add(((MockHttpServletResponse) rs).getHeader("Cache-Control"));

        filtro.doFilter(peticion, respuesta, cadena);

        assertEquals(1, vistas.size(), "la cadena debe seguir una sola vez");
        return respuesta;
    }

    private static void lasTres(MockHttpServletResponse r) {
        assertEquals("no-store", r.getHeader("Cache-Control"));
        assertEquals("no-referrer", r.getHeader("Referrer-Policy"));
        assertEquals("noindex", r.getHeader("X-Robots-Tag"));
    }

    @Test
    void lasCuatroPlantillasLlevanLasTresCabecerasConCualquierMetodo() throws Exception {
        for (String ruta : List.of(BASE, BASE + "/productos", BASE + "/productos/11/imagen", BASE + "/logo")) {
            for (String metodo : List.of("GET", "POST", "PUT", "DELETE", "HEAD", "OPTIONS")) {
                lasTres(pasar(metodo, ruta, "", new ArrayList<>()));
            }
        }
    }

    @Test
    void lasCabecerasYaEstanPuestasCuandoLaCadenaSigue() throws Exception {
        // Si la cadena de seguridad responde 401 sin llamar a nadie más, ya tienen que estar.
        List<String> vistas = new ArrayList<>();

        pasar("GET", BASE, "", vistas);

        assertEquals(List.of("no-store"), vistas);
    }

    @Test
    void conUnContextoDeAplicacionLaRutaSeComparaSinElContexto() throws Exception {
        lasTres(pasar("GET", "/sgip" + BASE + "/logo", "/sgip", new ArrayList<>()));
    }

    @Test
    void lasDemasRutasNoLasTocan() throws Exception {
        for (String ruta : List.of("/api/v1/productos", "/api/v1/auth/login", "/api/v1/publico/catalogos",
                "/api/v1/publico/catalogos/", BASE + "/", BASE + "/otra", BASE + "/productos/11",
                BASE + "/productos/11/imagen/mas", BASE + "/logo/mas", "/api/v1/publico/otra/" + CLAVE,
                "/x" + BASE)) {
            MockHttpServletResponse r = pasar("GET", ruta, "", new ArrayList<>());
            assertNull(r.getHeader("Cache-Control"), ruta);
            assertNull(r.getHeader("Referrer-Policy"), ruta);
            assertNull(r.getHeader("X-Robots-Tag"), ruta);
        }
    }

    @Test
    void laRutaSeComparaComoLlegoSinDecodificar() throws Exception {
        // «%2F» dentro de un tramo no abre un tramo nuevo: sigue siendo la plantilla de la vitrina.
        lasTres(pasar("GET", "/api/v1/publico/catalogos/a%2Fb", "", new ArrayList<>()));
        // Y una barra de verdad sí lo abre, de modo que ya no es ninguna de las cuatro.
        assertNull(pasar("GET", "/api/v1/publico/catalogos/a/b", "", new ArrayList<>()).getHeader("Cache-Control"));
    }

    @Test
    void siLaCadenaYaPusoUnaCabeceraNoQuedaRepetida() throws Exception {
        var peticion = new MockHttpServletRequest("GET", BASE);
        peticion.setRequestURI(BASE);
        var respuesta = new MockHttpServletResponse();

        filtro.doFilter(peticion, respuesta, (rq, rs) -> ((MockHttpServletResponse) rs).setHeader("X-Robots-Tag", "noindex"));

        assertEquals(1, respuesta.getHeaders("X-Robots-Tag").size());
        assertTrue(respuesta.getHeaders("Cache-Control").contains("no-store"));
    }
}

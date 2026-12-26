package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.BackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La regla de las rutas públicas del catálogo (spec del catálogo QR, §4.6), sin base ni contexto: lo que se abre
 * sin sesión bajo {@code /api/v1/publico/} son exactamente cuatro {@code GET}, y nada más.
 *
 * Recorre cada {@code @RestController} de la aplicación y lee sus rutas con el mismo lector que usa Spring al
 * arrancar, como {@code CajaRolesTest}. Una ruta nueva bajo {@code /api/v1/publico/}, de cualquier verbo, hace
 * fallar esta prueba: abrir una ruta sin sesión es una decisión que se toma a propósito y cambiando esta lista.
 * (El spec nombraba los {@code RequestMappingHandlerMapping} del contexto; esta prueba usa su lector sin
 * contexto, que ve lo mismo y corre sin base de datos.)
 */
class RutasPublicasTest {

    private static final String PREFIJO = "/api/v1/publico/";

    /** Las cuatro rutas, escritas aquí a propósito y no leídas de la configuración: es lo que la prueba vigila. */
    private static final Set<String> LAS_CUATRO = Set.of(
            "GET /api/v1/publico/catalogos/{clave}",
            "GET /api/v1/publico/catalogos/{clave}/productos",
            "GET /api/v1/publico/catalogos/{clave}/productos/{productoId}/imagen",
            "GET /api/v1/publico/catalogos/{clave}/logo");

    private static final Path FUENTES = Path.of("src/main/java/co/com/bspstore/sgip");

    /** Cada ruta que declara algún controlador, como «VERBO plantilla». Sin verbo declarado cuenta como «CUALQUIERA». */
    private static Set<String> rutasDeLaAplicacion() {
        class Lector extends RequestMappingHandlerMapping {
            RequestMappingInfo de(Method metodo, Class<?> clase) {
                return getMappingForMethod(metodo, clase);
            }

            /** No hay contexto del que registrar controladores: solo se usa para leer las rutas. */
            @Override
            protected void initHandlerMethods() {
            }
        }
        var lector = new Lector();
        lector.afterPropertiesSet();

        var buscador = new ClassPathScanningCandidateComponentProvider(false);
        buscador.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

        Set<String> rutas = new TreeSet<>();
        int controladores = 0;
        for (var definicion : buscador.findCandidateComponents(BackendApplication.class.getPackageName())) {
            controladores++;
            Class<?> clase;
            try {
                clase = Class.forName(definicion.getBeanClassName());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            Map<Method, RequestMappingInfo> mapeos = MethodIntrospector.selectMethods(clase,
                    (MethodIntrospector.MetadataLookup<RequestMappingInfo>) m -> lector.de(m, clase));
            for (RequestMappingInfo info : mapeos.values()) {
                var verbos = info.getMethodsCondition().getMethods();
                for (String patron : info.getPathPatternsCondition().getPatternValues()) {
                    if (verbos.isEmpty()) {
                        rutas.add("CUALQUIERA " + patron);
                    }
                    verbos.forEach(v -> rutas.add(v.name() + " " + patron));
                }
            }
        }
        assertTrue(controladores > 10, "la búsqueda casi no encontró controladores: " + controladores);
        return rutas;
    }

    @Test
    void bajoApiV1PublicoHayExactamenteLasCuatroPlantillasDeGet() {
        Set<String> publicas = new TreeSet<>();
        for (String ruta : rutasDeLaAplicacion()) {
            if (ruta.substring(ruta.indexOf(' ') + 1).startsWith(PREFIJO)) {
                publicas.add(ruta);
            }
        }

        assertEquals(new TreeSet<>(LAS_CUATRO), publicas,
                "las rutas bajo " + PREFIJO + " no son las cuatro autorizadas: si abres una ruta sin sesión "
                        + "a propósito, cámbiala aquí, en ConfiguracionSeguridad y en docs/api.md");
    }

    /**
     * Las de la cuenta: ocho son públicas (las tres de Google, ADR-0041) y cambiar la clave no. Una nueva se decide a
     * propósito, aquí también.
     */
    @Test
    void lasRutasDeLaCuentaSonExactamenteEstasNueve() {
        Set<String> deLaCuenta = new TreeSet<>();
        for (String ruta : rutasDeLaAplicacion()) {
            if (ruta.substring(ruta.indexOf(' ') + 1).startsWith("/api/v1/auth")) {
                deLaCuenta.add(ruta);
            }
        }

        assertEquals(new TreeSet<>(Set.of(
                "POST /api/v1/auth/login",
                "POST /api/v1/auth/logout",
                "POST /api/v1/auth/clave",
                "POST /api/v1/auth/recuperacion",
                "POST /api/v1/auth/recuperacion/confirmar",
                "POST /api/v1/auth/registro",
                "GET /api/v1/auth/google",
                "POST /api/v1/auth/google/ingreso",
                "POST /api/v1/auth/registro/google")), deLaCuenta);
    }

    @Test
    void ningunaRutaTerminaEnPrefijoNiComodinBajoElPrefijoPublico() {
        for (String ruta : rutasDeLaAplicacion()) {
            String plantilla = ruta.substring(ruta.indexOf(' ') + 1);
            if (plantilla.startsWith(PREFIJO)) {
                assertFalse(plantilla.contains("*"), ruta + ": una ruta pública no usa comodines");
            }
        }
    }

    /** La puerta resuelve la empresa solo con la clave: ningún archivo de las rutas públicas lee la sesión. */
    @Test
    void ningunaPiezaDeLasRutasPublicasLeeLaEmpresaDeLaSesion() throws IOException {
        List<String> piezas = List.of("api/VitrinaControlador.java", "logica/ServicioVitrina.java",
                "datos/ConsultaVitrina.java", "config/CabecerasPublicas.java",
                "logica/CatalogoNoDisponibleException.java", "logica/ArchivoDeVitrina.java");
        for (String pieza : piezas) {
            Path archivo = FUENTES.resolve(pieza);
            assertTrue(Files.isRegularFile(archivo), "no existe " + archivo);
            String texto = Files.readString(archivo);
            assertFalse(texto.contains("ContextoEmpresa"), pieza + " lee ContextoEmpresa");
            assertFalse(texto.contains("SecurityContextHolder"), pieza + " lee el contexto de seguridad");
        }
        try (Stream<Path> todas = Files.list(FUENTES.resolve("api/dto"))) {
            todas.filter(p -> p.getFileName().toString().matches(".*(Vitrina).*\\.java")).forEach(p -> {
                try {
                    assertFalse(Files.readString(p).contains("ContextoEmpresa"), p + " lee ContextoEmpresa");
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
        }
    }

    @Test
    void lasCuatroRutasEstanDeclaradasPorElControladorDeLaVitrina() {
        Set<String> todas = rutasDeLaAplicacion();

        assertTrue(todas.containsAll(LAS_CUATRO), "faltan rutas de la vitrina: " + todas);
    }
}

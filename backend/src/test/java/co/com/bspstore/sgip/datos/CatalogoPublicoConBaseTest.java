package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.GeneradorDeClave;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.hamcrest.Matchers.hasKey;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Encender, apagar y cambiar el enlace del catálogo QR contra el esquema real (spec del catálogo QR, §4.1 a
 * §4.3): lo que la V56 deja en la base y lo que las tres rutas del administrador hacen con ella.
 *
 * Crea sus empresas con {@link EmpresaDePrueba} y las borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
@AutoConfigureMockMvc
class CatalogoPublicoConBaseTest {

    private static final String RUTA = "/api/v1/empresa/catalogo-publico";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioCatalogoPublico repositorio;
    private final JsonMapper json = JsonMapper.builder().build();

    private EmpresaDePrueba empresa;
    private EmpresaDePrueba otra;

    @BeforeEach
    void prepararDatosPropios() {
        empresa = EmpresaDePrueba.crear("Catalogo", plataforma, jdbc, categorias, proveedores);
        // Pro sin prueba: el plan guardado es el que rige y la empresa está activa para escribir.
        empresa.conPlan(jdbc, "PRO");
    }

    @AfterEach
    void borrarLoQueCreo() {
        empresa.borrar(jdbc);
        if (otra != null) {
            otra.borrar(jdbc);
        }
    }

    private RequestPostProcessor comoAdmin() {
        var u = new UsuarioAutenticado(empresa.usuarioId, "prueba@ejemplo.co", "ADMINISTRADOR", empresa.empresaId);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    private ResultActions encender(boolean activo) throws Exception {
        return mvc.perform(put(RUTA).with(comoAdmin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"activo\":" + activo + "}"));
    }

    private String claveDe(ResultActions r) throws Exception {
        MvcResult resultado = r.andReturn();
        JsonNode nodo = json.readTree(resultado.getResponse().getContentAsString());
        return nodo.get("clave").asString();
    }

    private String claveGuardada() {
        return jdbc.sql("SELECT catalogo_clave FROM empresas WHERE empresa_id = :e")
                .param("e", empresa.empresaId).query(String.class).optional().orElse(null);
    }

    private boolean activaGuardada() {
        return jdbc.sql("SELECT catalogo_activo FROM empresas WHERE empresa_id = :e")
                .param("e", empresa.empresaId).query(Boolean.class).single();
    }

    private record Columna(String nulo, String porOmision, String colacion, Long largo) {}

    /**
     * Lo que la V56 deja en el esquema, sin depender de las empresas que haya en la base: la bandera nace apagada
     * y no admite nulos, la clave distingue mayúsculas, mide 32 y es única.
     */
    @Test
    void laMigracionDejaLaBanderaApagadaPorOmision() {
        Columna activo = columna("catalogo_activo");
        assertEquals("NO", activo.nulo());
        assertEquals("0", activo.porOmision());

        Columna clave = columna("catalogo_clave");
        assertEquals("YES", clave.nulo());
        assertEquals("ascii_bin", clave.colacion());
        assertEquals(32L, clave.largo());

        Integer unicos = jdbc.sql("""
                SELECT COUNT(*) FROM information_schema.statistics
                 WHERE table_schema = DATABASE() AND table_name = 'empresas'
                   AND column_name = 'catalogo_clave' AND non_unique = 0
                """).query(Integer.class).single();
        assertTrue(unicos > 0, "falta el índice único sobre catalogo_clave");
    }

    private Columna columna(String nombre) {
        return jdbc.sql("""
                SELECT is_nullable AS nulo, column_default AS porOmision, collation_name AS colacion,
                       character_maximum_length AS largo
                  FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = 'empresas' AND column_name = :columna
                """).param("columna", nombre).query(Columna.class).single();
    }

    @Test
    void unaEmpresaNuevaNoTieneClaveNiEstaPublicada() throws Exception {
        mvc.perform(get(RUTA).with(comoAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$", hasKey("clave")))
                .andExpect(jsonPath("$.clave").value((Object) null));
    }

    @Test
    void encenderCreaLaClaveYVolverAEncenderLaConserva() throws Exception {
        ResultActions primera = encender(true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.clave").isString());
        String clave = claveDe(primera);

        assertTrue(clave.matches("[A-Za-z0-9_-]{32}"), clave);
        assertEquals(clave, claveGuardada());
        assertTrue(activaGuardada());

        assertEquals(clave, claveDe(encender(true).andExpect(status().isOk())));
        assertEquals(clave, claveGuardada());
    }

    @Test
    void apagarConservaLaClave() throws Exception {
        String clave = claveDe(encender(true).andExpect(status().isOk()));

        encender(false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.clave").value(clave));

        assertFalse(activaGuardada());
        assertEquals(clave, claveGuardada());
        mvc.perform(get(RUTA).with(comoAdmin()))
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.clave").value(clave));
    }

    @Test
    void cambiarLaClaveDaOtraDistinta() throws Exception {
        String vieja = claveDe(encender(true).andExpect(status().isOk()));

        ResultActions cambio = mvc.perform(post(RUTA + "/clave").with(comoAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
        String nueva = claveDe(cambio);

        assertNotEquals(vieja, nueva);
        assertTrue(nueva.matches("[A-Za-z0-9_-]{32}"), nueva);
        assertEquals(nueva, claveGuardada());
    }

    @Test
    void conEmprendeOCreceEncenderYCambiarDan403PlanNoIncluye_yApagarDa200() throws Exception {
        String clave = claveDe(encender(true).andExpect(status().isOk()));

        for (String plan : List.of("EMPRENDE", "CRECE")) {
            empresa.conPlan(jdbc, plan);

            encender(true)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PLAN_NO_INCLUYE"))
                    .andExpect(jsonPath("$.funcion").value("CATALOGO_QR"))
                    .andExpect(jsonPath("$.planMinimo").value("PRO"));
            mvc.perform(post(RUTA + "/clave").with(comoAdmin()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("PLAN_NO_INCLUYE"));
            // La clave no cambió por el intento.
            assertEquals(clave, claveGuardada());

            encender(false).andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
            assertFalse(activaGuardada());
            // Se vuelve a dejar encendida para el siguiente plan; con Pro sí se puede.
            empresa.conPlan(jdbc, "PRO");
            encender(true).andExpect(status().isOk());
        }
    }

    @Test
    void laClaveDistingueMayusculas() {
        otra = EmpresaDePrueba.crear("Catalogo B", plataforma, jdbc, categorias, proveedores);
        String resto = new GeneradorDeClave().nueva().substring(1);

        assertTrue(repositorio.guardarClave(empresa.empresaId, "A" + resto));
        assertTrue(repositorio.guardarClave(otra.empresaId, "a" + resto));

        assertEquals("A" + resto, repositorio.estadoDe(empresa.empresaId).clave());
        assertEquals("a" + resto, repositorio.estadoDe(otra.empresaId).clave());
    }

    @Test
    void unaClaveRepetidaNoSeGuardaYDevuelveFalse() {
        otra = EmpresaDePrueba.crear("Catalogo B", plataforma, jdbc, categorias, proveedores);
        String clave = new GeneradorDeClave().nueva();

        assertTrue(repositorio.guardarClave(empresa.empresaId, clave));
        assertFalse(repositorio.guardarClave(otra.empresaId, clave));

        assertNull(repositorio.estadoDe(otra.empresaId).clave());
    }

    @Test
    void guardarClaveSiFaltaNoPisaUnaClaveYaGuardadaYDevuelveTrue() {
        String primera = new GeneradorDeClave().nueva();
        String segunda = new GeneradorDeClave().nueva();

        assertTrue(repositorio.guardarClaveSiFalta(empresa.empresaId, primera));
        assertTrue(repositorio.guardarClaveSiFalta(empresa.empresaId, segunda));

        assertEquals(primera, repositorio.estadoDe(empresa.empresaId).clave());
    }

    @Test
    void guardarClaveSiFaltaDevuelveFalseSiLaTieneOtraEmpresa() {
        otra = EmpresaDePrueba.crear("Catalogo B", plataforma, jdbc, categorias, proveedores);
        String clave = new GeneradorDeClave().nueva();
        assertTrue(repositorio.guardarClave(empresa.empresaId, clave));

        assertFalse(repositorio.guardarClaveSiFalta(otra.empresaId, clave));

        assertNull(repositorio.estadoDe(otra.empresaId).clave());
    }
}

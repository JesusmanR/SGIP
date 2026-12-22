package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.Plan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasKey;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Consultar el plan, pedir otro y cambiarlo desde la plataforma, contra el esquema real: lo que
 * {@code GET /api/v1/empresa} dice en {@code miPlan}, {@code POST /api/v1/empresa/plan/solicitud},
 * {@code PUT /api/v1/plataforma/empresas/{id}/plan} y {@code POST /api/v1/plataforma/empresas/{id}/activar}, con su
 * bitácora.
 *
 * Crea una empresa en prueba vigente (con su suscripción), un administrador, un vendedor y un super
 * administrador, y lo borra todo al terminar, de las hojas a la raíz.
 */
@Tag("conBase")
@SpringBootTest
@AutoConfigureMockMvc
@Import(ContadorDeSentencias.class)
class PlanApiConBaseTest {

    /** Lo más que puede costar leer la empresa con su plan, sin importar cuántos datos tenga (por la conexión de la prueba). */
    private static final int PRESUPUESTO_DE_CONSULTAS = 6;

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired RepositorioPlataforma plataforma;

    private String marca;
    private String nit;
    private Integer empresa;
    private Integer admin;
    private Integer vendedor;
    private Integer superAdmin;

    private record Suscripcion(String plan, String planSolicitado, LocalDateTime planSolicitadoEn) {}

    private record Auditoria(Integer usuarioId, Integer empresaId, String accion, String campo,
                             String anterior, String nuevo, String motivo) {}

    @BeforeEach
    void crearLaEmpresa() {
        marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toLowerCase();
        nit = String.valueOf(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 9_999_999_999_999L));
        empresa = plataforma.insertarEmpresa(nit, "Empresa Plan " + marca, "p@ejemplo.co", "3000000001", "Cúcuta");
        // Prueba vigente: el último día de prueba es dentro de 20 días y el plan guardado es el de omisión.
        plataforma.insertarSuscripcion(empresa, Plan.EMPRENDE, LocalDate.now().minusDays(1),
                LocalDate.now().plusDays(20));
        admin = insertarUsuario(empresa, "ADMINISTRADOR", "admin-" + marca);
        vendedor = insertarUsuario(empresa, "VENDEDOR", "vend-" + marca);
        superAdmin = insertarUsuario(null, "SUPER_ADMIN", "plataforma-" + marca);
    }

    @AfterEach
    void borrarLoQueCreo() {
        SecurityContextHolder.clearContext();
        for (String tabla : List.of("auditoria_plataforma", "suscripciones", "usuarios", "empresas")) {
            jdbc.sql("DELETE FROM " + tabla + " WHERE empresa_id = :empresa").param("empresa", empresa).update();
        }
        jdbc.sql("DELETE FROM auditoria_plataforma WHERE usuario_id = :id").param("id", superAdmin).update();
        jdbc.sql("DELETE FROM usuarios WHERE usuario_id = :id").param("id", superAdmin).update();
    }

    private Integer insertarUsuario(Integer empresaId, String rol, String alias) {
        String correo = alias + "@ejemplo.co";
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = :rol),
                        :nombre, :correo, 'no-sirve-para-ingresar')
                """)
                .param("empresa", empresaId).param("rol", rol).param("nombre", "Persona " + alias)
                .param("correo", correo).update();
        return jdbc.sql("SELECT usuario_id FROM usuarios WHERE correo = :correo")
                .param("correo", correo).query(Integer.class).single();
    }

    private RequestPostProcessor como(Integer usuario, String rol, Integer empresaId) {
        var u = new UsuarioAutenticado(usuario, "u" + usuario + "@ejemplo.co", rol, empresaId);
        return authentication(new UsernamePasswordAuthenticationToken(
                u, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol))));
    }

    private RequestPostProcessor comoAdmin() {
        return como(admin, "ADMINISTRADOR", empresa);
    }

    private RequestPostProcessor comoSuperAdmin() {
        return como(superAdmin, "SUPER_ADMIN", null);
    }

    private ResultActions solicitar(RequestPostProcessor quien, String plan) throws Exception {
        return mvc.perform(post("/api/v1/empresa/plan/solicitud").contentType(MediaType.APPLICATION_JSON)
                .content("{\"plan\":\"" + plan + "\"}").with(quien));
    }

    private ResultActions cambiar(String plan, String motivo) throws Exception {
        return mvc.perform(put("/api/v1/plataforma/empresas/" + empresa + "/plan")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"plan\":\"" + plan + "\",\"motivo\":\"" + motivo + "\"}").with(comoSuperAdmin()));
    }

    private ResultActions activar(String plan) throws Exception {
        return mvc.perform(post("/api/v1/plataforma/empresas/" + empresa + "/activar")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"plan\":\"" + plan + "\"}").with(comoSuperAdmin()));
    }

    /** La empresa nace en PRUEBA; hay reglas del plan que solo rigen cuando ya está activa. */
    private void ponerActiva() {
        jdbc.sql("UPDATE empresas SET estado = 'ACTIVA' WHERE empresa_id = :e").param("e", empresa).update();
    }

    private Suscripcion suscripcion() {
        return jdbc.sql("SELECT plan, plan_solicitado, plan_solicitado_en FROM suscripciones "
                        + "WHERE empresa_id = :empresa")
                .param("empresa", empresa).query(Suscripcion.class).single();
    }

    private List<Auditoria> auditoria(String accion) {
        return jdbc.sql("""
                SELECT usuario_id, empresa_id, accion, campo, valor_anterior AS anterior,
                       valor_nuevo AS nuevo, motivo
                  FROM auditoria_plataforma
                 WHERE empresa_id = :empresa AND accion = :accion
                """).param("empresa", empresa).param("accion", accion).query(Auditoria.class).list();
    }

    // ---------------------------------------------------------------- miPlan

    @Test
    void conPruebaVigenteYGuardadoCreceElPlanEfectivoEsProYNoTieneTopeDeProductos() throws Exception {
        jdbc.sql("UPDATE suscripciones SET plan = 'CRECE' WHERE empresa_id = :e").param("e", empresa).update();

        mvc.perform(get("/api/v1/empresa").with(comoAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(empresa))
                .andExpect(jsonPath("$.plan").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.actual").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.efectivo").value("PRO"))
                .andExpect(jsonPath("$.miPlan.enPrueba").value(true))
                .andExpect(jsonPath("$.miPlan.porElegir").value(true))
                .andExpect(jsonPath("$.miPlan.funciones", contains("IMPORTAR_PRECIOS", "INFORMES", "DOMICILIOS",
                        "ENCARGOS", "ORDENES_COMPRA", "CATALOGO_QR")))
                .andExpect(jsonPath("$.miPlan.limites.usuarios").value(15))
                .andExpect(jsonPath("$.miPlan.limites", hasKey("productos")))
                .andExpect(jsonPath("$.miPlan.limites.productos").value((Object) null))
                .andExpect(jsonPath("$.miPlan.uso.usuarios").value(2))
                .andExpect(jsonPath("$.miPlan.uso.productos").value(0))
                .andExpect(jsonPath("$.miPlan", hasKey("solicitado")))
                .andExpect(jsonPath("$.miPlan.solicitado").value((Object) null));
    }

    @Test
    void elVendedorTambienVeElPlanPeroNoPuedePedirOtro() throws Exception {
        mvc.perform(get("/api/v1/empresa").with(como(vendedor, "VENDEDOR", empresa)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.miPlan.actual").value("EMPRENDE"));

        solicitar(como(vendedor, "VENDEDOR", empresa), "CRECE").andExpect(status().isForbidden());
        assertNull(suscripcion().planSolicitado());
    }

    // ---------------------------------------------------------------- solicitud

    @Test
    void pedirUnPlanLoGuardaLoAnotaYAparecenEnMiPlan() throws Exception {
        solicitar(comoAdmin(), "CRECE").andExpect(status().isNoContent());

        Suscripcion s = suscripcion();
        assertEquals("EMPRENDE", s.plan());
        assertEquals("CRECE", s.planSolicitado());
        assertNotNull(s.planSolicitadoEn());
        assertEquals(List.of(new Auditoria(admin, empresa, "SOLICITUD_PLAN", "plan", null, "CRECE", null)),
                auditoria("SOLICITUD_PLAN"));

        mvc.perform(get("/api/v1/empresa").with(comoAdmin()))
                .andExpect(jsonPath("$.miPlan.solicitado").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.solicitadoEn").exists());
        mvc.perform(get("/api/v1/plataforma/empresas/" + empresa).with(comoSuperAdmin()))
                .andExpect(jsonPath("$.planSolicitado").value("CRECE"));
    }

    @Test
    void unaSegundaSolicitudReemplazaALaPrimera() throws Exception {
        solicitar(comoAdmin(), "CRECE").andExpect(status().isNoContent());
        solicitar(comoAdmin(), "PRO").andExpect(status().isNoContent());

        assertEquals("PRO", suscripcion().planSolicitado());
        assertEquals(2, auditoria("SOLICITUD_PLAN").size());
    }

    @Test
    void pedirElPlanQueYaSeTieneConLaEmpresaActivaEs400YNoEscribeNada() throws Exception {
        ponerActiva();

        solicitar(comoAdmin(), "EMPRENDE").andExpect(status().isBadRequest());

        assertNull(suscripcion().planSolicitado());
        assertEquals(List.of(), auditoria("SOLICITUD_PLAN"));
    }

    @Test
    void enPruebaSePuedePedirElPlanGuardadoYAlActivarConElLaSolicitudQuedaAtendida() throws Exception {
        solicitar(comoAdmin(), "EMPRENDE").andExpect(status().isNoContent());

        assertEquals("EMPRENDE", suscripcion().planSolicitado());
        mvc.perform(get("/api/v1/empresa").with(comoAdmin()))
                .andExpect(jsonPath("$.miPlan.solicitado").value("EMPRENDE"))
                .andExpect(jsonPath("$.miPlan.porElegir").value(true));

        activar("EMPRENDE").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVA"))
                .andExpect(jsonPath("$.plan").value("EMPRENDE"))
                .andExpect(jsonPath("$.planSolicitado").value((Object) null));

        assertNull(suscripcion().planSolicitadoEn());
        assertEquals(List.of(), auditoria("CAMBIO_PLAN"), "el plan no cambió");
        mvc.perform(get("/api/v1/empresa").with(comoAdmin()))
                .andExpect(jsonPath("$.miPlan.solicitado").value((Object) null))
                .andExpect(jsonPath("$.miPlan.porElegir").value(false))
                .andExpect(jsonPath("$.miPlan.efectivo").value("EMPRENDE"));
    }

    @Test
    void pedirUnPlanQueNoExisteEs400() throws Exception {
        solicitar(comoAdmin(), "BASICO").andExpect(status().isBadRequest());

        assertNull(suscripcion().planSolicitado());
    }

    // ---------------------------------------------------------------- cambio por la plataforma

    @Test
    void laPlataformaCambiaElPlanDeUnaActivaLimpiaLaSolicitudYLoAnota() throws Exception {
        ponerActiva();
        solicitar(comoAdmin(), "CRECE").andExpect(status().isNoContent());

        cambiar("CRECE", "Pagó la mensualidad")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empresaId").value(empresa))
                .andExpect(jsonPath("$.plan").value("CRECE"))
                .andExpect(jsonPath("$.planSolicitado").value((Object) null));

        Suscripcion s = suscripcion();
        assertEquals("CRECE", s.plan());
        assertNull(s.planSolicitado());
        assertNull(s.planSolicitadoEn());
        assertEquals(List.of(new Auditoria(superAdmin, empresa, "CAMBIO_PLAN", "plan", "EMPRENDE", "CRECE",
                "Pagó la mensualidad")), auditoria("CAMBIO_PLAN"));
    }

    @Test
    void enPruebaPonerElPlanPedidoConservaLaSolicitudYDescartarlaLaLimpia() throws Exception {
        solicitar(comoAdmin(), "CRECE").andExpect(status().isNoContent());

        cambiar("CRECE", "Se lo dejamos listo").andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("CRECE"))
                .andExpect(jsonPath("$.planSolicitado").value("CRECE"));
        assertNotNull(suscripcion().planSolicitadoEn());

        // «Descartar solicitud» manda el plan guardado.
        cambiar("CRECE", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.planSolicitado").value((Object) null));
        assertNull(suscripcion().planSolicitadoEn());
        assertEquals(1, auditoria("CAMBIO_PLAN").size());
    }

    @Test
    void activarConElPlanPedidoLoGuardaLoAnotaYLimpiaLaSolicitud() throws Exception {
        solicitar(comoAdmin(), "CRECE").andExpect(status().isNoContent());

        activar("CRECE").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVA"))
                .andExpect(jsonPath("$.plan").value("CRECE"))
                .andExpect(jsonPath("$.planSolicitado").value((Object) null));

        assertEquals(new Suscripcion("CRECE", null, null), suscripcion());
        assertEquals(List.of(new Auditoria(superAdmin, empresa, "CAMBIO_PLAN", "plan", "EMPRENDE", "CRECE", null)),
                auditoria("CAMBIO_PLAN"));
        assertEquals(List.of(new Auditoria(superAdmin, empresa, "EMPRESA_ACTIVACION", null, "PRUEBA", "ACTIVA", null)),
                auditoria("EMPRESA_ACTIVACION"));
    }

    /** El cliente cambió su elección a última hora: ni se aplica a ciegas ni se pierde. */
    @Test
    void activarConUnPlanDistintoDelPedidoDejaLaSolicitudPendiente() throws Exception {
        solicitar(comoAdmin(), "PRO").andExpect(status().isNoContent());

        activar("CRECE").andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("CRECE"))
                .andExpect(jsonPath("$.planSolicitado").value("PRO"));

        assertNotNull(suscripcion().planSolicitadoEn());
    }

    @Test
    void activarSinCuerpoConservaElPlanGuardadoYElPedidoDeOtro() throws Exception {
        solicitar(comoAdmin(), "CRECE").andExpect(status().isNoContent());

        mvc.perform(post("/api/v1/plataforma/empresas/" + empresa + "/activar").with(comoSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTIVA"))
                .andExpect(jsonPath("$.plan").value("EMPRENDE"))
                .andExpect(jsonPath("$.planSolicitado").value("CRECE"));
        assertEquals(List.of(), auditoria("CAMBIO_PLAN"));
    }

    @Test
    void laPlataformaPuedeCambiarElPlanDuranteLaPruebaYElEfectivoSigueSiendoPro() throws Exception {
        cambiar("EMPRENDE", "Se queda en el básico").andExpect(status().isOk());
        cambiar("CRECE", "Acordado con el dueño").andExpect(status().isOk());

        mvc.perform(get("/api/v1/empresa").with(comoAdmin()))
                .andExpect(jsonPath("$.miPlan.actual").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.efectivo").value("PRO"))
                .andExpect(jsonPath("$.miPlan.enPrueba").value(true));
    }

    @Test
    void cambiarElPlanDeUnaEmpresaQueNoExisteEs404YUnPlanQueNoExisteEs400() throws Exception {
        mvc.perform(put("/api/v1/plataforma/empresas/2147483000/plan").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PRO\"}").with(comoSuperAdmin()))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/plataforma/empresas/" + empresa + "/plan").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"BASICO\"}").with(comoSuperAdmin()))
                .andExpect(status().isBadRequest());
        assertEquals("EMPRENDE", suscripcion().plan());
    }

    @Test
    void elAdministradorNoPuedeCambiarSuPropioPlan() throws Exception {
        mvc.perform(put("/api/v1/plataforma/empresas/" + empresa + "/plan").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PRO\"}").with(comoAdmin()))
                .andExpect(status().isForbidden());
        assertEquals("EMPRENDE", suscripcion().plan());
    }

    // ---------------------------------------------------------------- presupuesto de consultas

    private List<String> sentenciasDeGetEmpresa() throws Exception {
        ContadorDeSentencias.vaciar();
        mvc.perform(get("/api/v1/empresa").with(comoAdmin())).andExpect(status().isOk());
        return ContadorDeSentencias.leer();
    }

    /**
     * {@code GET /api/v1/empresa} corre en cada carga de página y arma {@code miPlan}: su costo en consultas es un
     * presupuesto fijo, el mismo con dos usuarios que con muchos más (los conteos son {@code COUNT}, no listas).
     * La empresa del caso está en prueba vigente, que es el camino que más lee.
     */
    @Test
    void leerLaEmpresaConSuPlanCuestaUnPresupuestoFijoDeConsultas() throws Exception {
        List<String> pocas = sentenciasDeGetEmpresa();
        assertTrue(pocas.size() <= PRESUPUESTO_DE_CONSULTAS,
                "GET /empresa preparó " + pocas.size() + " sentencias (presupuesto " + PRESUPUESTO_DE_CONSULTAS
                        + "): " + pocas);

        for (int i = 0; i < 20; i++) {
            insertarUsuario(empresa, "VENDEDOR", "extra" + i + "-" + marca);
        }
        List<String> muchas = sentenciasDeGetEmpresa();

        assertEquals(pocas.size(), muchas.size(), "con más usuarios cambió el número de consultas: " + muchas);
    }
}

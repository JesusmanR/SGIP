package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.util.Seguridad;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Un User-Agent de más de 120 caracteres (el de Edge, el de Chromium sin cabeza) no puede impedir
 * el ingreso: {@code sesiones.dispositivo} es VARCHAR(120) y el servicio recorta antes de guardar.
 *
 * Necesita la base con el esquema aplicado: se excluye sin ella con {@code -DexcludedGroups=conBase}.
 */
@Tag("conBase")
@SpringBootTest
@AutoConfigureMockMvc
class IngresoConUserAgentLargoConBaseTest {

    private static final String CLAVE = "ClaveLarga2026";

    @Autowired ServicioAutenticacion autenticacion;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired JdbcClient jdbc;
    @Autowired MockMvc mvc;

    private String marca;
    private Integer empresaId;
    private String correo;

    @BeforeEach
    void prepararDatosPropios() {
        marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toLowerCase();
        empresaId = plataforma.insertarEmpresa("U" + marca.toUpperCase(), "Prueba agente largo " + marca,
                null, null, null);
        plataforma.cambiarEstado(empresaId, EstadoEmpresa.ACTIVA);
        correo = "ua-" + marca + "@ejemplo.co";
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash, cambio_clave_req)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = 'ADMINISTRADOR'),
                        'Prueba', :correo, :hash, 0)
                """)
                .param("empresa", empresaId).param("correo", correo)
                .param("hash", Seguridad.derivar(CLAVE)).update();
    }

    @AfterEach
    void borrarLoQueCreo() {
        if (empresaId == null) {
            return;
        }
        jdbc.sql("DELETE FROM auditoria_accesos WHERE correo LIKE :patron OR origen = :origen")
                .param("patron", "%" + marca + "%").param("origen", "ua-" + marca).update();
        jdbc.sql("DELETE FROM sesiones WHERE usuario_id IN (SELECT usuario_id FROM usuarios WHERE empresa_id = :empresa)")
                .param("empresa", empresaId).update();
        jdbc.sql("DELETE FROM usuarios WHERE empresa_id = :empresa").param("empresa", empresaId).update();
        jdbc.sql("DELETE FROM empresas WHERE empresa_id = :empresa").param("empresa", empresaId).update();
    }

    @Test
    void ingresarConUnUserAgentDe300CaracteresAbreLaSesionYGuardaLos120Primeros() {
        String agente = "Mozilla/5.0 " + "x".repeat(288);

        ServicioAutenticacion.Ingreso ingreso = autenticacion.ingresar(correo, CLAVE, "127.0.0.1", agente);

        assertThat(ingreso.token()).isNotBlank();
        String guardado = jdbc.sql("""
                SELECT dispositivo FROM sesiones
                WHERE usuario_id = (SELECT usuario_id FROM usuarios WHERE correo = :correo)
                """).param("correo", correo).query(String.class).single();
        assertThat(guardado).isEqualTo(agente.substring(0, 120));
    }

    @Test
    void elLoginPorHttpConUnUserAgentDe300CaracteresResponde200() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header("User-Agent", "Mozilla/5.0 " + "x".repeat(288))
                        .content("{\"correo\":\"" + correo + "\",\"clave\":\"" + CLAVE + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void unCorreoQueAlBajarAMinusculasPasaDe120SeRechazaYQuedaAuditado() {
        // «İ» (U+0130) se alarga a dos caracteres al pasar a minúsculas: 70 de ellas son 140 y la columna admite 120.
        String largo = "İ".repeat(70) + "@ejemplo.co";
        String origen = "ua-" + marca;

        assertThrows(CredencialesInvalidasException.class,
                () -> autenticacion.ingresar(largo, CLAVE, origen, "JUnit"));

        Integer anotados = jdbc.sql("SELECT COUNT(*) FROM auditoria_accesos WHERE exitoso = 0 AND origen = :o AND motivo = 'USUARIO_INEXISTENTE'")
                .param("o", origen).query(Integer.class).single();
        assertThat(anotados).isEqualTo(1);
    }
}

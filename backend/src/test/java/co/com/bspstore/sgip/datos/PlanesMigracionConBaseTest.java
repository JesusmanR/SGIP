package co.com.bspstore.sgip.datos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.function.Executable;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La V55 contra el esquema real: la columna {@code suscripciones.plan} solo admite los tres planes, nace
 * en EMPRENDE y la empresa de la muestra quedó en PRO.
 *
 * Crea su propia empresa con suscripción para las pruebas de escritura y la borra al terminar; no toca la
 * empresa 1, solo la lee.
 */
@Tag("conBase")
@SpringBootTest
class PlanesMigracionConBaseTest {

    @Autowired RepositorioPlataforma plataforma;
    @Autowired JdbcClient jdbc;

    private Integer empresa;

    @BeforeEach
    void crearEmpresa() {
        String marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        empresa = plataforma.insertarEmpresa(new java.math.BigInteger(marca, 16).toString(),
                "Planes " + marca, null, null, null);
    }

    @AfterEach
    void borrarLoQueCreo() {
        jdbc.sql("DELETE FROM suscripciones WHERE empresa_id = :e").param("e", empresa).update();
        jdbc.sql("DELETE FROM empresas WHERE empresa_id = :e").param("e", empresa).update();
    }

    /**
     * Un CHECK violado llega como el error 3819 de MySQL, que Spring no traduce a una excepción de integridad
     * sino a {@link UncategorizedSQLException} (ver {@code CheckDeLaBaseConBaseTest}). Se comprueba también el
     * nombre de la restricción, entre comillas porque un nombre es prefijo de otro: así la prueba falla si el
     * rechazo lo da otra restricción y no la que la V55 acaba de crear.
     */
    private static void violaElCheck(String restriccion, Executable operacion) {
        UncategorizedSQLException e = assertThrows(UncategorizedSQLException.class, operacion);
        assertTrue(e.getMessage().contains("'" + restriccion + "'"),
                "debía violar " + restriccion + " pero dice: " + e.getMessage());
    }

    private void insertarSuscripcion(String plan) {
        jdbc.sql("""
                INSERT INTO suscripciones (empresa_id, plan, inicio_prueba, fin_prueba, estado)
                VALUES (:e, :plan, :inicio, :fin, 'PRUEBA')
                """)
                .param("e", empresa).param("plan", plan)
                .param("inicio", LocalDate.now()).param("fin", LocalDate.now().plusDays(30)).update();
    }

    private String planGuardado() {
        return jdbc.sql("SELECT plan FROM suscripciones WHERE empresa_id = :e")
                .param("e", empresa).query(String.class).single();
    }

    @Test
    void laEmpresaDeLaMuestraQuedaEnPro() {
        String plan = jdbc.sql("SELECT plan FROM suscripciones WHERE empresa_id = 1")
                .query(String.class).single();

        assertEquals("PRO", plan, "los planes que ya existían (OPERADOR) pasan a PRO");
    }

    @Test
    void unPlanViejoComoBasicoLoRechazaElCheck() {
        violaElCheck("ck_suscripciones_plan", () -> insertarSuscripcion("BASICO"));
    }

    @Test
    void sinPlanLaSuscripcionNaceEnEmprende() {
        jdbc.sql("""
                INSERT INTO suscripciones (empresa_id, inicio_prueba, fin_prueba, estado)
                VALUES (:e, :inicio, :fin, 'PRUEBA')
                """)
                .param("e", empresa)
                .param("inicio", LocalDate.now()).param("fin", LocalDate.now().plusDays(30)).update();

        assertEquals("EMPRENDE", planGuardado());
    }

    @Test
    void losTresPlanesSeAceptan() {
        for (String plan : new String[] {"EMPRENDE", "CRECE", "PRO"}) {
            jdbc.sql("DELETE FROM suscripciones WHERE empresa_id = :e").param("e", empresa).update();
            insertarSuscripcion(plan);
            assertEquals(plan, planGuardado());
        }
    }

    @Test
    void elPlanSolicitadoEsNuloPorOmisionYSoloAdmiteLosTresPlanes() {
        insertarSuscripcion("EMPRENDE");
        // query(String.class).single() no admite un NULL: se lee la fila y se mira la columna.
        assertNull(jdbc.sql("SELECT plan_solicitado FROM suscripciones WHERE empresa_id = :e")
                .param("e", empresa).query((fila, n) -> fila.getString("plan_solicitado")).list().get(0));

        jdbc.sql("UPDATE suscripciones SET plan_solicitado = 'PRO', plan_solicitado_en = NOW() WHERE empresa_id = :e")
                .param("e", empresa).update();

        violaElCheck("ck_suscripciones_plan_solicitado", () -> jdbc.sql(
                "UPDATE suscripciones SET plan_solicitado = 'XX' WHERE empresa_id = :e")
                .param("e", empresa).update());
    }

    /**
     * Las dos acciones nuevas de la bitácora las acepta el ENUM y las dos restricciones: el cambio de plan
     * exige valor anterior y las dos exigen empresa.
     */
    @Test
    void laBitacoraAceptaCambioYSolicitudDePlan() {
        String correo = "planes-" + UUID.randomUUID().toString().substring(0, 12) + "@ejemplo.co";
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash)
                VALUES (NULL, (SELECT rol_id FROM roles WHERE nombre = 'SUPER_ADMIN'),
                        'Plataforma', :correo, 'no-sirve-para-ingresar')
                """).param("correo", correo).update();
        Integer usuario = jdbc.sql("SELECT usuario_id FROM usuarios WHERE correo = :correo")
                .param("correo", correo).query(Integer.class).single();
        try {
            jdbc.sql("""
                    INSERT INTO auditoria_plataforma
                           (usuario_id, empresa_id, accion, entidad, referencia, valor_anterior, valor_nuevo)
                    VALUES (:u, :e, 'CAMBIO_PLAN', 'suscripciones', 'x', 'EMPRENDE', 'CRECE')
                    """).param("u", usuario).param("e", empresa).update();
            jdbc.sql("""
                    INSERT INTO auditoria_plataforma (usuario_id, empresa_id, accion, entidad, referencia, valor_nuevo)
                    VALUES (:u, :e, 'SOLICITUD_PLAN', 'suscripciones', 'x', 'PRO')
                    """).param("u", usuario).param("e", empresa).update();

            violaElCheck("ck_auditoria_plataforma_cambio", () -> jdbc.sql("""
                    INSERT INTO auditoria_plataforma (usuario_id, empresa_id, accion, entidad, referencia, valor_nuevo)
                    VALUES (:u, :e, 'CAMBIO_PLAN', 'suscripciones', 'x', 'PRO')
                    """).param("u", usuario).param("e", empresa).update());
            violaElCheck("ck_auditoria_plataforma_ambito", () -> jdbc.sql("""
                    INSERT INTO auditoria_plataforma (usuario_id, empresa_id, accion, entidad, referencia, valor_nuevo)
                    VALUES (:u, NULL, 'SOLICITUD_PLAN', 'suscripciones', 'x', 'PRO')
                    """).param("u", usuario).update());
        } finally {
            jdbc.sql("DELETE FROM auditoria_plataforma WHERE usuario_id = :u").param("u", usuario).update();
            jdbc.sql("DELETE FROM usuarios WHERE usuario_id = :u").param("u", usuario).update();
        }
    }
}

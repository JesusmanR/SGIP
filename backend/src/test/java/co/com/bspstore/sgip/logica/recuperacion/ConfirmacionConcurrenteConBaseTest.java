package co.com.bspstore.sgip.logica.recuperacion;

import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.CodigoDeRecuperacionInvalidoException;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.util.Hoy;
import co.com.bspstore.sgip.util.Seguridad;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Dos confirmaciones del mismo código a la vez (RF-65, §5.4 de la spec): se ordenan con el
 * {@code FOR UPDATE} de la fila del usuario y del código, y exactamente una gana.
 *
 * Llama al servicio directo, desde dos hilos que salen juntos de un {@code CyclicBarrier}: lo que
 * se comprueba es el estado final de la base, no la ruta HTTP. Se repite por rondas para que un
 * orden de ejecución con suerte no esconda una carrera.
 *
 * Necesita la base con el esquema aplicado: se excluye sin ella con {@code -DexcludedGroups=conBase}.
 */
@Tag("conBase")
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
class ConfirmacionConcurrenteConBaseTest {

    @TestConfiguration
    static class Reemplazos {
        @Bean(name = "reloj")
        ConfirmacionConBaseTest.RelojAjustable reloj() {
            return new ConfirmacionConBaseTest.RelojAjustable();
        }

        @Bean(name = "enviadorDeCorreo")
        ConfirmacionConBaseTest.EnviadorFalso enviadorDeCorreo() {
            return new ConfirmacionConBaseTest.EnviadorFalso();
        }
    }

    private static final String CLAVE_VIEJA = "ClaveVieja2026";
    private static final String CODIGO = "615243";
    private static final int RONDAS = 4;

    @Autowired ServicioRecuperacion servicio;
    @Autowired RepositorioCodigosRecuperacion codigos;
    @Autowired ConfirmacionConBaseTest.RelojAjustable reloj;
    @Autowired ConfirmacionConBaseTest.EnviadorFalso enviador;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired JdbcClient jdbc;

    private String marca;
    private Integer empresaId;
    private Integer usuarioId;
    private String correo;
    private String origen;

    @BeforeEach
    void prepararDatosPropios() {
        reloj.fijar(Instant.now());
        enviador.enviados.clear();
        enviador.fallo = null;
        marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toLowerCase();
        empresaId = plataforma.insertarEmpresa("K" + marca.toUpperCase(), "Prueba concurrente " + marca,
                null, null, null);
        plataforma.cambiarEstado(empresaId, EstadoEmpresa.ACTIVA);
        correo = "rec4c-" + marca + "@ejemplo.co";
        origen = "t4c-" + marca;
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash, cambio_clave_req)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = 'ADMINISTRADOR'),
                        'Prueba', :correo, :hash, 1)
                """)
                .param("empresa", empresaId).param("correo", correo)
                .param("hash", Seguridad.derivar(CLAVE_VIEJA)).update();
        usuarioId = jdbc.sql("SELECT usuario_id FROM usuarios WHERE correo = :correo")
                .param("correo", correo).query(Integer.class).single();
    }

    @AfterEach
    void borrarLoQueCreo() {
        if (empresaId == null) {
            return;
        }
        jdbc.sql("DELETE FROM auditoria_accesos WHERE correo LIKE :patron OR origen LIKE :origen")
                .param("patron", "%" + marca + "%").param("origen", "%" + marca + "%").update();
        jdbc.sql("DELETE FROM usuarios WHERE empresa_id = :empresa").param("empresa", empresaId).update();
        jdbc.sql("DELETE FROM empresas WHERE empresa_id = :empresa").param("empresa", empresaId).update();
    }

    private LocalDateTime ahora() {
        return Hoy.ahora(reloj);
    }

    private long darCodigo(String codigo) {
        return codigos.crear(usuarioId, Seguridad.derivar(codigo), ahora(), ahora().plusMinutes(15), origen);
    }

    /** Lanza las tareas a la vez y devuelve true por cada una que terminó bien y false por cada 400. */
    private List<Boolean> aLaVez(List<Callable<Void>> tareas) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(tareas.size());
        ExecutorService hilos = Executors.newFixedThreadPool(tareas.size());
        try {
            List<Future<Boolean>> futuros = new ArrayList<>();
            for (Callable<Void> tarea : tareas) {
                futuros.add(hilos.submit(() -> {
                    salida.await(30, TimeUnit.SECONDS);
                    try {
                        tarea.call();
                        return true;
                    } catch (CodigoDeRecuperacionInvalidoException e) {
                        return false;
                    }
                }));
            }
            List<Boolean> resultados = new ArrayList<>();
            for (Future<Boolean> futuro : futuros) {
                resultados.add(futuro.get(90, TimeUnit.SECONDS));
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
        }
    }

    private String claveGuardada() {
        return jdbc.sql("SELECT clave_hash FROM usuarios WHERE usuario_id = :id")
                .param("id", usuarioId).query(String.class).single();
    }

    @Test
    void dosCorrectas() throws Exception {
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            long codigoId = darCodigo(CODIGO);
            int avisosAntes = enviador.enviados.size();
            String claveUno = "GanadoraUno" + ronda + "Aa";
            String claveDos = "GanadoraDos" + ronda + "Bb";

            List<Boolean> resultados = aLaVez(List.of(
                    () -> {
                        servicio.confirmar(correo, CODIGO, claveUno, origen);
                        return null;
                    },
                    () -> {
                        servicio.confirmar(correo, CODIGO, claveDos, origen);
                        return null;
                    }));

            // Exactamente una da 200 y la otra 400.
            assertThat(resultados).as("ronda %d", ronda).containsExactlyInAnyOrder(true, false);
            // La contraseña final es la de la ganadora, y no la de la otra.
            String ganadora = resultados.get(0) ? claveUno : claveDos;
            String perdedora = resultados.get(0) ? claveDos : claveUno;
            assertThat(Seguridad.verificar(ganadora, claveGuardada())).as("ronda %d: la ganadora", ronda).isTrue();
            assertThat(Seguridad.verificar(perdedora, claveGuardada())).as("ronda %d: la perdedora", ronda).isFalse();
            // Una sola vez usado, un solo aviso, una fila de éxito y una de rechazo.
            assertThat(jdbc.sql("SELECT usado_en FROM codigos_recuperacion WHERE codigo_id = :id")
                    .param("id", codigoId).query(Object.class).single()).isNotNull();
            assertThat(enviador.enviados.size() - avisosAntes).isEqualTo(1);
        }
        assertThat(jdbc.sql("SELECT COUNT(*) FROM auditoria_accesos WHERE correo = :correo "
                        + "AND motivo = 'RECUPERACION_EXITOSA'").param("correo", correo)
                .query(Integer.class).single()).isEqualTo(RONDAS);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM auditoria_accesos WHERE correo = :correo "
                        + "AND motivo = 'RECUPERACION_CODIGO_INVALIDO'").param("correo", correo)
                .query(Integer.class).single()).isEqualTo(RONDAS);
    }

    @Test
    void dosErradasSumanDosIntentosYNingunoSePisa() throws Exception {
        long codigoId = darCodigo(CODIGO);

        List<Boolean> resultados = aLaVez(List.of(
                () -> {
                    servicio.confirmar(correo, "000001", "ClaveNueva2026", origen);
                    return null;
                },
                () -> {
                    servicio.confirmar(correo, "000002", "ClaveNueva2026", origen);
                    return null;
                }));

        assertThat(resultados).containsExactly(false, false);
        assertThat(jdbc.sql("SELECT intentos FROM codigos_recuperacion WHERE codigo_id = :id")
                .param("id", codigoId).query(Integer.class).single()).isEqualTo(2);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM auditoria_accesos WHERE correo = :correo "
                        + "AND motivo = 'RECUPERACION_CODIGO_INVALIDO'").param("correo", correo)
                .query(Integer.class).single()).isEqualTo(2);
        assertThat(Seguridad.verificar(CLAVE_VIEJA, claveGuardada())).isTrue();
    }

    @Test
    void unaCorrectaYUnaErradaALaVezDejanUnSoloGanador() throws Exception {
        long codigoId = darCodigo(CODIGO);

        List<Boolean> resultados = aLaVez(List.of(
                () -> {
                    servicio.confirmar(correo, CODIGO, "ClaveGanadora2026", origen);
                    return null;
                },
                () -> {
                    servicio.confirmar(correo, "000009", "ClavePerdedora2026", origen);
                    return null;
                }));

        // La correcta gana siempre: la errada no gasta el código ni le quita el turno.
        assertThat(resultados).containsExactly(true, false);
        assertThat(Seguridad.verificar("ClaveGanadora2026", claveGuardada())).isTrue();
        assertThat(jdbc.sql("SELECT usado_en FROM codigos_recuperacion WHERE codigo_id = :id")
                .param("id", codigoId).query(Object.class).single()).isNotNull();
        assertThat(enviador.enviados).hasSize(1);
    }
}

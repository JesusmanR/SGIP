package co.com.bspstore.sgip.logica.recuperacion;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.correo.EnviadorDeCorreo;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.util.Hoy;
import co.com.bspstore.sgip.util.Seguridad;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La confirmación del código de recuperación (RF-65, §5.4 de la spec), de punta a punta contra la
 * base real: la petición HTTP, la cadena de seguridad, el servicio y la bitácora.
 *
 * El reloj de la aplicación es uno ajustable que arranca en el instante real: la {@code fecha} de la
 * bitácora la pone la base con su propia hora y los conteos la comparan con la del reloj. Las filas de
 * la bitácora que arman los casos de tope llevan su fecha explícita, coherente con {@code Hoy.ahora}.
 * Lo que cada caso escribió se lee con otra conexión, después de la llamada: así se comprueba que
 * quedó confirmado aunque la respuesta fuera un 400.
 *
 * Necesita la base con el esquema aplicado: se excluye sin ella con {@code -DexcludedGroups=conBase}.
 * Crea su propia empresa y usuarios y los borra al terminar.
 */
@Tag("conBase")
@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
class ConfirmacionConBaseTest {

    static final String CONFIRMAR = "/api/v1/auth/recuperacion/confirmar";
    static final String CLAVE_VIEJA = "ClaveVieja2026";
    static final String CLAVE_NUEVA = "ClaveNueva2026";
    static final String CODIGO = "483920";
    static final String DETALLE = "El código no es válido o ya venció. Pide uno nuevo.";
    private static final Pattern AVISO = Pattern.compile(
            "Tu contraseña de SGIP se cambió el (\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2})\\. "
                    + "Si no fuiste tú, avisa de inmediato al administrador de tu empresa\\.");

    /** Un reloj que se puede mover; en la zona de Bogotá, como la hora de pared de la base. */
    static final class RelojAjustable extends Clock {
        private volatile Instant instante = Instant.now();

        void fijar(Instant nuevo) {
            instante = nuevo;
        }

        void avanzar(Duration cuanto) {
            instante = instante.plus(cuanto);
        }

        @Override
        public ZoneId getZone() {
            return Hoy.ZONA;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return Clock.fixed(instante, zona);
        }

        @Override
        public Instant instant() {
            return instante;
        }
    }

    record Correo(String destino, String asunto, String texto) {}

    static final class EnviadorFalso implements EnviadorDeCorreo {
        final List<Correo> enviados = new CopyOnWriteArrayList<>();
        volatile RuntimeException fallo;

        @Override
        public void enviar(String destino, String asunto, String texto) {
            if (fallo != null) {
                throw fallo;
            }
            enviados.add(new Correo(destino, asunto, texto));
        }
    }

    @TestConfiguration
    static class Reemplazos {
        @Bean(name = "reloj")
        RelojAjustable reloj() {
            return new RelojAjustable();
        }

        @Bean(name = "enviadorDeCorreo")
        EnviadorFalso enviadorDeCorreo() {
            return new EnviadorFalso();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ServicioRecuperacion servicio;
    @Autowired ServicioSesion sesiones;
    @Autowired RepositorioCodigosRecuperacion codigos;
    @Autowired UsuarioRepositorio usuarios;
    @Autowired RelojAjustable reloj;
    @Autowired EnviadorFalso enviador;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired JdbcClient jdbc;
    @Autowired PlatformTransactionManager transacciones;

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
        empresaId = plataforma.insertarEmpresa("C" + marca.toUpperCase(), "Prueba confirmar " + marca,
                null, null, null);
        plataforma.cambiarEstado(empresaId, EstadoEmpresa.ACTIVA);
        correo = "rec4-" + marca + "@ejemplo.co";
        origen = "t4-" + marca;
        usuarioId = insertarUsuario(correo, true);
    }

    @AfterEach
    void borrarLoQueCreo() {
        if (empresaId == null) {
            return;
        }
        jdbc.sql("DELETE FROM auditoria_accesos WHERE correo LIKE :patron OR origen LIKE :origen")
                .param("patron", "%" + marca + "%").param("origen", "%" + marca + "%").update();
        // Los códigos y las sesiones se borran con su usuario (ON DELETE CASCADE).
        jdbc.sql("DELETE FROM usuarios WHERE empresa_id = :empresa").param("empresa", empresaId).update();
        jdbc.sql("DELETE FROM empresas WHERE empresa_id = :empresa").param("empresa", empresaId).update();
    }

    // ---------------------------------------------------------------- ayudas

    /** Un usuario bloqueado, con el cambio de clave pendiente y la contraseña vieja. */
    private Integer insertarUsuario(String correoDelUsuario, boolean activo) {
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash, activo, bloqueado,
                                      bloqueado_en, intentos_fallidos, cambio_clave_req)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = 'ADMINISTRADOR'),
                        'Prueba', :correo, :hash, :activo, 1, NOW(), 5, 1)
                """)
                .param("empresa", empresaId)
                .param("correo", correoDelUsuario)
                .param("hash", Seguridad.derivar(CLAVE_VIEJA))
                .param("activo", activo)
                .update();
        return jdbc.sql("SELECT usuario_id FROM usuarios WHERE correo = :correo")
                .param("correo", correoDelUsuario).query(Integer.class).single();
    }

    private LocalDateTime ahora() {
        return Hoy.ahora(reloj);
    }

    /** Deja un código vigente para el usuario, como lo dejaría la solicitud, y devuelve su id. */
    private long darCodigo(String codigo) {
        return codigos.crear(usuarioId, Seguridad.derivar(codigo), ahora(), ahora().plusMinutes(15), origen);
    }

    private ResultActions confirmar(String correoDelCuerpo, String codigo, String nueva) throws Exception {
        return confirmarDesde(origen, correoDelCuerpo, codigo, nueva);
    }

    private ResultActions confirmarDesde(String deOrigen, String correoDelCuerpo, String codigo, String nueva)
            throws Exception {
        String cuerpo = "{\"correo\":\"" + correoDelCuerpo + "\",\"codigo\":\"" + codigo
                + "\",\"nueva\":\"" + nueva + "\"}";
        return mvc.perform(post(CONFIRMAR).contentType(MediaType.APPLICATION_JSON).content(cuerpo)
                .with(request -> {
                    request.setRemoteAddr(deOrigen);
                    return request;
                }));
    }

    private void esperar400(ResultActions respuesta) throws Exception {
        respuesta.andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(DETALLE));
    }

    private String claveGuardada() {
        return jdbc.sql("SELECT clave_hash FROM usuarios WHERE usuario_id = :id")
                .param("id", usuarioId).query(String.class).single();
    }

    private void claveSinCambios() {
        assertThat(Seguridad.verificar(CLAVE_VIEJA, claveGuardada())).as("sigue la contraseña vieja").isTrue();
        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isFalse();
    }

    private Map<String, Object> usuarioEnBase() {
        return jdbc.sql("SELECT bloqueado, intentos_fallidos, cambio_clave_req FROM usuarios WHERE usuario_id = :id")
                .param("id", usuarioId).query().singleRow();
    }

    private Map<String, Object> codigoEnBase(long id) {
        return jdbc.sql("SELECT usado_en, intentos FROM codigos_recuperacion WHERE codigo_id = :id")
                .param("id", id).query().singleRow();
    }

    private List<Map<String, Object>> auditoriaDeRecuperacion(String correoAuditado) {
        return jdbc.sql("SELECT usuario_id, correo, exitoso, motivo, origen FROM auditoria_accesos "
                        + "WHERE correo = :correo AND motivo LIKE 'RECUPERACION!_%' ESCAPE '!' ORDER BY acceso_id")
                .param("correo", correoAuditado).query().listOfRows();
    }

    private long filasDeMotivo(String motivo) {
        return auditoriaDeRecuperacion(correo).stream().filter(f -> motivo.equals(f.get("motivo"))).count();
    }

    private void bitacora(String motivo, LocalDateTime fecha) {
        jdbc.sql("""
                INSERT INTO auditoria_accesos (usuario_id, correo, exitoso, motivo, origen, fecha)
                VALUES (:usuario, :correo, 0, :motivo, :origen, :fecha)
                """)
                .param("usuario", usuarioId).param("correo", correo).param("motivo", motivo)
                .param("origen", "ant-" + marca).param("fecha", fecha).update();
    }

    private static int entero(Object valor) {
        return valor instanceof Boolean b ? (b ? 1 : 0) : ((Number) valor).intValue();
    }

    private String abrirSesion(String nombre) {
        String token = nombre + "-" + marca;
        jdbc.sql("""
                INSERT INTO sesiones (usuario_id, token_hash, inicio, ultima_actividad, expira)
                VALUES (:usuario, :hash, NOW(), NOW(), DATE_ADD(NOW(), INTERVAL 30 MINUTE))
                """)
                .param("usuario", usuarioId).param("hash", Seguridad.hashToken(token)).update();
        return token;
    }

    // ----------------------------------------------------------- el camino feliz

    @Test
    void correctoCambiaDesbloqueaYCierra() throws Exception {
        long codigoId = darCodigo(CODIGO);
        String sesionUno = abrirSesion("uno");
        String sesionDos = abrirSesion("dos");
        assertThat(sesiones.validarSinRenovar(sesionUno)).as("la sesión vale antes de confirmar").isPresent();

        confirmar(correo, CODIGO, CLAVE_NUEVA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value("Listo. Ya puedes entrar con tu contraseña nueva."))
                .andExpect(jsonPath("$.length()").value(1));

        // La contraseña es la nueva y la vieja ya no sirve.
        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
        assertThat(Seguridad.verificar(CLAVE_VIEJA, claveGuardada())).isFalse();
        // La cuenta queda desbloqueada y sin la obligación de cambiar la clave.
        Map<String, Object> usuario = usuarioEnBase();
        assertThat(entero(usuario.get("bloqueado"))).isZero();
        assertThat(entero(usuario.get("intentos_fallidos"))).isZero();
        assertThat(entero(usuario.get("cambio_clave_req"))).isZero();
        // El código queda usado.
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNotNull();
        // Todas las sesiones anteriores se cerraron: ninguna vale y las dos filas quedan cerradas.
        assertThat(sesiones.validarSinRenovar(sesionUno)).isEmpty();
        assertThat(sesiones.validarSinRenovar(sesionDos)).isEmpty();
        mvc.perform(get("/api/v1/usuarios").header("Authorization", "Bearer " + sesionUno))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.sql("SELECT COUNT(*) FROM sesiones WHERE usuario_id = :id AND cerrada = 0")
                .param("id", usuarioId).query(Integer.class).single()).isZero();
        // Una fila de bitácora, con éxito, con el usuario y el origen.
        List<Map<String, Object>> filas = auditoriaDeRecuperacion(correo);
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("motivo")).isEqualTo("RECUPERACION_EXITOSA");
        assertThat(entero(filas.get(0).get("exitoso"))).isEqualTo(1);
        assertThat(filas.get(0).get("usuario_id")).isEqualTo(usuarioId);
        assertThat(filas.get(0).get("origen")).isEqualTo(origen);
        // Sale el aviso del cambio, al correo del usuario.
        assertThat(enviador.enviados).hasSize(1);
        assertThat(enviador.enviados.get(0).destino()).isEqualTo(correo);
        assertThat(AVISO.matcher(enviador.enviados.get(0).texto()).matches())
                .as("el texto: %s", enviador.enviados.get(0).texto()).isTrue();

        // Se ingresa con la nueva; con la vieja no. La confirmación no inició sesión por sí sola.
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"clave\":\"" + CLAVE_NUEVA + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correo\":\"" + correo + "\",\"clave\":\"" + CLAVE_VIEJA + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void elAvisoLlevaLaFechaYLaHoraDeBogota() throws Exception {
        // 15:00 UTC son las 10:00 en Bogotá: el aviso dice la hora de pared de Bogotá, no la de la JVM.
        reloj.fijar(Instant.parse("2026-11-26T15:00:00Z"));
        darCodigo(CODIGO);

        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());

        var m = AVISO.matcher(enviador.enviados.get(0).texto());
        assertThat(m.matches()).isTrue();
        assertThat(m.group(1)).isEqualTo("26/11/2026 10:00");
    }

    @Test
    void correoConMayusculas() throws Exception {
        darCodigo(CODIGO);

        confirmar("  " + correo.toUpperCase() + " ", CODIGO, CLAVE_NUEVA).andExpect(status().isOk());

        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
        assertThat(enviador.enviados).hasSize(1);
        // La bitácora guarda el correo normalizado.
        assertThat(auditoriaDeRecuperacion(correo)).hasSize(1);
    }

    @Test
    void elCodigoConEspaciosAlrededorTambienSirve() throws Exception {
        darCodigo(CODIGO);

        confirmar(correo, " " + CODIGO + " ", CLAVE_NUEVA).andExpect(status().isOk());

        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
    }

    // -------------------------------------------------------------- los rechazos

    @Test
    void mismoCodigoOtraVez() throws Exception {
        darCodigo(CODIGO);
        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());

        esperar400(confirmar(correo, CODIGO, "OtraClave2026Mas"));

        // La contraseña es la primera: la segunda no la cambió.
        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
        assertThat(enviador.enviados).hasSize(1);
    }

    @Test
    void vencido() throws Exception {
        long codigoId = darCodigo(CODIGO);
        reloj.avanzar(Duration.ofMinutes(15).plusSeconds(1));

        esperar400(confirmar(correo, CODIGO, CLAVE_NUEVA));

        claveSinCambios();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(enviador.enviados).isEmpty();
        assertThat(filasDeMotivo("RECUPERACION_CODIGO_INVALIDO")).isEqualTo(1);
    }

    @Test
    void errado() throws Exception {
        long codigoId = darCodigo(CODIGO);

        esperar400(confirmar(correo, "000000", CLAVE_NUEVA));

        // Lo leído aquí es lo que otra conexión ve ya confirmado: el 400 no revirtió el intento ni la bitácora.
        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isEqualTo(1);
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        List<Map<String, Object>> filas = auditoriaDeRecuperacion(correo);
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("motivo")).isEqualTo("RECUPERACION_CODIGO_INVALIDO");
        assertThat(entero(filas.get(0).get("exitoso"))).isZero();
        assertThat(filas.get(0).get("usuario_id")).isEqualTo(usuarioId);
        assertThat(filas.get(0).get("origen")).isEqualTo(origen);
        claveSinCambios();
        assertThat(enviador.enviados).isEmpty();
        // La cuenta sigue como estaba: un código errado no toca el bloqueo.
        assertThat(entero(usuarioEnBase().get("bloqueado"))).isEqualTo(1);
    }

    @Test
    void despuesDeUnErradoElCorrectoTodaviaSirve() throws Exception {
        darCodigo(CODIGO);
        esperar400(confirmar(correo, "000000", CLAVE_NUEVA));

        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());

        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
    }

    @Test
    void quintoErrorAgota() throws Exception {
        long codigoId = darCodigo(CODIGO);
        for (int i = 0; i < 5; i++) {
            esperar400(confirmar(correo, "00000" + i, CLAVE_NUEVA));
        }
        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isEqualTo(5);

        // El código correcto ya no sirve, y rechazarlo por agotado no suma otro intento.
        esperar400(confirmar(correo, CODIGO, CLAVE_NUEVA));

        claveSinCambios();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isEqualTo(5);
        assertThat(enviador.enviados).isEmpty();
        assertThat(filasDeMotivo("RECUPERACION_CODIGO_INVALIDO")).isEqualTo(6);
    }

    @Test
    void diezFallos24h() throws Exception {
        for (int i = 0; i < 10; i++) {
            bitacora("RECUPERACION_CODIGO_INVALIDO", ahora().minusHours(1));
        }
        long codigoId = darCodigo(CODIGO);

        esperar400(confirmar(correo, CODIGO, CLAVE_NUEVA));

        claveSinCambios();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isZero();
        assertThat(enviador.enviados).isEmpty();
    }

    @Test
    void nueveFallosEn24hTodaviaPasan() throws Exception {
        for (int i = 0; i < 9; i++) {
            bitacora("RECUPERACION_CODIGO_INVALIDO", ahora().minusHours(1));
        }
        darCodigo(CODIGO);

        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());

        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
    }

    @Test
    void losFallosDeHaceMasDe24HorasNoCuentan() throws Exception {
        for (int i = 0; i < 10; i++) {
            bitacora("RECUPERACION_CODIGO_INVALIDO", ahora().minusHours(24).minusMinutes(1));
        }
        darCodigo(CODIGO);

        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());
    }

    @Test
    void inactivoEntrePedirYConfirmar() throws Exception {
        long codigoId = darCodigo(CODIGO);
        jdbc.sql("UPDATE usuarios SET activo = 0 WHERE usuario_id = :id").param("id", usuarioId).update();

        esperar400(confirmar(correo, CODIGO, CLAVE_NUEVA));

        claveSinCambios();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(enviador.enviados).isEmpty();
        assertThat(filasDeMotivo("RECUPERACION_CODIGO_INVALIDO")).isEqualTo(1);
    }

    @Test
    void sinCodigoVigente() throws Exception {
        esperar400(confirmar(correo, CODIGO, CLAVE_NUEVA));

        claveSinCambios();
        assertThat(filasDeMotivo("RECUPERACION_CODIGO_INVALIDO")).isEqualTo(1);
    }

    @Test
    void correoInexistenteDejaFilaSinUsuario() throws Exception {
        String otro = "rec4-nadie-" + marca + "@ejemplo.co";

        esperar400(confirmar(otro, CODIGO, CLAVE_NUEVA));

        List<Map<String, Object>> filas = auditoriaDeRecuperacion(otro);
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("motivo")).isEqualTo("RECUPERACION_CODIGO_INVALIDO");
        assertThat(filas.get(0).get("usuario_id")).isNull();
        assertThat(entero(filas.get(0).get("exitoso"))).isZero();
    }

    @Test
    void unNuevoCodigoReemplazaAlAnterior() throws Exception {
        // Pedir otro código deja vigente solo al último: el primero ya no sirve.
        long primero = darCodigo("111111");
        codigos.invalidarVigentes(usuarioId, ahora());
        darCodigo(CODIGO);

        esperar400(confirmar(correo, "111111", CLAVE_NUEVA));
        claveSinCambios();
        assertThat(codigoEnBase(primero).get("usado_en")).isNotNull();

        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());
    }

    @Test
    void todasLasRamasDeRechazoDanLaMismaRespuesta() throws Exception {
        // Quien sondea no distingue entre un correo que no existe, una cuenta inactiva, un código errado,
        // vencido, agotado o ausente: el cuerpo es idéntico.
        Set<String> cuerpos = new HashSet<>();

        cuerpos.add(confirmar("rec4-nadie-" + marca + "@ejemplo.co", CODIGO, CLAVE_NUEVA)
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString());
        cuerpos.add(confirmar(correo, CODIGO, CLAVE_NUEVA)  // sin código vigente
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString());
        darCodigo(CODIGO);
        cuerpos.add(confirmar(correo, "000000", CLAVE_NUEVA)  // errado
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString());
        reloj.avanzar(Duration.ofMinutes(16));
        cuerpos.add(confirmar(correo, CODIGO, CLAVE_NUEVA)  // vencido
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString());
        jdbc.sql("UPDATE usuarios SET activo = 0 WHERE usuario_id = :id").param("id", usuarioId).update();
        cuerpos.add(confirmar(correo, CODIGO, CLAVE_NUEVA)  // inactivo
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString());

        assertThat(cuerpos).hasSize(1);
        assertThat(cuerpos.iterator().next()).contains(DETALLE);
    }

    @Test
    void claveCorta() throws Exception {
        long codigoId = darCodigo(CODIGO);

        confirmar(correo, CODIGO, "Corta12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La contraseña nueva debe tener al menos 8 caracteres."));

        // No tocó el código: ni intento, ni uso, ni fila de bitácora. Y sigue sirviendo.
        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isZero();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(auditoriaDeRecuperacion(correo)).isEmpty();
        claveSinCambios();
        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());
    }

    @Test
    void claveCortaConCorreoInexistenteDaLoMismoQueConUnoReal() throws Exception {
        // La longitud se valida antes de buscar nada: no revela si el correo existe.
        confirmar("rec4-nadie-" + marca + "@ejemplo.co", CODIGO, "Corta12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La contraseña nueva debe tener al menos 8 caracteres."));
    }

    @Test
    void elOrigenSeRecortaA60ComoEnLaSolicitud() throws Exception {
        String largo = ("t4-" + marca + "-").repeat(8);
        darCodigo(CODIGO);

        esperar400(confirmarDesde(largo, correo, "000000", CLAVE_NUEVA));

        List<Map<String, Object>> filas = auditoriaDeRecuperacion(correo);
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("origen")).isEqualTo(ServicioRecuperacion.recortarOrigen(largo));
        assertThat((String) filas.get(0).get("origen")).hasSize(60);
        // Y cuenta para el tope por IP de la solicitud, que busca por ese mismo valor.
        assertThat(codigos.contarSolicitudesDesdeOrigen(ServicioRecuperacion.recortarOrigen(largo),
                ahora().minusHours(1))).isEqualTo(1);
        jdbc.sql("DELETE FROM auditoria_accesos WHERE origen = :origen")
                .param("origen", ServicioRecuperacion.recortarOrigen(largo)).update();
    }

    // ------------------------------------------- el correo de aviso y la transacción

    @Test
    void siLaTransaccionRevierteNoSaleElAvisoNiQuedaElCambio() {
        darCodigo(CODIGO);

        new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            servicio.confirmar(correo, CODIGO, CLAVE_NUEVA, origen);
            assertThat(enviador.enviados).as("antes del commit no sale nada").isEmpty();
            estado.setRollbackOnly();
        });

        assertThat(enviador.enviados).isEmpty();
        claveSinCambios();
        assertThat(entero(usuarioEnBase().get("bloqueado"))).isEqualTo(1);
    }

    @Test
    void unFalloDelEnvioNoCambiaLaRespuestaNiDeshaceElCambio() throws Exception {
        darCodigo(CODIGO);
        enviador.fallo = new IllegalStateException("el servidor de correo no responde");

        confirmar(correo, CODIGO, CLAVE_NUEVA).andExpect(status().isOk());

        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
    }

    // ------------------------------------------------------------------- los logs

    @Test
    void ningunLogLlevaElCodigoLaContrasenaNiElCorreo() throws Exception {
        String claveDistintiva = "Distintiva2026Zeta";
        Logger raiz = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> eventos = new ListAppender<>();
        eventos.start();
        raiz.addAppender(eventos);
        Level anterior = raiz.getLevel();
        raiz.setLevel(Level.ALL);
        try {
            darCodigo(CODIGO);
            esperar400(confirmar(correo, "917263", claveDistintiva));
            esperar400(confirmar("rec4-nadie-" + marca + "@ejemplo.co", "917263", claveDistintiva));
            confirmar(correo, CODIGO, claveDistintiva).andExpect(status().isOk());
            enviador.fallo = new IllegalStateException("fallo con " + correo + " y " + CODIGO);
            darCodigo("555000");
            confirmar(correo, "555000", claveDistintiva).andExpect(status().isOk());
        } finally {
            raiz.detachAppender(eventos);
            raiz.setLevel(anterior);
            eventos.stop();
        }

        StringBuilder log = new StringBuilder();
        for (ILoggingEvent e : eventos.list) {
            String origenDelLog = e.getLoggerName();
            if (origenDelLog.startsWith("co.com.bspstore") || origenDelLog.startsWith("org.springframework.transaction")
                    || origenDelLog.startsWith("org.springframework.web")
                    || origenDelLog.startsWith("org.springframework.security")) {
                log.append(e.getFormattedMessage()).append('\n');
                if (e.getThrowableProxy() != null) {
                    log.append(e.getThrowableProxy().getMessage()).append('\n');
                }
            }
        }
        assertThat(log.toString()).doesNotContain(CODIGO).doesNotContain("917263").doesNotContain("555000")
                .doesNotContain(claveDistintiva).doesNotContain(correo);
    }

    // ------------------------------------- lo que otro confirma mientras la confirmación espera

    /**
     * Una transacción ajena toma la fila del usuario; la confirmación entra y espera el turno;
     * mientras espera, la ajena hace {@code cambio} y confirma. Devuelve el estado HTTP que dio la
     * confirmación, que sigue su camino cuando la ajena suelta la fila.
     */
    private int confirmarMientrasOtroCambia(Runnable cambio) throws Exception {
        ExecutorService hilo = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> respuesta = new TransactionTemplate(transacciones).execute(estado -> {
                usuarios.bloquearPorCorreo(correo);
                Future<Integer> enEspera = hilo.submit(() -> confirmar(correo, CODIGO, CLAVE_NUEVA)
                        .andReturn().getResponse().getStatus());
                esperarQueAlguienEsperaUnBloqueo();
                cambio.run();
                return enEspera;
            });
            return respuesta.get(60, TimeUnit.SECONDS);
        } finally {
            hilo.shutdownNow();
        }
    }

    @Test
    void laConfirmacionQueEsperaSuTurnoVeLosFallosQueSeConfirmaronMientrasEsperaba() throws Exception {
        // Nueve fallos y un código correcto. Mientras la confirmación espera el turno, la otra confirma
        // el décimo fallo. Al entrar debe verlo y rechazar aunque el código sea el correcto.
        for (int i = 0; i < 9; i++) {
            bitacora("RECUPERACION_CODIGO_INVALIDO", ahora().minusHours(1));
        }
        darCodigo(CODIGO);

        int estado = confirmarMientrasOtroCambia(
                () -> bitacora("RECUPERACION_CODIGO_INVALIDO", ahora().minusMinutes(5)));

        assertThat(estado).isEqualTo(400);
        claveSinCambios();
    }

    @Test
    void laCuentaQueSeDesactivaMientrasLaConfirmacionEsperaNoCambiaDeClave() throws Exception {
        // La confirmación no puede decidir con la foto de antes de esperar: si otra transacción
        // desactiva la cuenta y confirma, la contraseña de una cuenta inactiva no se cambia.
        long codigoId = darCodigo(CODIGO);

        int estado = confirmarMientrasOtroCambia(() ->
                jdbc.sql("UPDATE usuarios SET activo = 0 WHERE usuario_id = :id").param("id", usuarioId).update());

        assertThat(estado).isEqualTo(400);
        claveSinCambios();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(enviador.enviados).isEmpty();
    }

    @Test
    void elBloqueoQueLlegaMientrasLaConfirmacionEsperaSeLevantaIgual() throws Exception {
        // La cuenta estaba sin bloquear cuando la confirmación leyó por primera vez; mientras espera,
        // un ingreso fallido la bloquea y confirma. Al terminar la cuenta debe quedar desbloqueada:
        // con la foto vieja (bloqueado = 0), desbloquear() no escribiría nada y el bloqueo seguiría.
        jdbc.sql("UPDATE usuarios SET bloqueado = 0, bloqueado_en = NULL, intentos_fallidos = 0 "
                + "WHERE usuario_id = :id").param("id", usuarioId).update();
        darCodigo(CODIGO);

        int estado = confirmarMientrasOtroCambia(() ->
                jdbc.sql("UPDATE usuarios SET bloqueado = 1, bloqueado_en = NOW(), intentos_fallidos = 5 "
                        + "WHERE usuario_id = :id").param("id", usuarioId).update());

        assertThat(estado).isEqualTo(200);
        Map<String, Object> usuario = usuarioEnBase();
        assertThat(entero(usuario.get("bloqueado"))).isZero();
        assertThat(entero(usuario.get("intentos_fallidos"))).isZero();
        assertThat(Seguridad.verificar(CLAVE_NUEVA, claveGuardada())).isTrue();
    }

    // ------------------------------------------------------------- los topes de largo

    @Test
    void unaClaveNuevaDeMasDe100CaracteresSeRechazaSinTocarElCodigo() throws Exception {
        long codigoId = darCodigo(CODIGO);

        confirmar(correo, CODIGO, "a".repeat(101))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La contraseña nueva no puede pasar de 100 caracteres."));

        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isZero();
        assertThat(codigoEnBase(codigoId).get("usado_en")).isNull();
        assertThat(auditoriaDeRecuperacion(correo)).isEmpty();
    }

    @Test
    void unCodigoDeMasDeSeisCaracteresEsUnCodigoErrado() throws Exception {
        long codigoId = darCodigo(CODIGO);

        esperar400(confirmar(correo, CODIGO + "1", CLAVE_NUEVA));

        assertThat(entero(codigoEnBase(codigoId).get("intentos"))).isEqualTo(1);
        assertThat(filasDeMotivo("RECUPERACION_CODIGO_INVALIDO")).isEqualTo(1);
        claveSinCambios();
    }

    private void esperarQueAlguienEsperaUnBloqueo() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < limite) {
            Integer esperando = jdbc.sql("SELECT COUNT(*) FROM performance_schema.data_lock_waits")
                    .query(Integer.class).single();
            if (esperando > 0) {
                return;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("la confirmación no llegó a esperar el turno");
    }
}

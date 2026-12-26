package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.RespuestaLogin;
import co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa;
import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.api.dto.SolicitudRegistroGoogle;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioPlataforma;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.CuentaNoUsableGoogleException;
import co.com.bspstore.sgip.logica.google.IdentidadGoogle;
import co.com.bspstore.sgip.logica.google.SinCuentaGoogleException;
import co.com.bspstore.sgip.logica.registro.OrigenDeRegistro;
import co.com.bspstore.sgip.logica.registro.ServicioRegistro;
import co.com.bspstore.sgip.logica.registro.TerminosDelServicio;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Hoy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El registro propio contra el esquema real: lo que deja escrito, lo que no deja un repetido, y el tope por origen
 * con intentos simultáneos (diseño del registro, §5.2, §5.3 y §5.5).
 *
 * Cada prueba usa su propio origen, para que el tope de una no alcance a otra. Todo lo que crea lleva su marca (la
 * razón social, los correos y el origen) y con ella lo borra al terminar.
 *
 * Necesita la base con el esquema aplicado: se excluye sin ella con {@code -DexcludedGroups=conBase}.
 */
@Tag("conBase")
@SpringBootTest
class RegistroConBaseTest {

    private static final String CLAVE = "ClaveDeAna2026";
    private static final long ESPERA_MAXIMA_EN_SEGUNDOS = 90;

    /** De las hojas a la raíz. La bitácora va primero: su responsable es el propio administrador (RESTRICT). */
    private static final List<String> TABLAS = List.of("auditoria_plataforma", "clientes", "medios_pago",
            "proveedores", "categorias", "empresa_config", "suscripciones", "usuarios", "empresas");

    @Autowired ServicioRegistro registro;
    @Autowired ServicioPlataforma servicioPlataforma;
    @Autowired ServicioAutenticacion autenticacion;
    @Autowired ServicioSesion sesiones;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired RepositorioIntentosDeRegistro intentos;
    @Autowired UsuarioRepositorio usuarios;
    @Autowired JdbcClient jdbc;

    private String marca;
    private String origen;
    private Integer superAdminId;

    @BeforeEach
    void prepararMarca() {
        marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toLowerCase();
        origen = "reg-" + marca;
    }

    @AfterEach
    void borrarLoQueCreo() {
        SecurityContextHolder.clearContext();
        // Los intentos no tienen usuario ni empresa: solo se reconocen por el correo y el origen.
        jdbc.sql("DELETE FROM auditoria_accesos WHERE correo LIKE :marca OR origen LIKE :marca")
                .param("marca", "%" + marca + "%").update();
        List<Integer> empresas = jdbc.sql("SELECT empresa_id FROM empresas WHERE razon_social LIKE :marca")
                .param("marca", "%" + marca + "%").query(Integer.class).list();
        for (Integer empresa : empresas) {
            for (String tabla : TABLAS) {
                // Las sesiones se borran con su usuario (ON DELETE CASCADE).
                jdbc.sql("DELETE FROM " + tabla + " WHERE empresa_id = :empresa").param("empresa", empresa).update();
            }
        }
        if (superAdminId != null) {
            jdbc.sql("DELETE FROM usuarios WHERE usuario_id = :id").param("id", superAdminId).update();
        }
    }

    // ------------------------------------------------------------------ ayudas

    /** Un documento de nueve dígitos propio de esta prueba; {@code cual} distingue varios dentro de ella. */
    private long documento(int cual) {
        return 800_000_000L + Long.parseLong(marca.substring(0, 7), 16) % 90_000_000L + cual;
    }

    private String correo(int cual) {
        return "ana" + cual + "-" + marca + "@ejemplo.co";
    }

    private SolicitudRegistro solicitud(int cual) {
        return solicitud(String.valueOf(documento(cual)), correo(cual));
    }

    private SolicitudRegistro solicitud(String nit, String correo) {
        return new SolicitudRegistro("Tienda " + marca, TipoDocumentoEmpresa.NIT, nit, "Bucaramanga", "3001234567",
                "Ana Pérez", correo, CLAVE, TerminosDelServicio.VERSION);
    }

    private ServicioAutenticacion.Ingreso registrar(int cual) {
        return registro.registrar(solicitud(cual), origen, "Chrome");
    }

    private int contar(String sql, String valor) {
        return jdbc.sql(sql).param("valor", valor).query(Integer.class).single();
    }

    private int empresasDeLaPrueba() {
        return contar("SELECT COUNT(*) FROM empresas WHERE razon_social = :valor", "Tienda " + marca);
    }

    private int intentosAnotados() {
        return contar("SELECT COUNT(*) FROM auditoria_accesos WHERE motivo = 'REGISTRO_INTENTO' AND origen = :valor",
                origen);
    }

    private void entrarComoSuperAdministrador() {
        String correo = "plataforma-" + marca + "@ejemplo.co";
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash)
                VALUES (NULL, (SELECT rol_id FROM roles WHERE nombre = 'SUPER_ADMIN'),
                        'Plataforma', :correo, 'no-sirve-para-ingresar')
                """).param("correo", correo).update();
        superAdminId = jdbc.sql("SELECT usuario_id FROM usuarios WHERE correo = :correo")
                .param("correo", correo).query(Integer.class).single();
        var u = new UsuarioAutenticado(superAdminId, correo, "SUPER_ADMIN", null);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
    }

    /** Todo lo que el alta siembra en una empresa, sin los identificadores ni las marcas de tiempo. */
    private Map<String, List<Map<String, Object>>> loSembradoEn(Integer empresa) {
        Map<String, String> consultas = new LinkedHashMap<>();
        consultas.put("empresa", "SELECT tipo_documento, telefono, ciudad, estado FROM empresas "
                + "WHERE empresa_id = :e");
        consultas.put("suscripcion", "SELECT plan, plan_solicitado, inicio_prueba, fin_prueba, vigente_hasta, estado "
                + "FROM suscripciones WHERE empresa_id = :e");
        consultas.put("configuracion", "SELECT responsable_iva, aplica_exclusion_umbral, practica_retenciones, "
                + "tarifa_ica, maneja_envios, cotizacion_vigencia_dias, configuracion_completa, responsable_inc "
                + "FROM empresa_config WHERE empresa_id = :e");
        consultas.put("medios", "SELECT nombre, tipo, activo FROM medios_pago WHERE empresa_id = :e ORDER BY nombre");
        consultas.put("clientes", "SELECT razon_social, tipo_documento, nit, ciudad, activo, consumidor_final "
                + "FROM clientes WHERE empresa_id = :e ORDER BY nit");
        consultas.put("proveedores", "SELECT razon_social, nit, activo FROM proveedores WHERE empresa_id = :e "
                + "ORDER BY nit");
        consultas.put("categorias", "SELECT nombre, activa, generica FROM categorias WHERE empresa_id = :e "
                + "ORDER BY nombre");
        Map<String, List<Map<String, Object>>> sembrado = new LinkedHashMap<>();
        consultas.forEach((que, sql) ->
                sembrado.put(que, jdbc.sql(sql).param("e", empresa).query().listOfRows()));
        return sembrado;
    }

    /**
     * Lanza un registro por cada solicitud, todos a la salida de una barrera y desde el mismo origen, y devuelve el
     * ingreso o la excepción de cada uno.
     */
    private List<Object> aLaVez(List<SolicitudRegistro> solicitudes) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(solicitudes.size());
        ExecutorService hilos = Executors.newFixedThreadPool(solicitudes.size());
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            for (SolicitudRegistro s : solicitudes) {
                futuros.add(hilos.submit(() -> {
                    salida.await(30, TimeUnit.SECONDS);
                    return registro.registrar(s, origen, "Chrome");
                }));
            }
            List<Object> resultados = new ArrayList<>();
            for (Future<Object> futuro : futuros) {
                try {
                    resultados.add(futuro.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    resultados.add(e.getCause());
                }
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
            assertTrue(hilos.awaitTermination(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS),
                    "un hilo de la prueba no terminó");
        }
    }

    // ------------------------------------------------------------------ lo que deja escrito

    @Test
    void quedaConLoMismoQueUnaCreadaPorLaPlataforma() {
        LocalDate hoy = Hoy.de(Clock.systemUTC());
        Integer propia = registrar(1).usuario().getEmpresaId();
        entrarComoSuperAdministrador();
        Integer deLaPlataforma = servicioPlataforma.darDeAlta(new SolicitudAltaEmpresa(TipoDocumentoEmpresa.NIT,
                String.valueOf(documento(2)), "Plataforma " + marca, null, "3001234567", "Bucaramanga", null,
                "Beto", correo(2), CLAVE)).empresaId();

        Map<String, List<Map<String, Object>>> sembrado = loSembradoEn(propia);

        assertEquals(loSembradoEn(deLaPlataforma), sembrado);
        // Que las dos coincidan no basta: tampoco pueden estar vacías las dos.
        sembrado.forEach((que, filas) -> assertFalse(filas.isEmpty(), "no se sembró nada en " + que));
        assertEquals("PRUEBA", sembrado.get("empresa").get(0).get("estado"));
        assertEquals("EMPRENDE", sembrado.get("suscripcion").get(0).get("plan"));
        assertEquals(hoy.plusDays(30), jdbc.sql("SELECT fin_prueba FROM suscripciones WHERE empresa_id = :e")
                .param("e", propia).query(LocalDate.class).single());
        assertEquals(correo(1), jdbc.sql("SELECT correo_contacto FROM empresas WHERE empresa_id = :e")
                .param("e", propia).query(String.class).single());
    }

    @Test
    void laBitacoraNombraAlNuevoAdministrador() {
        Usuario ana = registrar(1).usuario();

        List<Map<String, Object>> filas = jdbc.sql("""
                        SELECT usuario_id, accion, entidad, referencia, valor_nuevo, motivo
                          FROM auditoria_plataforma WHERE empresa_id = :e
                        """).param("e", ana.getEmpresaId()).query().listOfRows();

        assertEquals(1, filas.size());
        Map<String, Object> fila = filas.get(0);
        assertNotNull(ana.getId());
        assertEquals(ana.getId(), ((Number) fila.get("usuario_id")).intValue());
        assertEquals("EMPRESA_ALTA", fila.get("accion"));
        assertEquals("empresas", fila.get("entidad"));
        assertEquals(String.valueOf(documento(1)), fila.get("referencia"));
        assertEquals("PRUEBA", fila.get("valor_nuevo"));
        assertEquals("registro propio", fila.get("motivo"));
    }

    /**
     * La hora se lee por JDBC, sin pasar por Hibernate, y se compara con la de Bogotá: en la CI la JVM va en UTC, y
     * una conversión de zona de más o de menos aparecería aquí como cinco horas.
     */
    @Test
    void guardaLaVersionYLaFechaDeLosTerminos() {
        Integer id = registrar(1).usuario().getId();

        assertEquals("2026-12-21", jdbc.sql("SELECT terminos_version FROM usuarios WHERE usuario_id = :id")
                .param("id", id).query(String.class).single());
        LocalDateTime guardada = jdbc.sql("SELECT terminos_aceptados_en FROM usuarios WHERE usuario_id = :id")
                .param("id", id).query(LocalDateTime.class).single();
        Duration diferencia = Duration.between(guardada, Hoy.ahora(Clock.systemUTC())).abs();
        assertTrue(diferencia.compareTo(Duration.ofMinutes(2)) < 0,
                "debía ser la hora de Bogotá y se guardó " + guardada);
        assertEquals(guardada, usuarios.findById(id).orElseThrow().getTerminosAceptadosEn(),
                "Hibernate debe leer la misma hora que está en la base");
    }

    /** CHECK de la V58: una versión sin fecha, o una fecha sin versión, no prueba nada. */
    @Test
    void laBaseExigeLaVersionYLaFechaJuntas() {
        Integer id = registrar(1).usuario().getId();

        for (String columna : List.of("terminos_version", "terminos_aceptados_en")) {
            // Un CHECK violado llega como el 3819, que Spring no traduce (ver CheckDeLaBaseConBaseTest).
            UncategorizedSQLException e = assertThrows(UncategorizedSQLException.class, () ->
                    jdbc.sql("UPDATE usuarios SET " + columna + " = NULL WHERE usuario_id = :id")
                            .param("id", id).update());
            assertTrue(e.getMessage().contains("'ck_usuarios_terminos'"), e.getMessage());
        }
    }

    @Test
    void entraConSuClaveSinCambiarla() {
        ServicioAutenticacion.Ingreso alRegistrarse = registro.registrar(
                solicitud(String.valueOf(documento(1)), " Ana1-" + marca.toUpperCase() + "@Ejemplo.CO "),
                origen, "Chrome");

        // La respuesta se arma con la transacción ya cerrada: el rol tiene que venir cargado.
        RespuestaLogin respuesta = RespuestaLogin.de(alRegistrarse.usuario(), alRegistrarse.token());
        assertEquals("ADMINISTRADOR", respuesta.rol());
        assertFalse(respuesta.debeCambiarClave());

        // La sesión que abrió el registro ya vale.
        assertTrue(sesiones.validar(alRegistrarse.token()).isPresent());
        assertEquals(1, contar("SELECT COUNT(*) FROM auditoria_accesos WHERE exitoso = 1 AND origen = :valor", origen));

        // Y otro día entra con el correo escrito en minúsculas y su misma clave.
        ServicioAutenticacion.Ingreso despues = autenticacion.ingresar(correo(1), CLAVE, origen, "Chrome");
        assertEquals(alRegistrarse.usuario().getId(), despues.usuario().getId());
        assertFalse(despues.usuario().isCambioClaveRequerido());
        // Guardado en minúsculas de verdad: la colación de la columna no distingue, así que se comparan los bytes.
        assertEquals(1, contar("SELECT COUNT(*) FROM usuarios WHERE BINARY correo = :valor", correo(1)));
    }

    /** En IPv6 el tope cuenta por el bloque /64, pero la sesión y el ingreso guardan la dirección completa. */
    @Test
    void laSesionGuardaLaDireccionCompletaYElIntentoSuBloque() {
        String direccion = "2001:db8:" + marca.substring(0, 4) + ":" + marca.substring(4, 8) + ":1:2:3:4";
        String bloque = OrigenDeRegistro.de(direccion);
        origen = bloque;

        Integer id = registro.registrar(solicitud(1), direccion, "Chrome").usuario().getId();

        assertEquals(direccion, jdbc.sql("SELECT origen FROM sesiones WHERE usuario_id = :id")
                .param("id", id).query(String.class).single());
        assertEquals(direccion, jdbc.sql(
                        "SELECT origen FROM auditoria_accesos WHERE usuario_id = :id AND exitoso = 1")
                .param("id", id).query(String.class).single());
        assertEquals(1, intentosAnotados());
    }

    // ------------------------------------------------------------------ los repetidos

    /** El guardado lleva dígito de verificación, como las semillas viejas; el nuevo llega con puntos. Es el mismo. */
    @Test
    void unRepetidoNoDejaEmpresaPeroSiCuentaElIntento() {
        String numero = String.valueOf(documento(1));
        plataforma.insertarEmpresa(numero + "-1", "Guardada " + marca, null, null, null);
        String conPuntos = numero.substring(0, 3) + "." + numero.substring(3, 6) + "." + numero.substring(6);

        assertThrows(NitRepetidoException.class,
                () -> registro.registrar(solicitud(conPuntos, correo(1)), origen, "Chrome"));

        assertEquals(0, empresasDeLaPrueba());
        assertEquals(0, contar("SELECT COUNT(*) FROM usuarios WHERE correo = :valor", correo(1)));
        assertEquals(1, intentosAnotados());
    }

    @Test
    void unCorreoRepetidoConOtrasMayusculasTampocoDejaEmpresa() {
        registrar(1);

        assertThrows(CorreoRepetidoException.class, () -> registro.registrar(
                solicitud(String.valueOf(documento(2)), " " + correo(1).toUpperCase() + " "), origen, "Chrome"));

        assertEquals(1, empresasDeLaPrueba());
        assertEquals(2, intentosAnotados());
    }

    // ------------------------------------------------------------------ el tope y la concurrencia

    @Test
    void elConteoEsDeEseOrigenYDesdeEsaHora() {
        LocalDateTime ahora = LocalDateTime.of(2030, 1, 14, 22, 30, 45);
        auditar("REGISTRO_INTENTO", origen, ahora.minusHours(1));
        auditar("REGISTRO_INTENTO", origen, ahora.minusMinutes(1));
        // no cuentan: fuera de la hora, otro origen y otro motivo
        auditar("REGISTRO_INTENTO", origen, ahora.minusHours(1).minusSeconds(1));
        auditar("REGISTRO_INTENTO", "otro-" + marca, ahora.minusMinutes(1));
        auditar("RECUPERACION_SOLICITADA", origen, ahora.minusMinutes(1));

        assertEquals(2, intentos.contarDesde(origen, ahora.minusHours(1)));
    }

    private void auditar(String motivo, String desde, LocalDateTime fecha) {
        jdbc.sql("""
                INSERT INTO auditoria_accesos (correo, exitoso, motivo, origen, fecha)
                VALUES (:correo, 0, :motivo, :origen, :fecha)
                """).param("correo", correo(1)).param("motivo", motivo).param("origen", desde)
                .param("fecha", fecha).update();
    }

    /**
     * «Como máximo» y no «exactamente»: cada uno confirma su fila antes de contar, de modo que varios pueden ver ya
     * las quince y rechazarse aunque lleguen entre los diez primeros. Lo que no puede pasar es que se cuele el once.
     */
    @Test
    void quinceIntentosALaVezDejanPasarDiezComoMaximo() throws Exception {
        List<SolicitudRegistro> quince = new ArrayList<>();
        for (int i = 1; i <= 15; i++) {
            quince.add(solicitud(i));
        }

        List<Object> resultados = aLaVez(quince);

        int pasaron = 0;
        for (Object resultado : resultados) {
            if (resultado instanceof ServicioAutenticacion.Ingreso) {
                pasaron++;
            } else {
                assertInstanceOf(LimiteDeRegistroException.class, resultado);
            }
        }
        assertTrue(pasaron <= 10, "pasaron " + pasaron);
        assertEquals(pasaron, empresasDeLaPrueba());
        assertEquals(15, intentosAnotados());
    }

    /** Varias rondas, para que un orden de ejecución con suerte no esconda un interbloqueo; ocho no llegan al tope. */
    @Test
    void dosAltasDistintasALaVezTerminanBien() throws Exception {
        for (int ronda = 0; ronda < 4; ronda++) {
            List<Object> resultados = aLaVez(List.of(solicitud(2 * ronda + 1), solicitud(2 * ronda + 2)));

            for (Object resultado : resultados) {
                assertInstanceOf(ServicioAutenticacion.Ingreso.class, resultado, "ronda " + ronda);
            }
        }
        assertEquals(8, empresasDeLaPrueba());
    }

    // ------------------------------------------------------------------ con Google (V59)

    private IdentidadGoogle google(int cual) {
        return new IdentidadGoogle(correo(cual), "Ana en Google", "sub-" + cual + "-" + marca);
    }

    private ServicioAutenticacion.Ingreso registrarConGoogle(int cual) {
        return registro.registrarConGoogle(new SolicitudRegistroGoogle("cred", "Tienda " + marca,
                TipoDocumentoEmpresa.NIT, String.valueOf(documento(cual)), "Bucaramanga", "3001234567", "Ana Pérez",
                TerminosDelServicio.VERSION), google(cual), origen, "Chrome");
    }

    @Test
    void conGoogleGuardaElSubYAbreLaSesionSinPedirCambioDeClave() {
        ServicioAutenticacion.Ingreso ingreso = registrarConGoogle(1);
        Integer id = ingreso.usuario().getId();

        assertEquals("sub-1-" + marca, jdbc.sql("SELECT google_sub FROM usuarios WHERE usuario_id = :id")
                .param("id", id).query(String.class).single());
        assertFalse(jdbc.sql("SELECT cambio_clave_req FROM usuarios WHERE usuario_id = :id")
                .param("id", id).query(Boolean.class).single());
        assertTrue(sesiones.validar(ingreso.token()).isPresent());
    }

    @Test
    void despuesDeRegistrarseConGoogleEntraConElMismoSub() {
        Integer id = registrarConGoogle(1).usuario().getId();

        ServicioAutenticacion.Ingreso ingreso = autenticacion.ingresarConGoogle(google(1), origen, "Chrome");

        assertEquals(id, ingreso.usuario().getId());
        assertTrue(sesiones.validar(ingreso.token()).isPresent());
    }

    /** La bitácora del rechazo se confirma pese a la excepción (noRollbackFor). */
    @Test
    void unaCuentaDeGoogleInactivaSeRechazaYSuBitacoraQueda() {
        Integer id = registrarConGoogle(1).usuario().getId();
        jdbc.sql("UPDATE usuarios SET activo = 0 WHERE usuario_id = :id").param("id", id).update();

        assertThrows(CuentaNoUsableGoogleException.class,
                () -> autenticacion.ingresarConGoogle(google(1), origen, "Chrome"));

        assertEquals(1, jdbc.sql("""
                        SELECT COUNT(*) FROM auditoria_accesos
                         WHERE usuario_id = :id AND exitoso = 0 AND motivo = 'CUENTA_INACTIVA'
                        """).param("id", id).query(Integer.class).single());
    }

    /** Toma anticipada: una cuenta con clave no se vincula a Google, ni al entrar ni al registrarse. */
    @Test
    void unCorreoConCuentaDeClaveNoSeVinculaAGoogle() {
        Integer id = registrar(1).usuario().getId();

        assertThrows(CuentaConClaveException.class,
                () -> autenticacion.ingresarConGoogle(google(1), origen, "Chrome"));
        assertThrows(CuentaConClaveException.class, () -> registro.registrarConGoogle(new SolicitudRegistroGoogle(
                "cred", "Tienda " + marca, TipoDocumentoEmpresa.NIT, String.valueOf(documento(2)), null, null,
                "Ana", TerminosDelServicio.VERSION), google(1), origen, "Chrome"));

        assertEquals(1, jdbc.sql("SELECT COUNT(*) FROM usuarios WHERE usuario_id = :id AND google_sub IS NULL")
                .param("id", id).query(Integer.class).single());
        assertEquals(1, empresasDeLaPrueba());
    }

    @Test
    void sinSubNiCorreoConocidosNoHayCuenta() {
        assertThrows(SinCuentaGoogleException.class,
                () -> autenticacion.ingresarConGoogle(google(1), origen, "Chrome"));
    }

    /** El sub de OIDC distingue mayúsculas: la columna es binaria (V59) y dos sub así son dos cuentas. */
    @Test
    void dosSubQueSoloDifierenEnMayusculasSonDosCuentas() {
        Integer primero = registrarConGoogle(1).usuario().getId();
        Integer segundo = registrarConGoogle(2).usuario().getId();

        jdbc.sql("UPDATE usuarios SET google_sub = :sub WHERE usuario_id = :id")
                .param("sub", "SUB-1-" + marca.toUpperCase()).param("id", segundo).update();

        assertEquals(primero, autenticacion.ingresarConGoogle(google(1), origen, "Chrome").usuario().getId());
        assertEquals("utf8mb4_bin", jdbc.sql("""
                        SELECT collation_name FROM information_schema.columns
                         WHERE table_schema = DATABASE() AND table_name = 'usuarios' AND column_name = 'google_sub'
                        """).query(String.class).single());
    }

    @Test
    void elSubEsUnicoEnLaBase() {
        registrarConGoogle(1);
        Integer segundo = registrarConGoogle(2).usuario().getId();

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.sql("UPDATE usuarios SET google_sub = :sub WHERE usuario_id = :id")
                        .param("sub", "sub-1-" + marca).param("id", segundo).update());
    }
}

package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.MensajeRecuperacion;
import co.com.bspstore.sgip.datos.RepositorioCodigosRecuperacion;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.recuperacion.ServicioRecuperacion;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Hoy;
import co.com.bspstore.sgip.util.Seguridad;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El ingreso toma la fila del usuario y abre la sesión en la misma transacción: ya no hay un hueco
 * entre comprobar la clave y abrir la sesión por el que se cuele un ingreso con la clave vieja.
 *
 * Cada prueba que lo necesita tiene una transacción «ajena» que toma la fila del usuario (lo que
 * hace la confirmación de una recuperación, un cambio de clave o un administrador), lanza el ingreso
 * mientras la tiene, espera a que la base diga que alguien está esperando
 * ({@code performance_schema.data_lock_waits}, nada de pausas fijas como sincronía) y solo
 * entonces cambia lo que cambia y confirma.
 *
 * Necesita la base con el esquema aplicado: se excluye sin ella con {@code -DexcludedGroups=conBase}.
 */
@Tag("conBase")
@SpringBootTest
class IngresoConcurrenteConBaseTest {

    private static final String CLAVE_VIEJA = "ClaveVieja2026";
    private static final String CLAVE_NUEVA = "ClaveNueva2026";
    private static final String CODIGO = "615243";

    @Autowired ServicioAutenticacion autenticacion;
    @Autowired ServicioRecuperacion recuperacion;
    @Autowired ServicioSesion sesiones;
    @Autowired UsuarioRepositorio usuarios;
    @Autowired RepositorioCodigosRecuperacion codigos;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired PlatformTransactionManager transacciones;
    @Autowired Clock reloj;
    @Autowired JdbcClient jdbc;
    @Value("${sgip.seguridad.intentos-maximos:5}") int intentosMaximos;

    private String marca;
    private Integer empresaId;
    private Integer usuarioId;
    private String correo;
    private String origen;

    @BeforeEach
    void prepararDatosPropios() {
        marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toLowerCase();
        empresaId = plataforma.insertarEmpresa("I" + marca.toUpperCase(), "Prueba ingreso " + marca,
                null, null, null);
        plataforma.cambiarEstado(empresaId, EstadoEmpresa.ACTIVA);
        correo = "ing6-" + marca + "@ejemplo.co";
        origen = "t6-" + marca;
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash, cambio_clave_req)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = 'ADMINISTRADOR'),
                        'Prueba', :correo, :hash, 0)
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

    // ------------------------------------------------------------------ ayudantes

    private void sembrarCodigo() {
        LocalDateTime ahora = Hoy.ahora(reloj);
        codigos.crear(usuarioId, Seguridad.derivar(CODIGO), ahora, ahora.plusMinutes(15), origen);
    }

    private ServicioAutenticacion.Ingreso ingresar(String clave) {
        return autenticacion.ingresar(correo, clave, origen, "Firefox");
    }

    private Map<String, Object> usuarioEnBase() {
        return jdbc.sql("SELECT intentos_fallidos, bloqueado, clave_hash FROM usuarios WHERE usuario_id = :id")
                .param("id", usuarioId).query().singleRow();
    }

    private int entero(Object valor) {
        return valor instanceof Boolean b ? (b ? 1 : 0) : ((Number) valor).intValue();
    }

    private int sesionesAbiertas() {
        return jdbc.sql("SELECT COUNT(*) FROM sesiones WHERE usuario_id = :id AND cerrada = 0")
                .param("id", usuarioId).query(Integer.class).single();
    }

    private int filasDeBitacora(String motivo) {
        return jdbc.sql("SELECT COUNT(*) FROM auditoria_accesos WHERE correo = :correo AND motivo = :motivo")
                .param("correo", correo).param("motivo", motivo).query(Integer.class).single();
    }

    /**
     * Una transacción ajena toma la fila del usuario y, con ella tomada, lanza las acciones una tras
     * otra, esperando cada vez a que la base diga que la nueva quedó esperando. Después hace su
     * cambio y confirma. Devuelve, en el orden de las acciones, el valor o la excepción de cada una.
     * Las acciones esperan en orden de llegada, así que la primera es la primera en la cola.
     */
    private List<Object> conLaFilaTomada(List<Callable<Object>> acciones, Consumer<Usuario> cambioAjeno)
            throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(acciones.size());
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
                Usuario usuario = usuarios.bloquearPorCorreo(correo).orElseThrow();
                for (Callable<Object> accion : acciones) {
                    futuros.add(hilos.submit(accion));
                    esperarQueEsperen(futuros.size());
                }
                cambioAjeno.accept(usuario);
            });
            return resultados(futuros);
        } finally {
            hilos.shutdownNow();
        }
    }

    /** Lanza las acciones juntas, a la salida de una barrera, y devuelve el valor o la excepción de cada una. */
    private List<Object> aLaVez(List<Callable<Object>> acciones) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(acciones.size());
        ExecutorService hilos = Executors.newFixedThreadPool(acciones.size());
        try {
            List<Future<Object>> futuros = new ArrayList<>();
            for (Callable<Object> accion : acciones) {
                futuros.add(hilos.submit(() -> {
                    salida.await(30, TimeUnit.SECONDS);
                    return accion.call();
                }));
            }
            return resultados(futuros);
        } finally {
            hilos.shutdownNow();
        }
    }

    private List<Object> resultados(List<Future<Object>> futuros) throws Exception {
        List<Object> resultados = new ArrayList<>();
        for (Future<Object> futuro : futuros) {
            try {
                resultados.add(futuro.get(90, TimeUnit.SECONDS));
            } catch (ExecutionException e) {
                resultados.add(e.getCause());
            }
        }
        return resultados;
    }

    private void esperarQueEsperen(int cuantas) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < limite) {
            Integer esperando = jdbc.sql("SELECT COUNT(*) FROM performance_schema.data_lock_waits")
                    .query(Integer.class).single();
            if (esperando >= cuantas) {
                return;
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        throw new AssertionError("no llegaron a esperar la fila del usuario: " + cuantas);
    }

    // ------------------------------------------------------------------ pruebas

    @Test
    void ingresoConClaveViejaQueEsperaNoSobreviveALaRecuperacion() throws Exception {
        // Lo que hace la confirmación de una recuperación, a mano y con la fila tomada.
        List<Object> resultados = conLaFilaTomada(
                List.of(() -> ingresar(CLAVE_VIEJA)),
                usuario -> {
                    usuario.cambiarClave(Seguridad.derivar(CLAVE_NUEVA));
                    sesiones.cerrarLasDe(usuario.getId());
                });

        // El ingreso entró a esperar con la clave vieja y, al confirmar la ajena, ya no vale: 401.
        assertThat(resultados.get(0)).isInstanceOf(CredencialesInvalidasException.class);
        assertThat(sesionesAbiertas()).isZero();
        assertThat(Seguridad.verificar(CLAVE_NUEVA, (String) usuarioEnBase().get("clave_hash"))).isTrue();
    }

    @Test
    void ingresoQueGanaElTurnoQuedaCerradoPorLaRecuperacion() {
        ServicioAutenticacion.Ingreso ingreso = ingresar(CLAVE_VIEJA);
        assertThat(sesiones.validarSinRenovar(ingreso.token())).as("la sesión recién abierta sirve").isPresent();
        sembrarCodigo();

        MensajeRecuperacion mensaje = recuperacion.confirmar(correo, CODIGO, CLAVE_NUEVA, origen);

        assertThat(mensaje).isNotNull();
        assertThat(sesiones.validarSinRenovar(ingreso.token())).as("la sesión del ingreso da 401").isEmpty();
        assertThat(sesionesAbiertas()).isZero();
    }

    @Test
    void ingresoYConfirmacionQueEsperanLaMismaFilaNoDejanNingunaSesionViva() throws Exception {
        sembrarCodigo();

        // Los dos esperan la fila que tiene la ajena; el que llegue primero a la cola entra primero.
        List<Object> resultados = conLaFilaTomada(
                List.of(() -> ingresar(CLAVE_VIEJA),
                        () -> recuperacion.confirmar(correo, CODIGO, CLAVE_NUEVA, origen)),
                usuario -> { });

        assertThat(resultados.get(1)).as("la confirmación").isInstanceOf(MensajeRecuperacion.class);
        // Si el ingreso fue primero, su sesión quedó cerrada por la confirmación; si fue después,
        // la clave vieja ya no valía. En ninguno de los dos casos queda una sesión que sirva.
        if (resultados.get(0) instanceof ServicioAutenticacion.Ingreso ingreso) {
            assertThat(sesiones.validarSinRenovar(ingreso.token())).isEmpty();
        } else {
            assertThat(resultados.get(0)).isInstanceOf(CredencialesInvalidasException.class);
        }
        assertThat(sesionesAbiertas()).isZero();
    }

    @Test
    void falloDeIngresoNoVuelveABloquearUnaCuentaRecienRecuperada() throws Exception {
        jdbc.sql("UPDATE usuarios SET intentos_fallidos = :intentos WHERE usuario_id = :id")
                .param("intentos", intentosMaximos - 1).param("id", usuarioId).update();

        // La ajena la desbloquea y pone los intentos a cero mientras el ingreso fallido espera.
        List<Object> resultados = conLaFilaTomada(
                List.of(() -> ingresar("equivocada-2026")),
                Usuario::desbloquear);

        assertThat(resultados.get(0)).isInstanceOf(CredencialesInvalidasException.class);
        Map<String, Object> usuario = usuarioEnBase();
        // Con la foto de antes de esperar, este fallo sería el quinto y la bloquearía.
        assertThat(entero(usuario.get("intentos_fallidos"))).isEqualTo(1);
        assertThat(entero(usuario.get("bloqueado"))).isZero();
    }

    @Test
    void falloDeCambioDeClaveNoVuelveABloquearUnaCuentaRecienRecuperada() throws Exception {
        jdbc.sql("UPDATE usuarios SET intentos_fallidos = :intentos WHERE usuario_id = :id")
                .param("intentos", intentosMaximos - 1).param("id", usuarioId).update();

        // Lo mismo por la otra puerta que adivina una clave: el cambio de la propia contraseña, con
        // la actual errada, parte del contador que dejó la ajena y no de la foto de antes de esperar.
        List<Object> resultados = conLaFilaTomada(
                List.of(() -> {
                    autenticacion.cambiarClave(usuarioId, "equivocada-2026", CLAVE_NUEVA, origen, "token-ajeno");
                    return "cambiada";
                }),
                Usuario::desbloquear);

        assertThat(resultados.get(0)).isInstanceOf(ClaveActualIncorrectaException.class);
        Map<String, Object> usuario = usuarioEnBase();
        assertThat(entero(usuario.get("intentos_fallidos"))).isEqualTo(1);
        assertThat(entero(usuario.get("bloqueado"))).isZero();
        assertThat(Seguridad.verificar(CLAVE_VIEJA, (String) usuario.get("clave_hash"))).isTrue();
    }

    @Test
    void laFilaTomadaDeUnaCuentaNoHaceEsperarNiALasOtrasNiAUnCorreoInexistente() throws Exception {
        String correoB = "ing6b-" + marca + "@ejemplo.co";
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash, cambio_clave_req)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = 'ADMINISTRADOR'),
                        'Otra', :correo, :hash, 0)
                """)
                .param("empresa", empresaId).param("correo", correoB)
                .param("hash", Seguridad.derivar(CLAVE_VIEJA)).update();
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
                usuarios.bloquearPorCorreo(correo).orElseThrow();
                // Con la fila de la cuenta A tomada, el ingreso de B (que entra) y el de un correo que no
                // existe (que da 401) terminan sin esperar: el turno es por cuenta, no global.
                Future<Object> deOtra = hilos.submit(() -> autenticacion.ingresar(correoB, CLAVE_VIEJA, origen, "Firefox"));
                Future<Object> deInexistente = hilos.submit(() -> {
                    try {
                        return autenticacion.ingresar("nadie-" + marca + "@ejemplo.co", CLAVE_VIEJA, origen, "Firefox");
                    } catch (CredencialesInvalidasException e) {
                        return e;
                    }
                });
                try {
                    assertThat(deOtra.get(30, TimeUnit.SECONDS)).isInstanceOf(ServicioAutenticacion.Ingreso.class);
                    assertThat(deInexistente.get(30, TimeUnit.SECONDS)).isInstanceOf(CredencialesInvalidasException.class);
                } catch (Exception e) {
                    throw new AssertionError("un ingreso quedó esperando la fila de otra cuenta", e);
                }
                assertThat(jdbc.sql("SELECT COUNT(*) FROM performance_schema.data_lock_waits")
                        .query(Integer.class).single()).as("nadie aparece esperando").isZero();
            });
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void unIngresoFallidoConfirmaSuContadorYSuBitacoraPeseALaExcepcion() {
        // Se lee con otra conexión (la del JdbcClient): lo que no se confirmó no se vería.
        org.junit.jupiter.api.Assertions.assertThrows(CredencialesInvalidasException.class,
                () -> ingresar("equivocada-2026"));

        assertThat(entero(usuarioEnBase().get("intentos_fallidos"))).isEqualTo(1);
        assertThat(filasDeBitacora("CLAVE_INCORRECTA")).isEqualTo(1);
        assertThat(sesionesAbiertas()).isZero();
    }

    @Test
    void unIngresoCorrectoConfirmaLaSesionYLaBitacoraEnLaMismaTransaccion() {
        ServicioAutenticacion.Ingreso ingreso = ingresar(CLAVE_VIEJA);

        assertThat(ingreso.usuario().getId()).isEqualTo(usuarioId);
        assertThat(ingreso.token()).isNotBlank();
        assertThat(sesionesAbiertas()).isEqualTo(1);
        assertThat(sesiones.validarSinRenovar(ingreso.token())).isPresent();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM auditoria_accesos WHERE correo = :correo AND exitoso = 1")
                .param("correo", correo).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void sinInterbloqueoConLaConfirmacion() throws Exception {
        for (int ronda = 0; ronda < 20; ronda++) {
            sembrarCodigo();
            String nueva = "RondaClave" + ronda + "Aa";

            List<Object> resultados = aLaVez(List.of(
                    () -> ingresar("equivocada-2026"),
                    () -> recuperacion.confirmar(correo, CODIGO, nueva, origen)));

            // Ni un 500 ni un interbloqueo: el ingreso da su 401 y la confirmación su 200.
            assertThat(resultados.get(0)).as("ronda %d: el ingreso fallido", ronda)
                    .isInstanceOf(CredencialesInvalidasException.class);
            assertThat(resultados.get(1)).as("ronda %d: la confirmación", ronda)
                    .isInstanceOf(MensajeRecuperacion.class);
        }
    }

    @Test
    void unaSesionAbiertaPorUnIngresoConLaClaveViejaNoSobreviveAlCambioDeClave() throws Exception {
        for (boolean ingresoPrimeroEnLaCola : new boolean[]{true, false}) {
            ingresoYCambioDeClaveEsperanLaMismaFila(ingresoPrimeroEnLaCola);
        }
    }

    /**
     * El ingreso con la clave vieja y el cambio de clave esperan la misma fila. InnoDB decide quién
     * entra primero (no siempre el que llegó antes), así que la prueba vale para los dos órdenes: si
     * entra primero el ingreso, la sesión que abrió la cierra el cambio de clave; si entra primero el
     * cambio, la clave vieja ya no vale y el ingreso da 401. Sesión viva con la clave vieja, ninguna.
     */
    private void ingresoYCambioDeClaveEsperanLaMismaFila(boolean ingresoPrimeroEnLaCola) throws Exception {
        String claveActual = ingresoPrimeroEnLaCola ? CLAVE_VIEJA : CLAVE_NUEVA;
        String claveNueva = ingresoPrimeroEnLaCola ? CLAVE_NUEVA : CLAVE_VIEJA;
        String tokenActual = ingresar(claveActual).token();
        Callable<Object> ingreso = () -> ingresar(claveActual);
        Callable<Object> cambio = () -> {
            autenticacion.cambiarClave(usuarioId, claveActual, claveNueva, origen, tokenActual);
            return "cambiada";
        };

        List<Object> resultados = conLaFilaTomada(
                ingresoPrimeroEnLaCola ? List.of(ingreso, cambio) : List.of(cambio, ingreso),
                usuario -> { });

        Object delIngreso = resultados.get(ingresoPrimeroEnLaCola ? 0 : 1);
        Object delCambio = resultados.get(ingresoPrimeroEnLaCola ? 1 : 0);
        assertThat(delCambio).isEqualTo("cambiada");
        if (delIngreso instanceof ServicioAutenticacion.Ingreso entro) {
            assertThat(sesiones.validarSinRenovar(entro.token()))
                    .as("la sesión abierta con la clave que se cambió").isEmpty();
        } else {
            assertThat(delIngreso).isInstanceOf(CredencialesInvalidasException.class);
        }
        assertThat(sesiones.validarSinRenovar(tokenActual)).as("la de quien cambió la clave sigue").isPresent();
        assertThat(sesionesAbiertas()).isEqualTo(1);
        // Para la ronda siguiente: la sesión de quien cambió la clave se cierra.
        sesiones.cerrar(tokenActual);
    }

    @Test
    void unIngresoConLaClaveViejaAnteriorAlCambioDeClaveQuedaCerradoPorEl() {
        String tokenActual = ingresar(CLAVE_VIEJA).token();
        ServicioAutenticacion.Ingreso otro = ingresar(CLAVE_VIEJA);

        autenticacion.cambiarClave(usuarioId, CLAVE_VIEJA, CLAVE_NUEVA, origen, tokenActual);

        assertThat(sesiones.validarSinRenovar(otro.token())).isEmpty();
        assertThat(sesiones.validarSinRenovar(tokenActual)).isPresent();
        org.junit.jupiter.api.Assertions.assertThrows(CredencialesInvalidasException.class,
                () -> ingresar(CLAVE_VIEJA));
        assertThat(sesionesAbiertas()).isEqualTo(1);
    }
}

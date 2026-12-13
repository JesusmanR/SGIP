package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.SolicitudPrecio;
import co.com.bspstore.sgip.api.dto.SolicitudProducto;
import co.com.bspstore.sgip.api.dto.SolicitudUsuario;
import co.com.bspstore.sgip.logica.LimitePlanException;
import co.com.bspstore.sgip.logica.ServicioProducto;
import co.com.bspstore.sgip.logica.ServicioUsuarios;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Los topes de usuarios y productos del plan contra la base de verdad (spec de planes y límites, §4.4).
 *
 * Tres cosas que solo la base puede decir: que los conteos nuevos cuentan solo lo activo, que con el tope
 * a un paso el servicio real deja crear uno y niega el siguiente con el 409, y que dos altas a la vez con un
 * solo cupo dejan pasar a una sola (el turno es el {@code SELECT ... FOR UPDATE} de la suscripción, y el
 * conteo que sigue tiene que ver lo que la otra alta confirmó mientras se esperaba).
 *
 * Crea su empresa (en plan Emprende y sin prueba, para que rija el guardado) y la borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class LimitesDePlanConBaseTest {

    private static final long ESPERA_MAXIMA_EN_SEGUNDOS = 30;
    private static final int RONDAS = 5;

    @Autowired ServicioUsuarios servicioUsuarios;
    @Autowired ServicioProducto servicioProducto;
    @Autowired UsuarioRepositorio usuarios;
    @Autowired ProductoRepositorio productos;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired JdbcClient jdbc;

    private EmpresaDePrueba empresa;

    @BeforeEach
    void prepararDatosPropios() {
        empresa = EmpresaDePrueba.crear("Limites", plataforma, jdbc, categorias, proveedores);
        empresa.conPlan(jdbc, "EMPRENDE");
        empresa.entrar();
    }

    @AfterEach
    void borrarLoQueCreo() {
        empresa.borrar(jdbc);
    }

    // ------------------------------------------------------------ conteos

    @Test
    void elConteoDeUsuariosSoloCuentaLosActivos() {
        assertEquals(1, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId), "el administrador de la prueba");

        Integer desactivable = servicioUsuarios.crear(solicitudDeUsuario("uno")).getId();
        assertEquals(2, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId));
        jdbc.sql("UPDATE usuarios SET activo = 0 WHERE usuario_id = :id").param("id", desactivable).update();

        assertEquals(1, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId));
    }

    @Test
    void elConteoDeProductosSoloCuentaLosActivosYSoloLosDeLaEmpresa() {
        insertarProductos("A", 3, true);
        insertarProductos("I", 2, false);

        assertEquals(3, productos.countByEmpresaIdAndActivoTrue(empresa.empresaId));
        assertEquals(0, productos.countByEmpresaIdAndActivoTrue(-1), "otra empresa: no suma lo ajeno");
    }

    // ------------------------------------------------------------ el servicio real

    @Test
    void emprendeDejaCrearElSegundoUsuarioYNiegaElTercero() {
        servicioUsuarios.crear(solicitudDeUsuario("segundo"));

        var e = assertThrows(LimitePlanException.class,
                () -> servicioUsuarios.crear(solicitudDeUsuario("tercero")));

        assertEquals("Tu plan Emprende permite 2 usuarios activos. Desactiva uno o mejora tu plan.",
                e.getMessage());
        assertEquals(2, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId));
    }

    @Test
    void reactivarUnUsuarioConElCupoLlenoDa409YConCupoLoActiva() {
        Integer segundo = servicioUsuarios.crear(solicitudDeUsuario("segundo")).getId();
        jdbc.sql("UPDATE usuarios SET activo = 0 WHERE usuario_id = :id").param("id", segundo).update();
        servicioUsuarios.crear(solicitudDeUsuario("reemplazo"));

        assertThrows(LimitePlanException.class, () -> servicioUsuarios.activar(segundo));
        assertEquals(2, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId));

        jdbc.sql("UPDATE usuarios SET activo = 0 WHERE correo = :c")
                .param("c", correoDe("reemplazo")).update();
        servicioUsuarios.activar(segundo);
        assertEquals(2, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId));
    }

    @Test
    void emprendeConNovecientosNoventaYNueveProductosCreaElMilesimoYNiegaElSiguiente() {
        insertarProductos("A", 499, true);
        insertarProductos("B", 500, true);
        insertarProductos("I", 5, false);

        servicioProducto.crear(solicitudDeProducto("EL-MILESIMO"));

        var e = assertThrows(LimitePlanException.class,
                () -> servicioProducto.crear(solicitudDeProducto("EL-SIGUIENTE")));
        assertEquals("Tu plan Emprende permite 1.000 productos. Mejora tu plan para crear más.", e.getMessage());
        assertEquals(1000, productos.countByEmpresaIdAndActivoTrue(empresa.empresaId));
    }

    @Test
    void proNoTienePorQueNegarElProductoMilUno() {
        empresa.conPlan(jdbc, "PRO");
        insertarProductos("A", 499, true);
        insertarProductos("B", 502, true);

        servicioProducto.crear(solicitudDeProducto("MIL-DOS"));

        assertEquals(1002, productos.countByEmpresaIdAndActivoTrue(empresa.empresaId));
    }

    // ------------------------------------------------------------ el turno

    /**
     * Cinco rondas de dos altas de usuario a la vez con un solo cupo (el administrador ocupa uno de los dos):
     * en cada ronda se guarda una y la otra recibe el 409. Sin el turno, las dos contarían «1» y se guardarían.
     */
    @Test
    void dosAltasDeUsuarioALaVezConUnCupoDejanPasarSoloUna() throws Exception {
        for (int ronda = 0; ronda < RONDAS; ronda++) {
            jdbc.sql("DELETE FROM usuarios WHERE empresa_id = :e AND usuario_id <> :admin")
                    .param("e", empresa.empresaId).param("admin", empresa.usuarioId).update();
            String a = "ronda" + ronda + "a";
            String b = "ronda" + ronda + "b";

            List<String> resultados = alaVez(
                    () -> servicioUsuarios.crear(solicitudDeUsuario(a)),
                    () -> servicioUsuarios.crear(solicitudDeUsuario(b)));

            assertEquals(List.of("creado", "limite"), resultados.stream().sorted().toList(),
                    "ronda " + ronda + ": una se guarda y la otra recibe el 409");
            assertEquals(2, usuarios.countByEmpresaIdAndActivoTrue(empresa.empresaId));
        }
    }

    /** Lo mismo con productos: 999 activos y dos altas a la vez, una sola llega al 1.000. */
    @Test
    void dosAltasDeProductoALaVezConUnCupoDejanPasarSoloUna() throws Exception {
        insertarProductos("A", 499, true);
        insertarProductos("B", 500, true);

        List<String> resultados = alaVez(
                () -> servicioProducto.crear(solicitudDeProducto("CARRERA-A")),
                () -> servicioProducto.crear(solicitudDeProducto("CARRERA-B")));

        assertEquals(List.of("creado", "limite"), resultados.stream().sorted().toList());
        assertEquals(1000, productos.countByEmpresaIdAndActivoTrue(empresa.empresaId));
    }

    // ------------------------------------------------------------ ayudas

    private String correoDe(String nombre) {
        return nombre + "-" + empresa.marca.toLowerCase() + "@ejemplo.co";
    }

    private SolicitudUsuario solicitudDeUsuario(String nombre) {
        return new SolicitudUsuario("Usuario " + nombre, correoDe(nombre), "ClavePrueba2026", "VENDEDOR");
    }

    private SolicitudProducto solicitudDeProducto(String codigo) {
        return new SolicitudProducto(empresa.categoriaId, empresa.proveedorId, codigo, null, null,
                "Producto " + codigo, null, null, new BigDecimal("1000.00"), 1, null,
                new SolicitudPrecio(new BigDecimal("20"), null), null);
    }

    /**
     * Inserta {@code cantidad} productos con códigos {@code prefijo + 1..cantidad}, sin pasar por el servicio
     * (que ya pone el tope). Hasta 500 por llamada: el límite de recursión de las consultas con WITH RECURSIVE
     * en MySQL es 1000.
     */
    private void insertarProductos(String prefijo, int cantidad, boolean activos) {
        jdbc.sql("""
                INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku, nombre, costo, activo)
                SELECT :e, :c, :p, CONCAT(:prefijo, n.i), CONCAT(:prefijo, n.i), CONCAT('Producto ', n.i), 1000, :activo
                  FROM (WITH RECURSIVE s(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM s WHERE i < :cantidad)
                        SELECT i FROM s) n
                """)
                .param("e", empresa.empresaId).param("c", empresa.categoriaId).param("p", empresa.proveedorId)
                .param("prefijo", prefijo + "-" + empresa.marca + "-")
                .param("cantidad", cantidad).param("activo", activos ? 1 : 0)
                .update();
    }

    /** Lanza las dos altas a la vez desde la misma barrera y dice, de cada una, «creado» o «limite». */
    private List<String> alaVez(Callable<?> una, Callable<?> otra) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CyclicBarrier salida = new CyclicBarrier(2);
        try {
            List<Future<String>> altas = new ArrayList<>();
            for (Callable<?> alta : List.of(una, otra)) {
                altas.add(hilos.submit(() -> {
                    empresa.entrar();
                    try {
                        salida.await(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
                        alta.call();
                        return "creado";
                    } catch (LimitePlanException e) {
                        return "limite";
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }
            List<String> resultados = new ArrayList<>();
            for (Future<String> alta : altas) {
                try {
                    resultados.add(alta.get(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    resultados.add("error: " + e.getCause());
                }
            }
            return resultados;
        } finally {
            hilos.shutdownNow();
            hilos.awaitTermination(ESPERA_MAXIMA_EN_SEGUNDOS, TimeUnit.SECONDS);
        }
    }
}

package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.modelo.Categoria;
import co.com.bspstore.sgip.modelo.Proveedor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Una empresa con su administrador, una categoría y un proveedor, para las
 * pruebas con base que necesitan datos propios. Se borra entera al terminar,
 * de las hojas hacia la raíz, de modo que no depende de la demostración ni del
 * orden de las pruebas.
 */
public final class EmpresaDePrueba {

    // De las hojas a la raíz: lo de la caja (devoluciones, saldos, pagos, líneas, ventas, consecutivos) cuelga de los
    // turnos, los clientes, los medios, los productos y los usuarios, así que va antes que ellos.
    private static final List<String> TABLAS = List.of("movimientos_saldo", "reembolsos", "devolucion_items",
            "devoluciones", "saldos_cliente", "pagos_venta", "venta_items", "domicilios_venta", "ventas",
            "cotizacion_items", "cotizaciones", "consecutivos", "recepciones", "orden_compra_items",
            "ordenes_compra", "historico_costos", "detalle_carga_precios", "cargas_precios",
            "movimientos_inventario", "reglas_iva", "reglas_margen", "producto_imagenes", "productos", "proveedores",
            "categorias", "cierres_caja", "clientes", "medios_pago", "usuarios", "suscripciones",
            "empresa_config",
            "empresas");

    public final Integer empresaId;
    public final Integer usuarioId;
    public final Integer categoriaId;
    public final Integer proveedorId;
    public final String marca;

    private EmpresaDePrueba(Integer empresaId, Integer usuarioId, Integer categoriaId,
                            Integer proveedorId, String marca) {
        this.empresaId = empresaId;
        this.usuarioId = usuarioId;
        this.categoriaId = categoriaId;
        this.proveedorId = proveedorId;
        this.marca = marca;
    }

    public static EmpresaDePrueba crear(String nombre, RepositorioPlataforma plataforma, JdbcClient jdbc,
                                 CategoriaRepositorio categorias, ProveedorRepositorio proveedores) {
        String marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        Integer empresa = plataforma.insertarEmpresa("E" + marca, nombre + " " + marca,
                null, null, null);
        jdbc.sql("""
                INSERT INTO usuarios (empresa_id, rol_id, nombre, correo, clave_hash)
                VALUES (:empresa, (SELECT rol_id FROM roles WHERE nombre = 'ADMINISTRADOR'),
                        'Prueba', :correo, 'no-sirve-para-ingresar')
                """)
                .param("empresa", empresa)
                .param("correo", "prueba-" + marca.toLowerCase() + "@ejemplo.co")
                .update();
        Integer usuario = jdbc.sql("SELECT usuario_id FROM usuarios WHERE empresa_id = :empresa")
                .param("empresa", empresa)
                .query(Integer.class).single();
        // Una prueba gratuita vigente con plan guardado Pro: las pruebas con base no son de planes, y sin esta fila
        // la empresa quedaría en Emprende (sin suscripción rige el más restrictivo) y no podría importar,
        // vender a domicilio ni crear órdenes. Las pruebas de planes cambian el plan con conPlan.
        jdbc.sql("""
                INSERT INTO suscripciones (empresa_id, plan, inicio_prueba, fin_prueba, estado)
                VALUES (:e, 'PRO', :inicio, :fin, 'PRUEBA')
                """).param("e", empresa).param("inicio", LocalDate.now().minusDays(1))
                .param("fin", LocalDate.now().plusDays(20)).update();
        Integer categoria = categorias.save(new Categoria(empresa, "Prueba", null)).getId();
        Integer proveedor = proveedores.save(new Proveedor(empresa, "Proveedor", "P" + marca)).getId();
        return new EmpresaDePrueba(empresa, usuario, categoria, proveedor, marca);
    }

    /** Deja a este hilo autenticado como el administrador de la empresa. */
    public void entrar() {
        var u = new UsuarioAutenticado(usuarioId, "prueba@ejemplo.co", "ADMINISTRADOR", empresaId);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
    }

    /**
     * Deja a la empresa con ese plan y ya activa, sin prueba: el plan efectivo es el guardado. Para las pruebas
     * que comprueban lo que un plan no incluye.
     */
    public void conPlan(JdbcClient jdbc, String plan) {
        jdbc.sql("UPDATE suscripciones SET plan = :p, estado = 'AL_DIA' WHERE empresa_id = :e")
                .param("p", plan).param("e", empresaId).update();
        jdbc.sql("UPDATE empresas SET estado = 'ACTIVA' WHERE empresa_id = :e")
                .param("e", empresaId).update();
    }

    /**
     * Deja a la empresa en modo consulta por prueba vencida, con el plan guardado que se diga: sigue en PRUEBA y
     * su último día de prueba ya pasó. Las dos fechas van al pasado juntas porque la tabla exige que el fin no
     * sea anterior al inicio.
     */
    public void conPruebaVencida(JdbcClient jdbc, String plan) {
        jdbc.sql("""
                UPDATE suscripciones
                   SET plan = :p, estado = 'PRUEBA',
                       inicio_prueba = CURDATE() - INTERVAL 40 DAY, fin_prueba = CURDATE() - INTERVAL 5 DAY
                 WHERE empresa_id = :e
                """).param("p", plan).param("e", empresaId).update();
        jdbc.sql("UPDATE empresas SET estado = 'PRUEBA' WHERE empresa_id = :e")
                .param("e", empresaId).update();
    }

    /** Deja a la empresa DESACTIVADA (modo consulta por decisión de la plataforma), sin tocar su plan. */
    public void desactivar(JdbcClient jdbc) {
        jdbc.sql("UPDATE empresas SET estado = 'DESACTIVADA' WHERE empresa_id = :e")
                .param("e", empresaId).update();
    }

    public void borrar(JdbcClient jdbc) {
        SecurityContextHolder.clearContext();
        for (String tabla : TABLAS) {
            jdbc.sql("DELETE FROM " + tabla + " WHERE empresa_id = :empresa")
                    .param("empresa", empresaId)
                    .update();
        }
    }
}

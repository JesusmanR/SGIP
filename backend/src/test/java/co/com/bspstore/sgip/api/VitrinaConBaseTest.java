package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.CategoriaRepositorio;
import co.com.bspstore.sgip.datos.EmpresaDePrueba;
import co.com.bspstore.sgip.datos.ProveedorRepositorio;
import co.com.bspstore.sgip.datos.RepositorioCatalogoPublico;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.AlmacenArchivos;
import co.com.bspstore.sgip.logica.GeneradorDeClave;
import co.com.bspstore.sgip.modelo.Categoria;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * El catálogo público contra el esquema real (spec del catálogo QR, §4.4 y §8): la puerta de una consulta, el
 * 404 único, la lista blanca de campos, los precios, la paginación, las cabeceras y el costo en sentencias.
 *
 * Las peticiones van sin sesión, por la cadena de seguridad real, salvo la que prueba que una sesión ajena no
 * cambia nada. Cada prueba crea sus empresas con {@link EmpresaDePrueba} y las borra al terminar, junto con los
 * archivos que escribió en el almacén.
 */
@Tag("conBase")
@SpringBootTest
@AutoConfigureMockMvc
@Import(ContadorDeSentencias.class)
class VitrinaConBaseTest {

    private static final String BASE = "/api/v1/publico/catalogos/";
    private static final String CLAVE_QUE_NO_EXISTE = "Zz9_-".repeat(6) + "Zz";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioCatalogoPublico catalogo;
    @Autowired AlmacenArchivos almacen;
    private final JsonMapper json = JsonMapper.builder().build();

    private EmpresaDePrueba a;
    private EmpresaDePrueba b;
    private String clave;
    private String claveDeB;
    private int sku;
    private final List<String> archivos = new ArrayList<>();

    @BeforeEach
    void prepararDosEmpresasPublicadas() {
        a = EmpresaDePrueba.crear("Vitrina A", plataforma, jdbc, categorias, proveedores);
        a.conPlan(jdbc, "PRO");
        b = EmpresaDePrueba.crear("Vitrina B", plataforma, jdbc, categorias, proveedores);
        b.conPlan(jdbc, "PRO");
        clave = publicar(a);
        claveDeB = publicar(b);
    }

    @AfterEach
    void borrarLoQueCreo() {
        archivos.forEach(almacen::borrar);
        a.borrar(jdbc);
        b.borrar(jdbc);
    }

    private String publicar(EmpresaDePrueba empresa) {
        String nueva = new GeneradorDeClave().nueva();
        assertTrue(catalogo.guardarClave(empresa.empresaId, nueva));
        catalogo.guardarActivo(empresa.empresaId, true);
        return nueva;
    }

    // ------------------------------------------------------------------ ayudas de datos

    /** Un producto activo de la empresa en su categoría de siempre, sin ninguna regla de precio. */
    private Integer producto(EmpresaDePrueba e, String nombre, int existencia) {
        return producto(e, e.categoriaId, nombre, existencia, true);
    }

    private Integer producto(EmpresaDePrueba e, Integer categoria, String nombre, int existencia, boolean activo) {
        String numero = e.marca + "-" + (++sku);
        jdbc.sql("""
                INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku, codigo_barras,
                                       nombre, presentacion, costo, existencia, activo)
                VALUES (:e, :c, :p, :codigo, :sku, NULL, :nombre, 'caja x 2', 1000, :existencia, :activo)
                """)
                .param("e", e.empresaId).param("c", categoria).param("p", e.proveedorId)
                .param("codigo", "COD-" + numero).param("sku", "SKU-" + numero)
                .param("nombre", nombre).param("existencia", existencia).param("activo", activo)
                .update();
        return jdbc.sql("SELECT producto_id FROM productos WHERE empresa_id = :e AND sku = :sku")
                .param("e", e.empresaId).param("sku", "SKU-" + numero).query(Integer.class).single();
    }

    private Integer categoria(EmpresaDePrueba e, String nombre) {
        return categorias.save(new Categoria(e.empresaId, nombre, null)).getId();
    }

    private void reglaDeMargen(EmpresaDePrueba e) {
        jdbc.sql("""
                INSERT INTO reglas_margen (empresa_id, categoria_id, proveedor_id, forma_pago, forma_calculo,
                                           factor, vigente_desde, vigente_hasta)
                VALUES (:e, NULL, NULL, 'CONTADO', 'SOBRE_COSTO', 1.2000, CURDATE() - INTERVAL 10 MONTH, NULL)
                """).param("e", e.empresaId).update();
    }

    private void responsableDeIva(EmpresaDePrueba e) {
        jdbc.sql("""
                INSERT INTO empresa_config (empresa_id, responsable_iva, aplica_exclusion_umbral)
                VALUES (:e, TRUE, TRUE)
                ON DUPLICATE KEY UPDATE responsable_iva = TRUE, aplica_exclusion_umbral = TRUE
                """).param("e", e.empresaId).update();
    }

    private void iva19(EmpresaDePrueba e) {
        jdbc.sql("""
                INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
                SELECT :e, NULL, NULL, t.tipo_impuesto_id, CURDATE() - INTERVAL 10 MONTH
                  FROM tipos_impuesto t WHERE t.codigo = 'IVA_19'
                """).param("e", e.empresaId).update();
    }

    private static byte[] png(int lado) {
        try {
            var salida = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(lado, lado, BufferedImage.TYPE_INT_RGB), "png", salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private String guardarArchivo(EmpresaDePrueba e, String carpeta, byte[] bytes) {
        String ruta = almacen.guardar(bytes, e.empresaId, carpeta);
        archivos.add(ruta);
        return ruta;
    }

    /** Una imagen principal con su miniatura y su original, que son distintas a propósito. */
    private void imagenPrincipal(EmpresaDePrueba e, Integer producto, byte[] original, byte[] miniatura) {
        String ruta = guardarArchivo(e, "productos", original);
        String ruta2 = miniatura == null ? null : guardarArchivo(e, "productos", miniatura);
        jdbc.sql("""
                INSERT INTO producto_imagenes (empresa_id, producto_id, ruta, miniatura_ruta, orden, principal, bytes)
                VALUES (:e, :p, :ruta, :mini, 1, TRUE, :bytes)
                """).param("e", e.empresaId).param("p", producto).param("ruta", ruta)
                .param("mini", ruta2).param("bytes", original.length).update();
    }

    private void logo(EmpresaDePrueba e, byte[] bytes) {
        String ruta = guardarArchivo(e, "logo", bytes);
        jdbc.sql("UPDATE empresas SET logo_ruta = :ruta WHERE empresa_id = :e")
                .param("ruta", ruta).param("e", e.empresaId).update();
    }

    private BigDecimal totalContadoEnLaVista(Integer producto) {
        return jdbc.sql("SELECT total_contado FROM v_precios_producto WHERE producto_id = :p")
                .param("p", producto).query(BigDecimal.class).optional().orElse(null);
    }

    // ------------------------------------------------------------------ ayudas de peticiones

    private MvcResult pedir(String ruta) throws Exception {
        return mvc.perform(get(ruta)).andReturn();
    }

    private String cuerpo(String ruta) throws Exception {
        return pedir(ruta).getResponse().getContentAsString();
    }

    /** La página de productos pedida con parámetros sin codificar a mano (pares nombre, valor); espera un 200. */
    private JsonNode productos(String claveDeLaEmpresa, String... pares) throws Exception {
        var peticion = get(BASE + claveDeLaEmpresa + "/productos");
        for (int i = 0; i < pares.length; i += 2) {
            peticion.param(pares[i], pares[i + 1]);
        }
        MvcResult r = mvc.perform(peticion).andReturn();
        assertEquals(200, r.getResponse().getStatus(), r.getResponse().getContentAsString());
        return json.readTree(r.getResponse().getContentAsString());
    }

    private static List<String> nombres(JsonNode pagina) {
        List<String> nombres = new ArrayList<>();
        pagina.get("elementos").forEach(p -> nombres.add(p.get("nombre").asString()));
        return nombres;
    }

    private RequestPostProcessor comoAdminDe(EmpresaDePrueba e) {
        var u = new UsuarioAutenticado(e.usuarioId, "prueba@ejemplo.co", "ADMINISTRADOR", e.empresaId);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    // ------------------------------------------------------------------ el 404 único

    @Test
    void el404EsIdenticoEnTodasLasCausas() throws Exception {
        Map<String, String> cuerpos = new LinkedHashMap<>();
        Map<String, Integer> estados = new LinkedHashMap<>();
        Integer propio = producto(a, "Propio sin imagen", 5);
        Integer ajeno = producto(b, "Ajeno", 5);
        imagenPrincipal(b, ajeno, png(8), png(4));

        registrar(cuerpos, estados, "forma inválida", BASE + "corta");
        registrar(cuerpos, estados, "clave inexistente", BASE + CLAVE_QUE_NO_EXISTE);

        catalogo.guardarActivo(a.empresaId, false);
        registrar(cuerpos, estados, "apagado", BASE + clave);
        catalogo.guardarActivo(a.empresaId, true);

        a.desactivar(jdbc);
        registrar(cuerpos, estados, "DESACTIVADA", BASE + clave);

        a.conPruebaVencida(jdbc, "PRO");
        registrar(cuerpos, estados, "prueba vencida con Pro guardado", BASE + clave);

        a.conPlan(jdbc, "CRECE");
        registrar(cuerpos, estados, "plan Crece", BASE + clave);
        registrar(cuerpos, estados, "plan Crece, productos", BASE + clave + "/productos");

        a.conPlan(jdbc, "PRO");
        registrar(cuerpos, estados, "producto ajeno", BASE + clave + "/productos/" + ajeno + "/imagen");
        registrar(cuerpos, estados, "producto sin imagen", BASE + clave + "/productos/" + propio + "/imagen");
        registrar(cuerpos, estados, "producto que no existe", BASE + clave + "/productos/999999999/imagen");
        registrar(cuerpos, estados, "producto no numérico", BASE + clave + "/productos/abc/imagen");
        registrar(cuerpos, estados, "negocio sin logo", BASE + clave + "/logo");

        String primero = cuerpos.values().iterator().next();
        cuerpos.forEach((causa, texto) -> {
            assertEquals(404, estados.get(causa), causa);
            assertEquals(primero, texto, "el cuerpo de «" + causa + "» difiere de los demás");
        });
        // Y es el cuerpo fijo, no uno cualquiera repetido.
        JsonNode problema = json.readTree(primero);
        assertEquals("Catálogo no disponible", problema.get("title").asString());
        assertEquals("Este catálogo no está disponible.", problema.get("detail").asString());
    }

    private void registrar(Map<String, String> cuerpos, Map<String, Integer> estados, String causa, String ruta)
            throws Exception {
        MvcResult r = pedir(ruta);
        cuerpos.put(causa, r.getResponse().getContentAsString());
        estados.put(causa, r.getResponse().getStatus());
    }

    @Test
    void el400NoRepiteLaClaveNiLaRuta() throws Exception {
        for (String ruta : List.of("/productos?pagina=-1", "/productos?pagina=abc", "/productos?categoria=x",
                "/productos?busqueda=" + "x".repeat(61))) {
            MvcResult r = pedir(BASE + clave + ruta);
            String texto = r.getResponse().getContentAsString();

            assertEquals(400, r.getResponse().getStatus(), ruta);
            assertFalse(texto.contains(clave), "el 400 repite la clave en " + ruta + ": " + texto);
            assertFalse(texto.contains("catalogos"), "el 400 repite la ruta: " + texto);
        }
    }

    @Test
    void conLaPruebaVigenteYEmprendeGuardadoElCatalogoPublicadoResponde200() throws Exception {
        // Empresa recién creada: en PRUEBA con 20 días por delante, sin conPlan. El plan guardado es Emprende,
        // pero con la prueba vigente rige Pro y el catálogo se ve.
        EmpresaDePrueba nueva = EmpresaDePrueba.crear("Vitrina Prueba", plataforma, jdbc, categorias, proveedores);
        try {
            jdbc.sql("UPDATE suscripciones SET plan = 'EMPRENDE' WHERE empresa_id = :e")
                    .param("e", nueva.empresaId).update();
            producto(nueva, "Visible en prueba", 5);
            String claveNueva = publicar(nueva);

            assertEquals(200, pedir(BASE + claveNueva).getResponse().getStatus());
            assertEquals(List.of("Visible en prueba"), nombres(productos(claveNueva)));

            // Y al vencer la prueba con Emprende guardado deja de verse.
            nueva.conPruebaVencida(jdbc, "EMPRENDE");
            assertEquals(404, pedir(BASE + claveNueva).getResponse().getStatus());
        } finally {
            nueva.borrar(jdbc);
        }
    }

    @Test
    void paginaNegativaConClaveInexistenteDa404YConClaveValidaDa400() throws Exception {
        MvcResult sinClave = pedir(BASE + CLAVE_QUE_NO_EXISTE + "/productos?pagina=-1");
        assertEquals(404, sinClave.getResponse().getStatus());

        MvcResult conClave = pedir(BASE + clave + "/productos?pagina=-1");
        assertEquals(400, conClave.getResponse().getStatus());
        // La mala forma de la clave tampoco deja pasar a un 400.
        assertEquals(404, pedir(BASE + "corta/productos?pagina=-1").getResponse().getStatus());
        assertEquals(404, pedir(BASE + CLAVE_QUE_NO_EXISTE + "/productos?busqueda=" + "x".repeat(61))
                .getResponse().getStatus());
    }

    @Test
    void laClaveAnteriorDa404TrasCambiarla() throws Exception {
        assertEquals(200, pedir(BASE + clave).getResponse().getStatus());

        String nueva = new GeneradorDeClave().nueva();
        assertTrue(catalogo.guardarClave(a.empresaId, nueva));

        assertEquals(404, pedir(BASE + clave).getResponse().getStatus());
        assertEquals(404, pedir(BASE + clave + "/productos").getResponse().getStatus());
        assertEquals(200, pedir(BASE + nueva).getResponse().getStatus());
    }

    @Test
    void laClaveDistingueMayusculas() throws Exception {
        String cambiada = clave.chars()
                .mapToObj(c -> String.valueOf((char) (Character.isUpperCase(c) ? Character.toLowerCase(c)
                        : Character.toUpperCase(c))))
                .reduce("", String::concat);
        // Solo vale la prueba si la clave tiene alguna letra que cambie con las mayúsculas.
        if (!cambiada.equals(clave)) {
            assertEquals(404, pedir(BASE + cambiada).getResponse().getStatus());
        }
        assertEquals(200, pedir(BASE + clave).getResponse().getStatus());
    }

    @Test
    void el404NoRepiteLaClave() throws Exception {
        for (String pedida : List.of(CLAVE_QUE_NO_EXISTE, "corta", clave)) {
            catalogo.guardarActivo(a.empresaId, !pedida.equals(clave));
            for (String ruta : List.of("", "/productos", "/productos/1/imagen", "/logo")) {
                String texto = cuerpo(BASE + pedida + ruta);
                assertFalse(texto.contains(pedida), "el 404 repite la clave en " + ruta + ": " + texto);
                assertFalse(texto.contains("catalogos"), "el 404 repite la ruta: " + texto);
            }
        }
    }

    // ------------------------------------------------------------------ qué se muestra

    @Test
    void noMuestraInactivosNiDeOtraEmpresa() throws Exception {
        Integer soloInactivos = categoria(a, "Solo inactivos");
        producto(a, "Alfa visible", 5);
        producto(a, a.categoriaId, "Alfa inactivo", 5, false);
        producto(a, soloInactivos, "Beta inactivo", 5, false);
        producto(b, "Gamma de B", 5);

        JsonNode pagina = productos(clave);
        assertEquals(List.of("Alfa visible"), nombres(pagina));
        assertEquals(1, pagina.get("total").asInt());

        JsonNode vitrina = json.readTree(cuerpo(BASE + clave));
        List<String> categoriasVistas = new ArrayList<>();
        vitrina.get("categorias").forEach(c -> categoriasVistas.add(c.get("nombre").asString()));
        assertEquals(List.of("Prueba"), categoriasVistas, "solo las categorías con productos activos de esta empresa");
        assertFalse(vitrina.get("tieneLogo").asBoolean());
        assertTrue(vitrina.get("negocio").asString().startsWith("Vitrina A"));
    }

    @Test
    void conSesionDeBMuestraLosProductosDeA() throws Exception {
        producto(a, "Solo de A", 5);
        producto(b, "Solo de B", 5);

        MvcResult r = mvc.perform(get(BASE + clave + "/productos").with(comoAdminDe(b))).andReturn();

        assertEquals(200, r.getResponse().getStatus());
        assertEquals(List.of("Solo de A"), nombres(json.readTree(r.getResponse().getContentAsString())));
    }

    @Test
    void buscarPorSkuOCodigoNoLoDevuelve() throws Exception {
        Integer id = producto(a, "Bujía de platino", 5);
        jdbc.sql("UPDATE productos SET sku = 'SKU-ZZ9', codigo = 'COD-ZZ9', codigo_barras = '7701234567890' "
                + "WHERE producto_id = :p").param("p", id).update();

        assertEquals(0, productos(clave, "busqueda", "SKU-ZZ9").get("total").asInt());
        assertEquals(0, productos(clave, "busqueda", "COD-ZZ9").get("total").asInt());
        assertEquals(0, productos(clave, "busqueda", "7701234567890").get("total").asInt());
        assertEquals(0, productos(clave, "busqueda", "ZZ9").get("total").asInt());
        assertEquals(List.of("Bujía de platino"), nombres(productos(clave, "busqueda", "bujia")));
        assertEquals(List.of("Bujía de platino"), nombres(productos(clave, "busqueda", "Platino")));
    }

    @Test
    void losComodinesDeLaBusquedaSeBuscanLiteralesYNoSeComenPorTodo() throws Exception {
        producto(a, "Aceite 20W50", 5);
        producto(a, "Descuento 50% marzo", 5);

        assertEquals(List.of("Descuento 50% marzo"), nombres(productos(clave, "busqueda", "50%")));
        assertEquals(1, productos(clave, "busqueda", "%").get("total").asInt(), "«%» solo encuentra el que lo trae");
        assertEquals(0, productos(clave, "busqueda", "_").get("total").asInt());
    }

    @Test
    void elJsonNoTraeCamposPrivados() throws Exception {
        Integer id = producto(a, "Filtro de aire", 7);
        imagenPrincipal(a, id, png(8), png(4));
        logo(a, png(6));
        reglaDeMargen(a);

        for (String ruta : List.of(BASE + clave, BASE + clave + "/productos")) {
            String texto = cuerpo(ruta);
            for (String prohibido : List.of("costo", "existencia", "proveedor", "sku", "codigoBarras",
                    "codigo", "empresaId", "estadoStock")) {
                assertFalse(texto.contains(prohibido), ruta + " trae «" + prohibido + "»: " + texto);
            }
        }
        // Y los campos que sí lleva son exactamente los de la lista blanca.
        JsonNode primero = productos(clave).get("elementos").get(0);
        List<String> campos = new ArrayList<>();
        primero.propertyNames().forEach(campos::add);
        assertEquals(List.of("categoria", "disponible", "nombre", "precio", "presentacion", "productoId",
                "tieneImagen"), campos.stream().sorted().toList());
    }

    // ------------------------------------------------------------------ precio y disponibilidad

    @Test
    void precioNuloSinReglaDeMargenYConTributacionSinConfigurar() throws Exception {
        Integer id = producto(a, "Pastilla de freno", 5);

        // Sin ninguna regla de margen no hay total de contado.
        assertEquals(null, totalContadoEnLaVista(id));
        assertTrue(productos(clave).get("elementos").get(0).get("precio").isNull());

        // Con la regla de margen y una empresa responsable de IVA sin regla de IVA, el total existe pero puede
        // no traer el impuesto: la página no muestra un precio menor que el del mostrador.
        reglaDeMargen(a);
        responsableDeIva(a);
        Integer sinConfigurar = jdbc.sql("SELECT tributacion_sin_configurar FROM v_precios_producto "
                + "WHERE producto_id = :p").param("p", id).query(Integer.class).single();
        assertEquals(1, sinConfigurar, "la preparación no dejó la tributación sin configurar");
        assertTrue(totalContadoEnLaVista(id) != null, "el total de la vista debería existir");
        assertTrue(productos(clave).get("elementos").get(0).get("precio").isNull());

        // Con la regla de IVA, el precio es el total de contado de la vista, con el impuesto.
        iva19(a);
        BigDecimal esperado = totalContadoEnLaVista(id);
        BigDecimal visto = productos(clave).get("elementos").get(0).get("precio").decimalValue();
        assertEquals(0, esperado.compareTo(visto), "esperaba " + esperado + " y la página dio " + visto);
        assertTrue(visto.compareTo(new BigDecimal("1200")) > 0, "el total debe llevar el IVA: " + visto);
    }

    @Test
    void disponibleEsExistenciaMayorQueCero() throws Exception {
        producto(a, "A agotado", 0);
        producto(a, "B critico", 3);
        producto(a, "C normal", 50);

        Map<String, Boolean> disponibles = new LinkedHashMap<>();
        productos(clave).get("elementos").forEach(
                p -> disponibles.put(p.get("nombre").asString(), p.get("disponible").asBoolean()));

        // Crítico (por debajo del mínimo) sigue disponible: se decide por la existencia, no por el estado de stock.
        assertEquals(Map.of("A agotado", false, "B critico", true, "C normal", true), disponibles);
    }

    // ------------------------------------------------------------------ paginación

    @Test
    void paginacionDe24() throws Exception {
        for (int i = 0; i < 60; i++) {
            producto(a, String.format("Prod %03d", i), 5);
        }

        JsonNode cero = productos(clave);
        JsonNode una = productos(clave, "pagina", "1");
        JsonNode dos = productos(clave, "pagina", "2");
        JsonNode tres = productos(clave, "pagina", "3");

        assertEquals(24, cero.get("elementos").size());
        assertEquals(24, una.get("elementos").size());
        assertEquals(12, dos.get("elementos").size());
        assertEquals(0, tres.get("elementos").size(), "pasada la última página viene vacía");
        for (JsonNode p : List.of(cero, una, dos, tres)) {
            assertEquals(60, p.get("total").asInt());
            assertEquals(24, p.get("tamano").asInt());
        }
        assertEquals(0, cero.get("pagina").asInt());
        assertEquals(3, tres.get("pagina").asInt());

        List<String> todos = new ArrayList<>();
        for (JsonNode p : List.of(cero, una, dos)) {
            todos.addAll(nombres(p));
        }
        assertEquals(60, todos.stream().distinct().count(), "ninguno se repite");
        assertEquals(todos.stream().sorted().toList(), todos, "por nombre");

        // El total respeta los filtros.
        JsonNode filtrado = productos(clave, "busqueda", "Prod 05");
        assertEquals(10, filtrado.get("total").asInt());
        assertEquals(10, filtrado.get("elementos").size());
        JsonNode porCategoria = productos(clave, "categoria", "" + a.categoriaId);
        assertEquals(60, porCategoria.get("total").asInt());
        assertEquals(0, productos(clave, "categoria", "" + b.categoriaId).get("total").asInt());

        assertEquals(400, pedir(BASE + clave + "/productos?pagina=-1").getResponse().getStatus());
        assertEquals(400, pedir(BASE + clave + "/productos?pagina=abc").getResponse().getStatus());
        assertEquals(400, pedir(BASE + clave + "/productos?categoria=abc").getResponse().getStatus());
        assertEquals(400, pedir(BASE + clave + "/productos?busqueda=" + "x".repeat(61)).getResponse().getStatus());
        assertEquals(200, pedir(BASE + clave + "/productos?busqueda=" + "x".repeat(60)).getResponse().getStatus());
        // El tamaño no se acepta como parámetro.
        assertEquals(24, productos(clave, "tamano", "1000").get("elementos").size());
    }

    @Test
    void nombresIgualesSeDesempatanPorIdentificadorYNoSeRepitenEntrePaginas() throws Exception {
        for (int i = 0; i < 30; i++) {
            producto(a, "Mismo nombre", 5);
        }
        List<Integer> vistos = new ArrayList<>();
        for (JsonNode p : List.of(productos(clave), productos(clave, "pagina", "1"))) {
            p.get("elementos").forEach(e -> vistos.add(e.get("productoId").asInt()));
        }

        assertEquals(30, vistos.stream().distinct().count());
        assertEquals(vistos.stream().sorted().toList(), vistos);
    }

    // ------------------------------------------------------------------ archivos

    @Test
    void laImagenEsLaMiniaturaGuardadaDelProductoPrincipal() throws Exception {
        Integer id = producto(a, "Con foto", 5);
        byte[] miniatura = png(4);
        byte[] original = png(16);
        imagenPrincipal(a, id, original, miniatura);

        MvcResult r = pedir(BASE + clave + "/productos/" + id + "/imagen");

        assertEquals(200, r.getResponse().getStatus());
        assertArrayEquals(miniatura, r.getResponse().getContentAsByteArray());
        assertNotEquals(original.length, r.getResponse().getContentAsByteArray().length);
        assertTrue(r.getResponse().getContentType().startsWith("image/"), r.getResponse().getContentType());
        assertTrue(productos(clave).get("elementos").get(0).get("tieneImagen").asBoolean());
    }

    @Test
    void sinMiniaturaGuardadaOSiNoEsLaPrincipalOSiEstaInactivoDa404() throws Exception {
        Integer sinMiniatura = producto(a, "Sin miniatura", 5);
        imagenPrincipal(a, sinMiniatura, png(16), null);
        Integer inactivo = producto(a, a.categoriaId, "Inactivo", 5, false);
        imagenPrincipal(a, inactivo, png(16), png(4));
        Integer secundaria = producto(a, "Solo secundaria", 5);
        String ruta = guardarArchivo(a, "productos", png(16));
        String mini = guardarArchivo(a, "productos", png(4));
        jdbc.sql("""
                INSERT INTO producto_imagenes (empresa_id, producto_id, ruta, miniatura_ruta, orden, principal, bytes)
                VALUES (:e, :p, :ruta, :mini, 1, FALSE, 10)
                """).param("e", a.empresaId).param("p", secundaria).param("ruta", ruta).param("mini", mini).update();

        for (Integer id : List.of(sinMiniatura, inactivo, secundaria)) {
            assertEquals(404, pedir(BASE + clave + "/productos/" + id + "/imagen").getResponse().getStatus(), "" + id);
        }
        // «tieneImagen» dice lo mismo que la ruta: sin miniatura no promete una imagen que daría 404.
        for (JsonNode p : productos(clave).get("elementos")) {
            assertFalse(p.get("tieneImagen").asBoolean(), p.get("nombre").asString());
        }
    }

    @Test
    void elLogoSaleDelNegocioDeLaClave() throws Exception {
        byte[] deA = png(6);
        logo(a, deA);
        logo(b, png(10));

        MvcResult r = pedir(BASE + clave + "/logo");

        assertEquals(200, r.getResponse().getStatus());
        assertArrayEquals(deA, r.getResponse().getContentAsByteArray());
        assertTrue(json.readTree(cuerpo(BASE + clave)).get("tieneLogo").asBoolean());
    }

    @Test
    void siElArchivoSePerdioDelDiscoDa404() throws Exception {
        logo(a, png(6));
        jdbc.sql("UPDATE empresas SET logo_ruta = 'empresa-0/logo/no-existe.png' WHERE empresa_id = :e")
                .param("e", a.empresaId).update();

        assertEquals(404, pedir(BASE + clave + "/logo").getResponse().getStatus());
    }

    // ------------------------------------------------------------------ cabeceras

    @Test
    void cabecerasEnExitoErrorEImagen() throws Exception {
        Integer id = producto(a, "Con foto", 5);
        imagenPrincipal(a, id, png(16), png(4));
        logo(a, png(6));

        List<MvcResult> respuestas = new ArrayList<>();
        respuestas.add(pedir(BASE + clave));
        respuestas.add(pedir(BASE + clave + "/productos"));
        respuestas.add(pedir(BASE + clave + "/productos/" + id + "/imagen"));
        respuestas.add(pedir(BASE + clave + "/logo"));
        respuestas.add(pedir(BASE + clave + "/productos?pagina=-1"));
        respuestas.add(pedir(BASE + CLAVE_QUE_NO_EXISTE));
        respuestas.add(pedir(BASE + "corta/logo"));
        respuestas.add(pedir(BASE + clave + "/productos/999999/imagen"));
        respuestas.add(mvc.perform(post(BASE + clave)).andReturn());

        List<Integer> estados = respuestas.stream().map(r -> r.getResponse().getStatus()).toList();
        assertEquals(List.of(200, 200, 200, 200, 400, 404, 404, 404, 401), estados);
        for (MvcResult r : respuestas) {
            var respuesta = r.getResponse();
            String donde = respuesta.getStatus() + " " + r.getRequest().getRequestURI();
            assertEquals("no-store", respuesta.getHeader("Cache-Control"), donde);
            assertEquals("no-referrer", respuesta.getHeader("Referrer-Policy"), donde);
            assertEquals("noindex", respuesta.getHeader("X-Robots-Tag"), donde);
        }
    }

    // ------------------------------------------------------------------ costo en sentencias

    @Test
    void presupuestoDeSentenciasNoDependeDelVolumen() throws Exception {
        for (int i = 0; i < 3; i++) {
            Integer id = producto(a, "Pocos " + i, 5);
            imagenPrincipal(a, id, png(16), png(4));
        }
        logo(a, png(6));
        Integer conImagen = jdbc.sql("SELECT MIN(producto_id) FROM productos WHERE empresa_id = :e")
                .param("e", a.empresaId).query(Integer.class).single();

        Map<String, Integer> pocos = contar(conImagen);

        for (int i = 0; i < 27; i++) {
            Integer id = producto(a, "Muchos " + i, 5);
            imagenPrincipal(a, id, png(16), png(4));
        }
        Map<String, Integer> muchos = contar(conImagen);

        assertEquals(pocos, muchos, "con más productos cambió el número de sentencias");
        pocos.forEach((ruta, n) -> assertTrue(n > 0, ruta + " no contó ninguna sentencia: el contador no mide"));
        // La puerta y, a lo sumo, dos consultas más.
        pocos.forEach((ruta, n) -> assertTrue(n <= 3, ruta + " preparó " + n + " sentencias"));
    }

    private Map<String, Integer> contar(Integer productoConImagen) throws Exception {
        Map<String, Integer> conteos = new LinkedHashMap<>();
        Map<String, String> rutas = new LinkedHashMap<>();
        rutas.put("vitrina", BASE + clave);
        rutas.put("productos", BASE + clave + "/productos");
        rutas.put("imagen", BASE + clave + "/productos/" + productoConImagen + "/imagen");
        rutas.put("logo", BASE + clave + "/logo");
        for (var ruta : rutas.entrySet()) {
            ContadorDeSentencias.vaciar();
            MvcResult r = pedir(ruta.getValue());
            assertEquals(200, r.getResponse().getStatus(), ruta.getKey());
            conteos.put(ruta.getKey(), ContadorDeSentencias.leer().size());
        }
        return conteos;
    }
}

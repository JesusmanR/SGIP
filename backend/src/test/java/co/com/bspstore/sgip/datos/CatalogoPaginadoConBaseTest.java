package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.ProductoEnCatalogo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Las páginas del catálogo (RF-16) contra la base real: recorridas de principio a fin juntan todos los productos sin
 * repetir ni saltar ninguno, aunque muchos se llamen igual; el total cuenta lo mismo que la lista; y nada es de otra
 * empresa.
 *
 * Los nombres se repiten en bloques de siete, de modo que el bloque de los productos 22 a 28 cruza el límite entre
 * la página 0 y la 1. Ordenar solo por nombre dejaría a esos siete en un orden que el motor puede cambiar de una
 * consulta a otra; con el identificador como desempate no.
 */
@Tag("conBase")
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogoPaginadoConBaseTest {

    private static final int PRODUCTOS_DE_A = 60;
    private static final int PRODUCTOS_DE_B = 5;
    private static final int TAMANO = 25;

    @Autowired RepositorioPlataforma plataforma;
    @Autowired ConsultaCatalogo catalogo;
    @Autowired JdbcClient jdbc;

    private SiembraDeCatalogo siembra;
    private SiembraDeCatalogo.Empresa a;
    private SiembraDeCatalogo.Empresa b;

    @BeforeAll
    void sembrar() {
        siembra = new SiembraDeCatalogo(plataforma, jdbc);
        a = siembra.sembrar(PRODUCTOS_DE_A, 7);
        b = siembra.sembrar(PRODUCTOS_DE_B, 7);
    }

    @AfterAll
    void borrar() {
        siembra.borrar();
    }

    private List<Integer> idsDeLaPagina(Integer empresa, int pagina) {
        return catalogo.pagina(empresa, null, null, null, null, (long) pagina * TAMANO, TAMANO).stream()
                .map(ProductoEnCatalogo::productoId)
                .toList();
    }

    private List<Integer> idsEnElOrdenDeLaBase(Integer empresa) {
        return jdbc.sql("SELECT producto_id FROM productos WHERE empresa_id = :e ORDER BY nombre, producto_id")
                .param("e", empresa).query(Integer.class).list();
    }

    @Test
    void lasTresPaginasJuntanLosSesentaProductosSinRepetirNiFaltar() {
        List<Integer> recorrido = new ArrayList<>();
        for (int pagina = 0; pagina < 3; pagina++) {
            recorrido.addAll(idsDeLaPagina(a.id(), pagina));
        }

        assertEquals(PRODUCTOS_DE_A, recorrido.size());
        assertEquals(PRODUCTOS_DE_A, new HashSet<>(recorrido).size(), "ninguno se repite");
        // Mismo orden que el de la base: nombre y, a igual nombre, identificador.
        assertEquals(idsEnElOrdenDeLaBase(a.id()), recorrido);
    }

    @Test
    void elBloqueDeNombresIgualesQueCruzaElLimiteNoSeRepiteNiSePierde() {
        List<Integer> primera = idsDeLaPagina(a.id(), 0);
        List<Integer> segunda = idsDeLaPagina(a.id(), 1);

        assertEquals(TAMANO, primera.size());
        Set<Integer> comunes = new HashSet<>(primera);
        comunes.retainAll(segunda);
        assertTrue(comunes.isEmpty(), "ninguno aparece en las dos páginas: " + comunes);
        // El producto 25 y el 26 se llaman igual (bloque 22 a 28) y tienen que quedar en orden de identificador.
        assertTrue(primera.get(TAMANO - 1) < segunda.get(0));
    }

    @Test
    void elTotalEsElDeLaEmpresaYNadaEsDeOtra() {
        assertEquals(PRODUCTOS_DE_A, catalogo.contar(a.id(), null, null, null, null));
        assertEquals(PRODUCTOS_DE_B, catalogo.contar(b.id(), null, null, null, null));

        Set<Integer> deB = new HashSet<>(idsEnElOrdenDeLaBase(b.id()));
        for (int pagina = 0; pagina < 3; pagina++) {
            for (Integer id : idsDeLaPagina(a.id(), pagina)) {
                assertFalse(deB.contains(id), "el producto " + id + " es de la otra empresa");
            }
        }
    }

    @Test
    void conUnFiltroElTotalEsElTamanoDeLaListaCortaConElMismoFiltro() {
        assertEquals(catalogo.listar(a.id(), null, a.categoriaA(), null, null, 200).size(),
                catalogo.contar(a.id(), null, a.categoriaA(), null, null), "categoría");
        assertEquals(catalogo.listar(a.id(), null, null, a.proveedorA(), null, 200).size(),
                catalogo.contar(a.id(), null, null, a.proveedorA(), null), "proveedor");
        assertEquals(catalogo.listar(a.id(), null, null, null, "CRITICO", 200).size(),
                catalogo.contar(a.id(), null, null, null, "CRITICO"), "estado");
        assertEquals(catalogo.listar(a.id(), "VOL-1", null, null, null, 200).size(),
                catalogo.contar(a.id(), "VOL-1", null, null, null), "búsqueda");
        assertEquals(catalogo.listar(a.id(), "VOL-1", a.categoriaB(), a.proveedorB(), "ACTIVO", 200).size(),
                catalogo.contar(a.id(), "VOL-1", a.categoriaB(), a.proveedorB(), "ACTIVO"), "los cuatro juntos");
        // Que los filtros de verdad filtren: el estado reparte los 60 en dos grupos no vacíos.
        long criticos = catalogo.contar(a.id(), null, null, null, "CRITICO");
        assertTrue(criticos > 0 && criticos < PRODUCTOS_DE_A, "críticos: " + criticos);
    }

    @Test
    void unaPaginaFiltradaTrajoSoloLosQueCumplenElFiltro() {
        List<ProductoEnCatalogo> pagina = catalogo.pagina(a.id(), null, a.categoriaA(), null, "CRITICO", 0, TAMANO);

        assertFalse(pagina.isEmpty());
        for (ProductoEnCatalogo p : pagina) {
            assertEquals(a.categoriaA(), p.categoriaId());
            assertEquals("CRITICO", p.estadoStock());
        }
    }

    @Test
    void laPaginaTresVieneVaciaPeroElTotalSigueSiendoSesenta() {
        assertTrue(idsDeLaPagina(a.id(), 3).isEmpty());
        assertEquals(PRODUCTOS_DE_A, catalogo.contar(a.id(), null, null, null, null));
    }

    @Test
    void laListaCortaDevuelveLosDeNombreIgualOrdenadosPorIdentificador() {
        // «Producto 000004» son los siete productos 22 a 28.
        List<Integer> ids = catalogo.listar(a.id(), "Producto 000004", null, null, null, 200).stream()
                .map(ProductoEnCatalogo::productoId)
                .toList();

        assertEquals(7, ids.size());
        List<Integer> ordenados = new ArrayList<>(ids);
        ordenados.sort(Integer::compare);
        assertEquals(ordenados, ids);
    }

    /**
     * La página ordena sobre `productos` y el total cuenta sobre `productos`, mientras la lista corta lee la vista:
     * los tres tienen que dejar fuera lo mismo, un producto inactivo.
     */
    @Test
    void unProductoInactivoNoEstaEnLaPaginaNiEnElTotalNiEnLaListaCorta() {
        SiembraDeCatalogo.Empresa c = siembra.sembrar(10, 1);
        jdbc.sql("UPDATE productos SET activo = 0 WHERE empresa_id = :e AND codigo = 'VOL-4'")
                .param("e", c.id()).update();

        List<Integer> pagina = catalogo.pagina(c.id(), null, null, null, null, 0, TAMANO).stream()
                .map(ProductoEnCatalogo::productoId).toList();

        assertEquals(9, catalogo.contar(c.id(), null, null, null, null));
        assertEquals(9, pagina.size());
        assertEquals(9, catalogo.listar(c.id(), null, null, null, null, 200).size());
        assertEquals(catalogo.listar(c.id(), null, null, null, null, 200).stream()
                .map(ProductoEnCatalogo::productoId).toList(), pagina, "mismo orden que la lista corta");
    }
}

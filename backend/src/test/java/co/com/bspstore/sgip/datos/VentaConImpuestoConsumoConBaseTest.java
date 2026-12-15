package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.DevolucionRegistrada;
import co.com.bspstore.sgip.api.dto.LineaCotizada;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.Reembolso;
import co.com.bspstore.sgip.api.dto.SolicitudCotizacion;
import co.com.bspstore.sgip.api.dto.SolicitudDevolucion;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.api.dto.UnidadDevuelta;
import co.com.bspstore.sgip.api.dto.VentaRegistrada;
import co.com.bspstore.sgip.datos.RepositorioVentas.PrecioVigente;
import co.com.bspstore.sgip.logica.ServicioCotizaciones;
import co.com.bspstore.sgip.logica.ServicioDevoluciones;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.logica.venta.Descuento;
import co.com.bspstore.sgip.logica.venta.LineaCalculada;
import co.com.bspstore.sgip.logica.venta.TipoDescuento;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * La venta y la cotización con el impuesto nacional al consumo (INC 8 %) contra la base real (diseño §5.3).
 *
 * La empresa es responsable de IVA (regla general IVA 19 %) y del INC. El producto A tiene su propia regla
 * IVA 19 %, así que sigue con IVA; el producto B no tiene regla propia y lleva el INC (la fila virtual de la vista
 * le gana a la regla general). Es el caso numérico compartido con la caja: A y B de 10 000, descuento de la compra
 * de 2 000 pesos → impuesto 1 710 (IVA) y 720 (INC), {@code iva} 2 430, {@code inc} 720, total 20 430.
 *
 * Crea su empresa y la borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class VentaConImpuestoConsumoConBaseTest {

    @Autowired ServicioVentas ventas;
    @Autowired ServicioDevoluciones devoluciones;
    @Autowired ServicioCotizaciones cotizaciones;
    @Autowired RepositorioVentas repositorioVentas;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired JdbcClient jdbc;

    private CajaDePrueba caja;
    private Integer conIva;
    private Integer conInc;

    @BeforeEach
    void prepararDatosPropios() {
        caja = CajaDePrueba.crear("VentaConInc", jdbc, plataforma, categorias, proveedores, clientes);
        caja.abrirTurno(caja.administradorId);
        caja.entrarComoAdministrador();
        caja.responsableDeIva19();
        jdbc.sql("UPDATE empresa_config SET responsable_inc = TRUE WHERE empresa_id = :e")
                .param("e", caja.empresa.empresaId).update();
        conIva = caja.producto("A", 10, "10000");
        conInc = caja.producto("B", 10, "10000");
        // A conserva el IVA con una regla propia; B no tiene regla propia y el INC le gana a la general.
        jdbc.sql("""
                INSERT INTO reglas_iva (empresa_id, producto_id, tipo_impuesto_id, vigente_desde)
                SELECT :e, :p, tipo_impuesto_id, '2026-01-01' FROM tipos_impuesto WHERE codigo = 'IVA_19'
                """).param("e", caja.empresa.empresaId).param("p", conIva).update();
    }

    @AfterEach
    void borrarLoQueCreo() {
        if (caja != null) {
            caja.borrar();
        }
    }

    // ------------------------------------------------------- ayudas

    private PagoSolicitado efectivo(String monto) {
        return new PagoSolicitado(caja.efectivoId, new BigDecimal(monto), null, null);
    }

    /** El caso compartido: A y B, una unidad de cada uno, con 2 000 pesos de descuento sobre la compra. */
    private VentaRegistrada venderElCasoCompartido() {
        return ventas.registrar(new SolicitudVenta(UUID.randomUUID(), caja.clienteId,
                List.of(new LineaSolicitada(conIva, null, 1, null, null),
                        new LineaSolicitada(conInc, null, 1, null, null)),
                new Descuento(TipoDescuento.PESOS, new BigDecimal("2000")), List.of(efectivo("20430")),
                null, null, null));
    }

    private Map<String, Object> ventaGuardada(Long id) {
        return jdbc.sql("SELECT * FROM ventas WHERE empresa_id = :e AND venta_id = :id")
                .param("e", caja.empresa.empresaId).param("id", id).query().singleRow();
    }

    private Map<String, Object> lineaGuardada(Long ventaId, Integer producto) {
        return jdbc.sql("SELECT * FROM venta_items WHERE empresa_id = :e AND venta_id = :v AND producto_id = :p")
                .param("e", caja.empresa.empresaId).param("v", ventaId).param("p", producto).query().singleRow();
    }

    private Map<String, Object> cotizacionGuardada(Long id) {
        return jdbc.sql("SELECT * FROM cotizaciones WHERE empresa_id = :e AND cotizacion_id = :id")
                .param("e", caja.empresa.empresaId).param("id", id).query().singleRow();
    }

    private Map<String, Object> lineaCotizada(Long cotizacionId, Integer producto) {
        return jdbc.sql("""
                SELECT * FROM cotizacion_items WHERE empresa_id = :e AND cotizacion_id = :c AND producto_id = :p
                """).param("e", caja.empresa.empresaId).param("c", cotizacionId).param("p", producto)
                .query().singleRow();
    }

    private static void igual(String esperado, Object real, String que) {
        assertEquals(0, new BigDecimal(esperado).compareTo((BigDecimal) real),
                que + ": esperaba " + esperado + " y fue " + real);
    }

    private PrecioVigente vigente(Integer producto) {
        return repositorioVentas.preciosVigentes(caja.empresa.empresaId, List.of(producto)).get(0);
    }

    // ------------------------------------------------------- la venta

    @Test
    void laVistaDaIvaAlProductoConReglaPropiaEIncAlOtro() {
        assertEquals("IVA", vigente(conIva).clase());
        igual("0.1900", vigente(conIva).tarifa(), "tarifa de A");
        assertEquals("INC", vigente(conInc).clase());
        igual("0.0800", vigente(conInc).tarifa(), "tarifa de B");
        assertEquals("GRAVADO", vigente(conInc).tratamiento());
    }

    @Test
    void ventaMezcladaGuardaElIncAparteEnLaCabeceraYLaClaseEnCadaLinea() {
        VentaRegistrada r = venderElCasoCompartido();

        igual("20430", r.total(), "total respondido");
        Map<String, Object> venta = ventaGuardada(r.id());
        igual("20000", venta.get("subtotal"), "subtotal");
        igual("2000", venta.get("descuento"), "descuento");
        igual("2430", venta.get("iva"), "iva (todo el impuesto)");
        igual("720", venta.get("inc"), "inc");
        igual("20430", venta.get("total"), "total");

        Map<String, Object> a = lineaGuardada(r.id(), conIva);
        assertEquals("IVA", a.get("clase_impuesto"));
        assertEquals("GRAVADO", a.get("tratamiento_iva"));
        igual("0.1900", a.get("tarifa_iva"), "tarifa de A");
        igual("1000", a.get("descuento"), "descuento de A");
        igual("1710", a.get("valor_iva"), "impuesto de A");

        Map<String, Object> b = lineaGuardada(r.id(), conInc);
        assertEquals("INC", b.get("clase_impuesto"));
        assertEquals("GRAVADO", b.get("tratamiento_iva"));
        igual("0.0800", b.get("tarifa_iva"), "tarifa de B");
        igual("1000", b.get("descuento"), "descuento de B");
        igual("720", b.get("valor_iva"), "impuesto de B");
    }

    @Test
    void laRespuestaYSuRelecturaLlevanLaClaseDeCadaLinea() {
        VentaRegistrada r = venderElCasoCompartido();

        VentaRegistrada releida = repositorioVentas.leer(caja.empresa.empresaId, r.id()).orElseThrow();

        // Las líneas releídas salen por producto_id: A se creó antes que B.
        assertEquals(List.of("IVA", "INC"), r.lineas().stream().map(LineaCalculada::claseImpuesto).toList());
        assertEquals(List.of("IVA", "INC"), releida.lineas().stream().map(LineaCalculada::claseImpuesto).toList(),
                "un reintento responde la misma clase que la primera vez");
    }

    @Test
    void devolverLaLineaIncDevuelveSuValorConElImpuesto() {
        VentaRegistrada r = venderElCasoCompartido();

        DevolucionRegistrada d = devoluciones.registrar(new SolicitudDevolucion(UUID.randomUUID(), r.id(),
                List.of(new UnidadDevuelta(conInc, 1)), "El cliente se arrepintió",
                List.of(new Reembolso(caja.efectivoId, new BigDecimal("9720"), null)), null));

        igual("9720", d.valorDevuelto(), "base 9 000 más INC 720");
    }

    // ------------------------------------------------------- la cotización

    @Test
    void cotizacionMezcladaGuardaElIncAparteYLaClaseEnCadaLinea() {
        CotizacionDetalle c = cotizaciones.crear(caja.empresa.empresaId, caja.administradorId,
                new SolicitudCotizacion(caja.clienteId,
                        List.of(new LineaCotizada(conIva, 1), new LineaCotizada(conInc, 1)), null));

        Map<String, Object> cabecera = cotizacionGuardada(c.id());
        igual("20000", cabecera.get("subtotal"), "subtotal");
        igual("2700", cabecera.get("iva"), "iva (todo el impuesto)");
        igual("800", cabecera.get("inc"), "inc");
        igual("22700", cabecera.get("total"), "total");
        assertEquals("IVA", lineaCotizada(c.id(), conIva).get("clase_impuesto"));
        assertEquals("INC", lineaCotizada(c.id(), conInc).get("clase_impuesto"));
        igual("800", lineaCotizada(c.id(), conInc).get("valor_iva"), "INC de B");

        assertEquals(List.of("IVA", "INC"), c.lineas().stream().map(l -> l.claseImpuesto()).toList());
        assertEquals(List.of("IVA", "INC"), c.lineas().stream().map(l -> l.claseImpuestoHoy()).toList());
        // El detalle entrega el IVA ya sin el INC y el INC aparte: 2 700 - 800 y 800.
        igual("1900", c.iva(), "iva del detalle, sin el INC");
        igual("800", c.inc(), "inc del detalle");
        igual("22700", c.total(), "total del detalle");
    }
}

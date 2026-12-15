package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.CotizacionEnVenta;
import co.com.bspstore.sgip.api.dto.LineaCotizada;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.SolicitudCotizacion;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.logica.Autorizacion;
import co.com.bspstore.sgip.logica.CotizacionNoConvertibleException;
import co.com.bspstore.sgip.logica.ExistenciaInsuficienteException;
import co.com.bspstore.sgip.logica.RecursoNoEncontradoException;
import co.com.bspstore.sgip.logica.RegistradorDeVenta;
import co.com.bspstore.sgip.logica.ResultadoDeVenta;
import co.com.bspstore.sgip.logica.ServicioCotizaciones;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.logica.VentaInvalidaException;
import co.com.bspstore.sgip.logica.venta.LineaVendible;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Convertir una cotización en venta en la caja (RF-37, diseño §5.5) contra la base real: con qué precios se cobra,
 * qué se rechaza y, sobre todo, lo que NO queda cuando algo falla. El reloj es de la prueba, para mover el día.
 *
 * Crea sus empresas (con administrador, vendedor, clientes, productos y turno) y las borra al terminar. La
 * concurrencia está en {@code VentaConCotizacionConcurrenteConBaseTest}.
 */
@Tag("conBase")
@SpringBootTest
@AutoConfigureMockMvc
@Import(CotizacionConBaseTest.Configuracion.class)
class VentaConCotizacionConBaseTest {

    /** El martes 24 de noviembre de 2026, a las 10:00 en Bogotá: después de la apertura de los turnos de prueba. */
    private static final String MARTES_24 = "2026-11-24T15:00:00Z";

    @Autowired ServicioVentas ventas;
    @Autowired RegistradorDeVenta registrador;
    @Autowired ServicioCotizaciones cotizaciones;
    @Autowired CotizacionConBaseTest.RelojDePrueba reloj;
    @Autowired RepositorioVentas repositorioVentas;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired JdbcClient jdbc;
    @Autowired MockMvc mvc;

    private CajaDePrueba caja;
    private CajaDePrueba otra;

    @BeforeEach
    void prepararDatosPropios() {
        caja = CajaDePrueba.crear("VentaCotizada", jdbc, plataforma, categorias, proveedores, clientes);
        caja.abrirTurno(caja.administradorId);
        caja.abrirTurno(caja.vendedorId);
        caja.entrarComoAdministrador();
        reloj.fijar(MARTES_24);
        vigenciaDe(caja, 5);
    }

    @AfterEach
    void borrarLoQueCreo() {
        if (caja != null) {
            caja.borrar();
        }
        if (otra != null) {
            otra.borrar();
        }
    }

    // ------------------------------------------------------- ayudas

    private void vigenciaDe(CajaDePrueba de, int dias) {
        jdbc.sql("""
                INSERT INTO empresa_config (empresa_id, cotizacion_vigencia_dias) VALUES (:e, :dias)
                ON DUPLICATE KEY UPDATE cotizacion_vigencia_dias = :dias
                """).param("e", de.empresa.empresaId).param("dias", dias).update();
    }

    private CotizacionDetalle cotizar(Integer cliente, LineaCotizada... lineas) {
        return cotizaciones.crear(caja.empresa.empresaId, caja.vendedorId,
                new SolicitudCotizacion(cliente, List.of(lineas), null));
    }

    private static LineaCotizada cotizada(Integer producto, int cantidad) {
        return new LineaCotizada(producto, cantidad);
    }

    private static LineaSolicitada linea(Integer producto, int cantidad) {
        return new LineaSolicitada(producto, null, cantidad, null, null);
    }

    private PagoSolicitado efectivo(String monto) {
        return new PagoSolicitado(caja.efectivoId, new BigDecimal(monto), null, null);
    }

    private SolicitudVenta venta(UUID clave, CotizacionDetalle c, boolean preciosCongelados, Integer cliente,
                                 String pago, LineaSolicitada... lineas) {
        return new SolicitudVenta(clave, cliente, List.of(lineas), null, List.of(efectivo(pago)), null, null, null,
                new CotizacionEnVenta(c.id(), preciosCongelados));
    }

    /** Cobra la cotización al cliente de la caja, con una clave nueva. */
    private ResultadoDeVenta cobrar(CotizacionDetalle c, boolean preciosCongelados, String pago,
                                    LineaSolicitada... lineas) {
        return ventas.procesar(venta(UUID.randomUUID(), c, preciosCongelados, caja.clienteId, pago, lineas));
    }

    private void precioHoy(Integer producto, String precio) {
        jdbc.sql("UPDATE reglas_margen SET precio_fijo = :p WHERE empresa_id = :e AND producto_id = :id")
                .param("p", new BigDecimal(precio)).param("e", caja.empresa.empresaId).param("id", producto).update();
    }

    private void tarifaHoy(String codigoDeImpuesto) {
        jdbc.sql("""
                UPDATE reglas_iva SET tipo_impuesto_id = (SELECT tipo_impuesto_id FROM tipos_impuesto WHERE codigo = :c)
                 WHERE empresa_id = :e
                """).param("c", codigoDeImpuesto).param("e", caja.empresa.empresaId).update();
    }

    private void relojAlDia(LocalDate dia) {
        reloj.fijar(dia + "T15:00:00Z");
    }

    private Map<String, Object> ventaGuardada(Long id) {
        return jdbc.sql("SELECT * FROM ventas WHERE empresa_id = :e AND venta_id = :id")
                .param("e", caja.empresa.empresaId).param("id", id).query().singleRow();
    }

    private Map<String, Object> lineaGuardada(Long ventaId, Integer producto) {
        return jdbc.sql("SELECT * FROM venta_items WHERE empresa_id = :e AND venta_id = :v AND producto_id = :p")
                .param("e", caja.empresa.empresaId).param("v", ventaId).param("p", producto).query().singleRow();
    }

    private String estadoDe(CotizacionDetalle c) {
        return jdbc.sql("SELECT estado FROM cotizaciones WHERE empresa_id = :e AND cotizacion_id = :id")
                .param("e", caja.empresa.empresaId).param("id", c.id()).query(String.class).single();
    }

    private int consecutivosDeVenta() {
        return jdbc.sql("SELECT COUNT(*) FROM consecutivos WHERE empresa_id = :e AND tipo = 'VENTA'")
                .param("e", caja.empresa.empresaId).query(Integer.class).single();
    }

    private static void igual(String esperado, Object real, String que) {
        assertEquals(0, new BigDecimal(esperado).compareTo((BigDecimal) real),
                que + ": esperaba " + esperado + " y fue " + real);
    }

    private void nadaVendido(CotizacionDetalle c, Integer producto, int existencia) {
        assertEquals("VIGENTE", estadoDe(c), "la cotización sigue vigente");
        assertEquals(0, caja.cuantas("ventas"), "ninguna venta");
        assertEquals(0, caja.cuantas("venta_items"), "ninguna línea");
        assertEquals(0, caja.cuantas("pagos_venta"), "ningún pago");
        assertEquals(0, consecutivosDeVenta(), "ningún número de venta consumido");
        assertEquals(existencia, caja.existencia(producto), "la existencia no se movió");
        assertEquals(0, caja.movimientosDeTipo("EGRESO"), "ningún egreso en el kárdex");
    }

    // ------------------------------------------------------- vigente: el triple congelado

    @Test
    void vigenteCobraElTripleCongelado() {
        caja.responsableDeIva19();
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        precioHoy(a, "12000");
        tarifaHoy("IVA_5");

        ResultadoDeVenta r = cobrar(c, true, "11900", linea(a, 1));

        assertFalse(r.yaExistia());
        igual("11900", r.venta().total(), "total de la venta");
        Map<String, Object> venta = ventaGuardada(r.venta().id());
        assertEquals(c.id(), venta.get("cotizacion_id"), "la venta queda ligada a la cotización");
        Map<String, Object> linea = lineaGuardada(r.venta().id(), a);
        igual("10000", linea.get("precio_unitario"), "precio congelado");
        igual("0.1900", linea.get("tarifa_iva"), "tarifa congelada");
        assertEquals("GRAVADO", linea.get("tratamiento_iva"));
        igual("1900", linea.get("valor_iva"), "IVA de la línea");
        assertEquals("CONVERTIDA", estadoDe(c));
        assertEquals(r.venta().id(), cotizaciones.detalle(caja.empresa.empresaId, c.id()).ventaId(),
                "el detalle de la cotización apunta a la venta");
        assertEquals(r.venta().consecutivo(), cotizaciones.detalle(caja.empresa.empresaId, c.id()).ventaNumero(),
                "el detalle muestra el número del recibo, no el identificador interno de la venta");
        assertEquals(9, caja.existencia(a), "se descontó una unidad");
    }

    /**
     * Una cotización hecha antes de que la empresa activara el INC se vende con lo que se cotizó: la clase IVA y la
     * tarifa del 19 %, aunque hoy la vista le dé al producto el INC del 8 %.
     */
    @Test
    void cotizacionHechaAntesDelIncSeVendeConLaClaseCongelada() {
        caja.responsableDeIva19();
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        assertEquals("IVA", jdbc.sql("""
                SELECT clase_impuesto FROM cotizacion_items WHERE empresa_id = :e AND cotizacion_id = :c
                """).param("e", caja.empresa.empresaId).param("c", c.id()).query(String.class).single());
        jdbc.sql("UPDATE empresa_config SET responsable_inc = TRUE WHERE empresa_id = :e")
                .param("e", caja.empresa.empresaId).update();
        RepositorioVentas.PrecioVigente hoy = repositorioVentas.preciosVigentes(caja.empresa.empresaId, List.of(a)).get(0);
        assertEquals("INC", hoy.clase(), "hoy el producto lleva el INC");
        igual("0.0800", hoy.tarifa(), "tarifa de hoy");

        ResultadoDeVenta r = cobrar(c, true, "11900", linea(a, 1));

        Map<String, Object> linea = lineaGuardada(r.venta().id(), a);
        assertEquals("IVA", linea.get("clase_impuesto"), "clase congelada");
        igual("0.1900", linea.get("tarifa_iva"), "tarifa congelada");
        igual("1900", linea.get("valor_iva"), "IVA de la línea");
        Map<String, Object> venta = ventaGuardada(r.venta().id());
        igual("1900", venta.get("iva"), "iva de la venta");
        igual("0", venta.get("inc"), "sin INC");
        igual("11900", venta.get("total"), "total");
    }

    @Test
    void vigenteSinReglaDePrecioHoySeCobra() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        jdbc.sql("DELETE FROM reglas_margen WHERE empresa_id = :e AND producto_id = :p")
                .param("e", caja.empresa.empresaId).param("p", a).update();
        assertNull(repositorioVentas.preciosVigentes(caja.empresa.empresaId, List.of(a)).get(0).precio(),
                "el producto sigue activo pero hoy no tiene precio");

        ResultadoDeVenta r = cobrar(c, true, "10000", linea(a, 1));

        igual("10000", lineaGuardada(r.venta().id(), a).get("precio_unitario"), "se cobra con el precio congelado");
        assertEquals("CONVERTIDA", estadoDe(c));
    }

    @Test
    void vigenteConProductoInactivo() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        caja.desactivarProducto(a);

        VentaInvalidaException e = assertThrows(VentaInvalidaException.class,
                () -> cobrar(c, true, "10000", linea(a, 1)));

        assertEquals(LineaVendible.NO_VENDIBLE, e.getMessage());
        nadaVendido(c, a, 10);
    }

    @Test
    void venceHoyTodaviaSeCobraConLosPreciosCongelados() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        precioHoy(a, "12000");
        relojAlDia(c.fechaVencimiento());

        ResultadoDeVenta r = cobrar(c, true, "10000", linea(a, 1));

        igual("10000", lineaGuardada(r.venta().id(), a).get("precio_unitario"), "el día del vencimiento aún es vigente");
        assertEquals("CONVERTIDA", estadoDe(c));
    }

    @Test
    void cantidadMenor() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 3));
        precioHoy(a, "12000");

        ResultadoDeVenta r = cobrar(c, true, "10000", linea(a, 1));

        igual("10000", lineaGuardada(r.venta().id(), a).get("precio_unitario"), "precio congelado");
        assertEquals(1, lineaGuardada(r.venta().id(), a).get("cantidad"));
        assertEquals("CONVERTIDA", estadoDe(c), "cobrar solo una parte también convierte la cotización");
    }

    @Test
    void productoAgregado() {
        Integer a = caja.producto("A", 10, "10000");
        Integer b = caja.producto("B", 10, "7000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        precioHoy(a, "12000");
        precioHoy(b, "7500");

        ResultadoDeVenta r = cobrar(c, true, "17500", linea(a, 1), linea(b, 1));

        igual("10000", lineaGuardada(r.venta().id(), a).get("precio_unitario"), "el cotizado, congelado");
        igual("7500", lineaGuardada(r.venta().id(), b).get("precio_unitario"), "el agregado, al precio de hoy");
        igual("17500", r.venta().total(), "total");
    }

    @Test
    void impuestoConCentavos() {
        caja.responsableDeIva19();
        Integer a = caja.producto("A", 10, "12345");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        igual("2346", c.iva(), "IVA de la cotización");

        ResultadoDeVenta r = cobrar(c, true, "14691", linea(a, 1));

        igual("2346", lineaGuardada(r.venta().id(), a).get("valor_iva"), "valor_iva de la línea de la venta");
        igual("2346", ventaGuardada(r.venta().id()).get("iva"), "IVA de la venta");
        igual("14691", r.venta().total(), "total de la venta");
    }

    // ------------------------------------------------------- precios de hoy

    @Test
    void vigenteCobradaAPreciosDeHoy() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        precioHoy(a, "12000");

        ResultadoDeVenta r = cobrar(c, false, "12000", linea(a, 1));

        igual("12000", lineaGuardada(r.venta().id(), a).get("precio_unitario"), "lo que el cajero vio en pantalla");
        assertEquals(c.id(), ventaGuardada(r.venta().id()).get("cotizacion_id"));
        assertEquals("CONVERTIDA", estadoDe(c));
    }

    @Test
    void vencidaCobraPrecioDeHoy() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        precioHoy(a, "12000");
        relojAlDia(c.fechaVencimiento().plusDays(1));

        ResultadoDeVenta r = cobrar(c, false, "12000", linea(a, 1));

        igual("12000", lineaGuardada(r.venta().id(), a).get("precio_unitario"), "una vencida se cobra a precio de hoy");
        assertEquals(c.id(), ventaGuardada(r.venta().id()).get("cotizacion_id"));
        assertEquals("CONVERTIDA", estadoDe(c));
    }

    @Test
    void unaVencidaConProductoInactivoEs400() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        caja.desactivarProducto(a);
        relojAlDia(c.fechaVencimiento().plusDays(1));

        assertThrows(VentaInvalidaException.class, () -> cobrar(c, false, "10000", linea(a, 1)));

        nadaVendido(c, a, 10);
    }

    // ------------------------------------------------------- lo que se rechaza

    @Test
    void vencioEntreCargarYCobrar() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        relojAlDia(c.fechaVencimiento().plusDays(1));

        CotizacionNoConvertibleException e = assertThrows(CotizacionNoConvertibleException.class,
                () -> cobrar(c, true, "10000", linea(a, 1)));

        assertEquals("La cotización venció mientras la cobrabas; vuelve a cargarla.", e.getMessage());
        nadaVendido(c, a, 10);
    }

    @Test
    void convertida() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        cobrar(c, true, "10000", linea(a, 1));

        CotizacionNoConvertibleException e = assertThrows(CotizacionNoConvertibleException.class,
                () -> cobrar(c, true, "10000", linea(a, 1)));

        assertEquals("La cotización COT-00000001 ya se convirtió en venta.", e.getMessage());
        assertEquals(1, caja.cuantas("ventas"), "una sola venta");
        assertEquals(9, caja.existencia(a), "se descontó una sola vez");
    }

    @Test
    void anulada() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        cotizaciones.anular(caja.empresa.empresaId, caja.vendedorId, false, c.id(), "Ya no aplica");

        CotizacionNoConvertibleException e = assertThrows(CotizacionNoConvertibleException.class,
                () -> cobrar(c, true, "10000", linea(a, 1)));

        assertEquals("La cotización COT-00000001 está anulada.", e.getMessage());
        assertEquals("ANULADA", estadoDe(c));
        assertEquals(0, caja.cuantas("ventas"));
        assertEquals(10, caja.existencia(a));
    }

    @Test
    void unEstadoGuardadoQueNoEsVigenteEs409() {
        Integer a = caja.producto("A", 10, "10000");
        for (String estado : List.of("BORRADOR", "VENCIDA")) {
            CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
            jdbc.sql("UPDATE cotizaciones SET estado = :s WHERE empresa_id = :e AND cotizacion_id = :id")
                    .param("s", estado).param("e", caja.empresa.empresaId).param("id", c.id()).update();

            CotizacionNoConvertibleException e = assertThrows(CotizacionNoConvertibleException.class,
                    () -> cobrar(c, true, "10000", linea(a, 1)), estado);

            assertEquals("La cotización " + c.numero() + " no se puede cobrar en su estado actual.", e.getMessage());
            assertEquals(estado, estadoDe(c), "la cotización no se tocó");
        }
        assertEquals(0, caja.cuantas("ventas"));
        assertEquals(10, caja.existencia(a));
    }

    @Test
    void elEstadoDeLaCotizacionSeMiraAntesQueElCliente() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        cobrar(c, true, "10000", linea(a, 1));

        CotizacionNoConvertibleException e = assertThrows(CotizacionNoConvertibleException.class,
                () -> ventas.procesar(venta(UUID.randomUUID(), c, true, 987654321, "10000", linea(a, 1))));

        assertEquals("La cotización COT-00000001 ya se convirtió en venta.", e.getMessage(),
                "409 de la cotización, no el 404 del cliente");
    }

    @Test
    void clienteDistinto() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));

        VentaInvalidaException e = assertThrows(VentaInvalidaException.class,
                () -> ventas.procesar(venta(UUID.randomUUID(), c, true, null, "10000", linea(a, 1))));

        assertEquals("El cliente de la venta no es el de la cotización.", e.getMessage());
        nadaVendido(c, a, 10);
    }

    @Test
    void laCotizacionDelConsumidorFinalSeCobraConOSinClienteExplicito() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle uno = cotizar(null, cotizada(a, 1));
        CotizacionDetalle otro = cotizar(null, cotizada(a, 1));
        assertEquals(caja.consumidorFinalId, uno.clienteId());

        ResultadoDeVenta sinCliente = ventas.procesar(venta(UUID.randomUUID(), uno, true, null, "10000", linea(a, 1)));
        ResultadoDeVenta conCliente = ventas.procesar(
                venta(UUID.randomUUID(), otro, true, caja.consumidorFinalId, "10000", linea(a, 1)));

        assertEquals(uno.id(), ventaGuardada(sinCliente.venta().id()).get("cotizacion_id"));
        assertEquals(otro.id(), ventaGuardada(conCliente.venta().id()).get("cotizacion_id"));
    }

    @Test
    void cantidadMayor() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 2));

        VentaInvalidaException e = assertThrows(VentaInvalidaException.class,
                () -> cobrar(c, true, "30000", linea(a, 3)));

        assertEquals("La cotización tiene 2 unidades de Producto A; no se pueden vender más con sus precios.",
                e.getMessage());
        nadaVendido(c, a, 10);
    }

    @Test
    void cantidadMayorTambienConPreciosDeHoy() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 2));

        assertThrows(VentaInvalidaException.class, () -> cobrar(c, false, "30000", linea(a, 3)));

        nadaVendido(c, a, 10);
    }

    @Test
    void existenciaInsuficienteSinEncargo() {
        Integer a = caja.producto("A", 1, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 2));

        assertThrows(ExistenciaInsuficienteException.class, () -> cobrar(c, true, "20000", linea(a, 2)));

        nadaVendido(c, a, 1);
    }

    @Test
    void otraEmpresa() {
        otra = CajaDePrueba.crear("OtraEmpresa", jdbc, plataforma, categorias, proveedores, clientes);
        vigenciaDe(otra, 5);
        Integer deOtra = otra.producto("A", 10, "10000");
        CotizacionDetalle ajena = cotizaciones.crear(otra.empresa.empresaId, otra.vendedorId,
                new SolicitudCotizacion(otra.clienteId, List.of(cotizada(deOtra, 1)), null));
        Integer mio = caja.producto("A", 10, "10000");

        assertThrows(RecursoNoEncontradoException.class,
                () -> ventas.procesar(venta(UUID.randomUUID(), ajena, true, caja.clienteId, "10000", linea(mio, 1))));

        assertEquals("VIGENTE", jdbc.sql("SELECT estado FROM cotizaciones WHERE empresa_id = :e AND cotizacion_id = :id")
                .param("e", otra.empresa.empresaId).param("id", ajena.id()).query(String.class).single());
        assertEquals(0, caja.cuantas("ventas"));
        assertEquals(10, caja.existencia(mio));
    }

    @Test
    void laCotizacionInexistenteEs404() {
        Integer a = caja.producto("A", 10, "10000");
        SolicitudVenta s = new SolicitudVenta(UUID.randomUUID(), caja.clienteId, List.of(linea(a, 1)), null,
                List.of(efectivo("10000")), null, null, null, new CotizacionEnVenta(987654321L, true));

        assertThrows(RecursoNoEncontradoException.class, () -> ventas.procesar(s));

        assertEquals(0, caja.cuantas("ventas"));
        assertEquals(10, caja.existencia(a));
    }

    // ------------------------------------------------------- reintentos y la guarda de la base

    @Test
    void elReintentoDeLaMismaClaveDevuelveLaMismaVenta() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        SolicitudVenta s = venta(UUID.randomUUID(), c, true, caja.clienteId, "10000", linea(a, 1));

        ResultadoDeVenta primera = ventas.procesar(s);
        ResultadoDeVenta segunda = ventas.procesar(s);

        assertFalse(primera.yaExistia());
        assertTrue(segunda.yaExistia(), "el doble clic recibe el 200, no un 409");
        assertEquals(primera.venta().id(), segunda.venta().id());
        assertEquals(1, caja.cuantas("ventas"));
        assertEquals(9, caja.existencia(a));
    }

    @Test
    void laClaveSeRevisaAntesQueElEstadoDeLaCotizacionAunBajoElBloqueo() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        SolicitudVenta s = venta(UUID.randomUUID(), c, true, caja.clienteId, "10000", linea(a, 1));
        ResultadoDeVenta primera = registrador.registrar(s, new Autorizacion(null, Set.of()), true);

        // Sin pasar por la fachada: la cotización ya está CONVERTIDA por esta misma venta y aun así se devuelve.
        ResultadoDeVenta segunda = registrador.registrar(s, new Autorizacion(null, Set.of()), true);

        assertTrue(segunda.yaExistia());
        assertEquals(primera.venta().id(), segunda.venta().id());
    }

    @Test
    void laGuardaUnicaDeLaBaseDaConflictoYNoUnErrorInterno() {
        Integer a = caja.producto("A", 10, "10000");
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        cobrar(c, true, "10000", linea(a, 1));
        // La guarda del estado se salta a propósito: solo así llega al INSERT, donde la restricción
        // uq_ventas_cotizacion es la última defensa.
        jdbc.sql("UPDATE cotizaciones SET estado = 'VIGENTE' WHERE empresa_id = :e AND cotizacion_id = :id")
                .param("e", caja.empresa.empresaId).param("id", c.id()).update();

        CotizacionNoConvertibleException e = assertThrows(CotizacionNoConvertibleException.class,
                () -> cobrar(c, true, "10000", linea(a, 1)));

        assertEquals("La cotización COT-00000001 ya se convirtió en venta.", e.getMessage());
        assertEquals(1, caja.cuantas("ventas"), "la segunda venta no quedó");
        assertEquals(9, caja.existencia(a), "y su descuento se revirtió");
    }

    // ------------------------------------------------------- de punta a punta por la API

    private UsernamePasswordAuthenticationToken vendedor() {
        var u = new UsuarioAutenticado(caja.vendedorId, "vendedor@ejemplo.co", "VENDEDOR", caja.empresa.empresaId);
        return new UsernamePasswordAuthenticationToken(u, null, List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR")));
    }

    private String cuerpo(Integer producto, String cotizacionJson) {
        return """
                {"claveIdempotencia":"%s",
                 "clienteId":%d,
                 "lineas":[{"productoId":%d,"cantidad":1}],
                 "pagos":[{"medioId":%d,"monto":10000}]%s}
                """.formatted(UUID.randomUUID(), caja.clienteId, producto, caja.efectivoId,
                cotizacionJson == null ? "" : ",\"cotizacion\":" + cotizacionJson);
    }

    @Test
    void laApiConvierteLaCotizacionDelCuerpo() throws Exception {
        Integer a = caja.producto("A", 10, "10000");
        caja.conPruebaVigente();
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));

        mvc.perform(post("/api/v1/caja/ventas").contentType("application/json")
                        .content(cuerpo(a, "{\"id\":" + c.id() + ",\"preciosCongelados\":true,\"precio\":1}"))
                        .with(authentication(vendedor())))
                .andExpect(status().isCreated());

        assertEquals("CONVERTIDA", estadoDe(c));
    }

    @Test
    void laApiRechazaUnBloqueDeCotizacionIncompleto() throws Exception {
        Integer a = caja.producto("A", 10, "10000");
        caja.conPruebaVigente();
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));

        for (String malo : List.of("{\"id\":0,\"preciosCongelados\":true}", "{\"id\":-3,\"preciosCongelados\":true}",
                "{\"preciosCongelados\":true}", "{\"id\":" + c.id() + "}", "{}")) {
            mvc.perform(post("/api/v1/caja/ventas").contentType("application/json").content(cuerpo(a, malo))
                            .with(authentication(vendedor())))
                    .andExpect(status().isBadRequest());
        }

        nadaVendido(c, a, 10);
    }

    @Test
    void laApiDaConflictoSiLaCotizacionYaSeConvirtio() throws Exception {
        Integer a = caja.producto("A", 10, "10000");
        caja.conPruebaVigente();
        CotizacionDetalle c = cotizar(caja.clienteId, cotizada(a, 1));
        cobrar(c, true, "10000", linea(a, 1));

        mvc.perform(post("/api/v1/caja/ventas").contentType("application/json")
                        .content(cuerpo(a, "{\"id\":" + c.id() + ",\"preciosCongelados\":true}"))
                        .with(authentication(vendedor())))
                .andExpect(status().isConflict());
    }
}

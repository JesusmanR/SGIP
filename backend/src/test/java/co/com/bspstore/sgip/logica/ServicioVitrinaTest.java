package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.CategoriaDeVitrina;
import co.com.bspstore.sgip.api.dto.PaginaDeVitrina;
import co.com.bspstore.sgip.api.dto.ProductoDeVitrina;
import co.com.bspstore.sgip.api.dto.Vitrina;
import co.com.bspstore.sgip.datos.ConsultaVitrina;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.PuertaDeCatalogo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * La puerta del catálogo público y lo que se valida después de ella, sin base (spec del catálogo QR, §4.4). Con
 * un reloj fijo, porque la puerta depende de si la prueba gratuita sigue vigente.
 *
 * Lo más importante de esta clase: ningún valor de la petición (la página, la búsqueda, la categoría, el
 * producto) se mira antes de resolver la clave, y por eso un 400 nunca delata que la clave existe.
 */
@ExtendWith(MockitoExtension.class)
class ServicioVitrinaTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 14);
    private static final Integer EMPRESA = 4;
    private static final String CLAVE = "aB3_-".repeat(6) + "xy";

    @Mock ConsultaVitrina consulta;
    @Mock AlmacenArchivos almacen;

    private ServicioVitrina servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(ZonedDateTime.of(HOY.atTime(10, 0), BOGOTA).toInstant(), BOGOTA);
        servicio = new ServicioVitrina(consulta, almacen, reloj);
    }

    private static PuertaDeCatalogo puerta(boolean activo, EstadoEmpresa estado, LocalDate finPrueba, String plan) {
        return new PuertaDeCatalogo(EMPRESA, "Repuestos Pérez", "empresa-4/logo/x.png", activo, estado, finPrueba, plan);
    }

    private void abierta() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.ACTIVA, null, "PRO")));
    }

    // ------------------------------------------------------------------ los cinco cierres de la puerta

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "abc", "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-x", "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-xyz",
            "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-x.", "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-x ", "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-x\n",
            "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-xñ", "aB3_-aB3_-aB3_-aB3_-aB3_-aB3_-x%"})
    void unaClaveConFormaInvalidaDa404SinTocarLaBase(String clave) {
        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(clave));

        verifyNoInteractions(consulta);
    }

    @Test
    void unaClaveNulaDa404SinTocarLaBase() {
        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(null));

        verifyNoInteractions(consulta);
    }

    @Test
    void unaClaveQueNoExisteDa404() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.empty());

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(CLAVE));
    }

    @Test
    void conElInterruptorApagadoDa404AunqueTodoLoDemasEsteBien() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(false, EstadoEmpresa.ACTIVA, null, "PRO")));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(CLAVE));
    }

    @Test
    void unaEmpresaDesactivadaDa404AunqueTengaPro() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.DESACTIVADA, null, "PRO")));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(CLAVE));
    }

    @Test
    void unaPruebaVencidaDa404AunqueElPlanGuardadoSeaPro() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.PRUEBA, HOY.minusDays(1), "PRO")));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(CLAVE));
    }

    @Test
    void unaPruebaSinFechaDeFinDa404() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.PRUEBA, null, "PRO")));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(CLAVE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CRECE", "EMPRENDE", "OPERADOR"})
    void unaEmpresaActivaSinProDa404(String plan) {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.ACTIVA, null, plan)));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.puerta(CLAVE));
    }

    @Test
    void unaEmpresaActivaConProPasa() {
        PuertaDeCatalogo p = puerta(true, EstadoEmpresa.ACTIVA, null, "PRO");
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(p));

        assertSame(p, servicio.puerta(CLAVE));
    }

    @Test
    void conLaPruebaVigenteRigeProAunqueElPlanGuardadoSeaEmprende() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.PRUEBA, HOY.plusDays(3), "EMPRENDE")));

        assertEquals(EMPRESA, servicio.puerta(CLAVE).empresaId());
    }

    @Test
    void elUltimoDiaDeLaPruebaTodaviaPasa() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(
                puerta(true, EstadoEmpresa.PRUEBA, HOY, "EMPRENDE")));

        assertEquals(EMPRESA, servicio.puerta(CLAVE).empresaId());
    }

    @Test
    void laPuertaCuestaUnaSolaConsulta() {
        abierta();

        servicio.puerta(CLAVE);

        verify(consulta).puertaDe(CLAVE);
        verifyNoMoreInteractions(consulta);
    }

    // ------------------------------------------------------------------ lo que se valida después de la puerta

    @Test
    void unaPaginaNegativaConUnaClaveQueNoExisteDa404Y_NoDa400() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.empty());

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.productos(CLAVE, null, null, "-1"));
        verify(consulta, never()).contarProductos(any(), any(), any());
    }

    @Test
    void conLaClaveMalFormadaNingunParametroSeMira() {
        assertThrows(CatalogoNoDisponibleException.class,
                () -> servicio.productos("corta", "x".repeat(61), "abc", "-1"));
        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.imagen("corta", "abc"));

        verifyNoInteractions(consulta);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "abc", "1.5", "1,2", " 1", "+1", "9999999999", "0x10", "١٢"})
    void unaPaginaQueNoEsUnNumeroNoNegativoDa400DespuesDeLaPuerta(String pagina) {
        abierta();

        assertThrows(FiltroInvalidoException.class, () -> servicio.productos(CLAVE, null, null, pagina));

        verify(consulta, never()).contarProductos(any(), any(), any());
    }

    @Test
    void unaBusquedaDe61CaracteresDa400YUnaDe60Pasa() {
        abierta();
        when(consulta.contarProductos(eq(EMPRESA), any(), isNull())).thenReturn(0L);

        assertThrows(FiltroInvalidoException.class, () -> servicio.productos(CLAVE, "x".repeat(61), null, null));
        servicio.productos(CLAVE, "x".repeat(60), null, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-3", "1.5", "99999999999"})
    void unaCategoriaQueNoEsUnNumeroDa400DespuesDeLaPuerta(String categoria) {
        abierta();

        assertThrows(FiltroInvalidoException.class, () -> servicio.productos(CLAVE, null, categoria, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-1", "1.5", "", "99999999999", "0"})
    void unProductoQueNoEsUnIdentificadorValidoDa404DespuesDeLaPuerta(String productoId) {
        abierta();

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.imagen(CLAVE, productoId));
        verify(consulta, never()).miniaturaDe(any(), any());
    }

    // ------------------------------------------------------------------ la página de productos

    @Test
    void laPaginaCeroPideLosPrimeros24YLaTresSalta72() {
        abierta();
        ProductoDeVitrina p = new ProductoDeVitrina(9, "Filtro", "caja x 2", "Filtros",
                new BigDecimal("1428"), true, false);
        when(consulta.contarProductos(EMPRESA, "uno", 5)).thenReturn(100L);
        when(consulta.productos(EMPRESA, "uno", 5, 0L, 24)).thenReturn(List.of(p));
        when(consulta.productos(EMPRESA, "uno", 5, 72L, 24)).thenReturn(List.of());

        PaginaDeVitrina primera = servicio.productos(CLAVE, " uno ", "5", null);
        PaginaDeVitrina cuarta = servicio.productos(CLAVE, "uno", "5", "3");

        assertEquals(List.of(p), primera.elementos());
        assertEquals(100L, primera.total());
        assertEquals(0, primera.pagina());
        assertEquals(24, primera.tamano());
        assertEquals(List.of(), cuarta.elementos());
        assertEquals(3, cuarta.pagina());
        assertEquals(24, cuarta.tamano());
    }

    @Test
    void pasadaLaUltimaPaginaNoSePideLaPaginaYElTotalSeConserva() {
        abierta();
        when(consulta.contarProductos(EMPRESA, null, null)).thenReturn(50L);

        PaginaDeVitrina pasada = servicio.productos(CLAVE, null, null, "3");

        assertEquals(List.of(), pasada.elementos());
        assertEquals(50L, pasada.total());
        verify(consulta, never()).productos(any(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void sinBusquedaNiCategoriaLosFiltrosVanNulos() {
        abierta();
        when(consulta.contarProductos(EMPRESA, null, null)).thenReturn(1L);

        servicio.productos(CLAVE, "  ", "", "");

        verify(consulta).productos(EMPRESA, null, null, 0L, 24);
    }

    // ------------------------------------------------------------------ la vitrina

    @Test
    void laVitrinaTraeElNegocioElLogoYLasCategorias() {
        abierta();
        when(consulta.categorias(EMPRESA)).thenReturn(List.of(new CategoriaDeVitrina(2, "Frenos")));

        Vitrina v = servicio.vitrina(CLAVE);

        assertEquals("Repuestos Pérez", v.negocio());
        assertTrue(v.tieneLogo());
        assertEquals(List.of(new CategoriaDeVitrina(2, "Frenos")), v.categorias());
    }

    @Test
    void sinLogoLaVitrinaDiceQueNoLoTiene() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(new PuertaDeCatalogo(EMPRESA, "Repuestos",
                null, true, EstadoEmpresa.ACTIVA, null, "PRO")));
        when(consulta.categorias(EMPRESA)).thenReturn(List.of());

        assertFalse(servicio.vitrina(CLAVE).tieneLogo());
    }

    // ------------------------------------------------------------------ los archivos

    @Test
    void laImagenSaleDeLaMiniaturaGuardadaDelProductoDeEsaEmpresa() throws IOException {
        abierta();
        when(consulta.miniaturaDe(EMPRESA, 11)).thenReturn(Optional.of("empresa-4/productos/m.jpg"));
        when(almacen.leer("empresa-4/productos/m.jpg")).thenReturn(new byte[] {1, 2, 3});
        when(almacen.tipoDe("empresa-4/productos/m.jpg")).thenReturn("image/jpeg");

        ArchivoDeVitrina archivo = servicio.imagen(CLAVE, "11");

        assertArrayEquals(new byte[] {1, 2, 3}, archivo.bytes());
        assertEquals("image/jpeg", archivo.tipo());
    }

    @Test
    void unProductoSinMiniaturaDa404() {
        abierta();
        when(consulta.miniaturaDe(EMPRESA, 11)).thenReturn(Optional.empty());

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.imagen(CLAVE, "11"));
        verifyNoInteractions(almacen);
    }

    @Test
    void unArchivoQueSePerdioDelDiscoDa404() throws IOException {
        abierta();
        when(consulta.miniaturaDe(EMPRESA, 11)).thenReturn(Optional.of("empresa-4/productos/m.jpg"));
        when(almacen.leer("empresa-4/productos/m.jpg")).thenThrow(new IOException("empresa-4/productos/m.jpg"));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.imagen(CLAVE, "11"));
    }

    @Test
    void elLogoSaleDeLaRutaGuardadaEnLaEmpresa() throws IOException {
        abierta();
        when(almacen.leer("empresa-4/logo/x.png")).thenReturn(new byte[] {9});
        when(almacen.tipoDe("empresa-4/logo/x.png")).thenReturn("image/png");

        ArchivoDeVitrina archivo = servicio.logo(CLAVE);

        assertArrayEquals(new byte[] {9}, archivo.bytes());
        assertEquals("image/png", archivo.tipo());
    }

    @Test
    void unNegocioSinLogoDa404() {
        when(consulta.puertaDe(CLAVE)).thenReturn(Optional.of(new PuertaDeCatalogo(EMPRESA, "Repuestos",
                null, true, EstadoEmpresa.ACTIVA, null, "PRO")));

        assertThrows(CatalogoNoDisponibleException.class, () -> servicio.logo(CLAVE));
        verifyNoInteractions(almacen);
    }
}

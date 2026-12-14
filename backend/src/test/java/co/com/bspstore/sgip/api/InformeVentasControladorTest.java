package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.InformeVentas;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.ValidadorDePlan;
import co.com.bspstore.sgip.logica.informes.Agrupacion;
import co.com.bspstore.sgip.logica.informes.Periodo;
import co.com.bspstore.sgip.logica.informes.PeriodoInvalidoException;
import co.com.bspstore.sgip.logica.informes.ServicioInformeInventario;
import co.com.bspstore.sgip.logica.informes.ServicioInformePendientes;
import co.com.bspstore.sgip.logica.informes.ServicioInformeSinMovimiento;
import co.com.bspstore.sgip.logica.informes.ServicioInformeVentas;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lo que el controlador de las ventas netas pasa al servicio y cómo contesta: los parámetros, el período o
 * la agrupación mal escritos como 400 antes de abrir la descarga, la forma del JSON y las cabeceras. Quién
 * entra lo prueba {@code InformesRolesTest}; las cifras, {@code InformeVentasConBaseTest}.
 */
@WebMvcTest(controllers = InformesControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class InformeVentasControladorTest {

    private static final String RUTA = "/api/v1/informes/ventas-netas";
    private static final Periodo PERIODO = new Periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 26));
    private static final String TEXTO_DE_AGRUPAR = "Agrupa por producto o por vendedor.";

    @Autowired MockMvc mvc;

    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;
    // El controlador lo recibe; aquí no se prueba el plan (lo prueba InformesPlanTest).
    @MockitoBean ValidadorDePlan planes;
    @MockitoBean ServicioInformePendientes pendientes;
    @MockitoBean ServicioInformeVentas servicio;
    // No son de este informe, pero el controlador los recibe.
    @MockitoBean ServicioInformeInventario inventario;
    @MockitoBean ServicioInformeSinMovimiento sinMovimiento;

    private static RequestPostProcessor administrador() {
        var usuario = new UsuarioAutenticado(7, "ana@tienda.co", "ADMINISTRADOR", 4);
        return authentication(new UsernamePasswordAuthenticationToken(usuario, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
    }

    private static BigDecimal pesos(String valor) {
        return new BigDecimal(valor);
    }

    @Test
    void sinParametrosPideElPeriodoPorOmisionPorProductoYLaPrimeraPaginaDe50() throws Exception {
        var totales = new InformeVentas.Totales(11, 3, pesos("77000"), pesos("2000"), pesos("14250"),
                pesos("1200"), pesos("89250"), pesos("29750"), pesos("59500"));
        var fila = new InformeVentas.Fila(9, "Disco", 4, 1, pesos("28000"), pesos("438"), pesos("5237"),
                pesos("300"), pesos("32799"), pesos("7809"), pesos("24990"));
        when(servicio.periodo(null, null)).thenReturn(PERIODO);
        when(servicio.pagina(PERIODO, Agrupacion.PRODUCTO, 0, 0))
                .thenReturn(new InformeVentas(PERIODO, "producto", totales, List.of(fila), 1));

        mvc.perform(get(RUTA).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo.desde").value("2026-11-01"))
                .andExpect(jsonPath("$.periodo.hasta").value("2026-11-26"))
                .andExpect(jsonPath("$.agrupar").value("producto"))
                .andExpect(jsonPath("$.totales.vendidas").value(11))
                .andExpect(jsonPath("$.totales.iva").value(14250))
                .andExpect(jsonPath("$.totales.inc").value(1200))
                .andExpect(jsonPath("$.totales.neto").value(59500))
                .andExpect(jsonPath("$.totales.devoluciones").value(29750))
                .andExpect(jsonPath("$.totalFilas").value(1))
                .andExpect(jsonPath("$.filas[0].id").value(9))
                .andExpect(jsonPath("$.filas[0].nombre").value("Disco"))
                .andExpect(jsonPath("$.filas[0].iva").value(5237))
                .andExpect(jsonPath("$.filas[0].inc").value(300))
                .andExpect(jsonPath("$.filas[0].neto").value(24990));
    }

    @Test
    void lasFechasLaAgrupacionYLaPaginaLlegaranAlServicio() throws Exception {
        when(servicio.periodo("2026-10-01", "2026-10-31")).thenReturn(PERIODO);
        when(servicio.pagina(any(), any(), anyInt(), anyInt()))
                .thenReturn(new InformeVentas(PERIODO, "vendedor", null, List.of(), 0));

        mvc.perform(get(RUTA).with(administrador()).param("desde", "2026-10-01").param("hasta", "2026-10-31")
                        .param("agrupar", "Vendedor").param("pagina", "2").param("tamano", "500"))
                .andExpect(status().isOk());

        verify(servicio).pagina(PERIODO, Agrupacion.VENDEDOR, 2, 500);
    }

    @Test
    void unPeriodoInvalidoEsUn400ConSuTextoYNoLeeNada() throws Exception {
        when(servicio.periodo("2026-11-20", "2026-11-10"))
                .thenThrow(new PeriodoInvalidoException("La fecha inicial no puede ser posterior a la final."));

        for (String ruta : List.of(RUTA, RUTA + "/excel")) {
            mvc.perform(get(ruta).with(administrador()).param("desde", "2026-11-20").param("hasta", "2026-11-10"))
                    .andExpect(status().isBadRequest())
                    .andExpect(header().doesNotExist("Content-Disposition"))
                    .andExpect(jsonPath("$.detail").value("La fecha inicial no puede ser posterior a la final."));
        }

        verify(servicio, never()).pagina(any(), any(), anyInt(), anyInt());
        verify(servicio, never()).escribirExcel(any(), any(), any());
    }

    @Test
    void unaAgrupacionInvalidaEsUn400ConSuTextoEnLaPantallaYEnElExcel() throws Exception {
        for (String ruta : List.of(RUTA, RUTA + "/excel")) {
            mvc.perform(get(ruta).with(administrador()).param("agrupar", "cliente"))
                    .andExpect(status().isBadRequest())
                    .andExpect(header().doesNotExist("Content-Disposition"))
                    .andExpect(jsonPath("$.detail").value(TEXTO_DE_AGRUPAR));
        }

        verify(servicio, never()).pagina(any(), any(), anyInt(), anyInt());
        verify(servicio, never()).escribirExcel(any(), any(), any());
    }

    @Test
    void elExcelSeDescargaComoAdjuntoConElNombreDelServicio() throws Exception {
        when(servicio.periodo("2026-10-01", "2026-10-31")).thenReturn(PERIODO);
        when(servicio.nombreDeArchivo(PERIODO)).thenReturn("informe-ventas-netas-2026-11-01-2026-11-26.xlsx");
        doAnswer(llamada -> {
            OutputStream salida = llamada.getArgument(2);
            salida.write(new byte[]{1, 2, 3});
            return null;
        }).when(servicio).escribirExcel(any(), any(), any());

        var resultado = mvc.perform(get(RUTA + "/excel").with(administrador())
                        .param("desde", "2026-10-01").param("hasta", "2026-10-31").param("agrupar", "vendedor"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"informe-ventas-netas-2026-11-01-2026-11-26.xlsx\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();

        assertEquals(3, resultado.getResponse().getContentAsByteArray().length);
        verify(servicio).escribirExcel(eq(PERIODO), eq(Agrupacion.VENDEDOR), any());
    }

    @Test
    void unaPaginaQueNoEsUnNumeroEsUn400() throws Exception {
        mvc.perform(get(RUTA).with(administrador()).param("pagina", "abc"))
                .andExpect(status().isBadRequest());
    }
}

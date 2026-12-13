package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.ValidadorDePlan;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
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
 * Lo que el controlador de «sin movimiento» pasa al servicio y cómo contesta: los parámetros, el período
 * mal escrito como 400 antes de abrir la descarga, la forma del JSON y las cabeceras. Quién entra lo prueba
 * {@code InformesRolesTest}; las cifras, {@code InformeSinMovimientoConBaseTest}.
 */
@WebMvcTest(controllers = InformesControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class InformeSinMovimientoControladorTest {

    private static final String RUTA = "/api/v1/informes/sin-movimiento";
    private static final Periodo PERIODO = new Periodo(LocalDate.of(2026, 8, 28), LocalDate.of(2026, 11, 26));

    @Autowired MockMvc mvc;

    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;
    // El controlador lo recibe; aquí no se prueba el plan (lo prueba InformesPlanTest).
    @MockitoBean ValidadorDePlan planes;
    @MockitoBean ServicioInformePendientes pendientes;
    @MockitoBean ServicioInformeSinMovimiento servicio;
    @MockitoBean ServicioInformeVentas ventasNetas;
    // No es de este informe, pero el controlador lo recibe.
    @MockitoBean ServicioInformeInventario inventario;

    private static RequestPostProcessor administrador() {
        var usuario = new UsuarioAutenticado(7, "ana@tienda.co", "ADMINISTRADOR", 4);
        return authentication(new UsernamePasswordAuthenticationToken(usuario, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
    }

    @Test
    void sinParametrosPideElPeriodoPorOmisionYLaPrimeraPaginaDe50() throws Exception {
        var fila = new InformeSinMovimiento.Fila(9, "A-1", "Arroz", 10, new BigDecimal("1000.00"),
                new BigDecimal("10000.00"), LocalDateTime.of(2026, 8, 1, 10, 30));
        var nuncaVendida = new InformeSinMovimiento.Fila(10, "A-2", "Frijol", 4, new BigDecimal("500.00"),
                new BigDecimal("2000.00"), null);
        when(servicio.periodo(null, null)).thenReturn(PERIODO);
        when(servicio.pagina(PERIODO, null, 0, 0)).thenReturn(
                new InformeSinMovimiento(PERIODO, 2, new BigDecimal("12000.00"), List.of(fila, nuncaVendida), 2));

        mvc.perform(get(RUTA).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodo.desde").value("2026-08-28"))
                .andExpect(jsonPath("$.periodo.hasta").value("2026-11-26"))
                .andExpect(jsonPath("$.referencias").value(2))
                .andExpect(jsonPath("$.capital").value(12000))
                .andExpect(jsonPath("$.totalFilas").value(2))
                .andExpect(jsonPath("$.filas[0].codigo").value("A-1"))
                .andExpect(jsonPath("$.filas[0].capital").value(10000))
                .andExpect(jsonPath("$.filas[0].ultimaVenta").value("2026-08-01T10:30:00"))
                .andExpect(jsonPath("$.filas[1].ultimaVenta").doesNotExist());
    }

    @Test
    void lasFechasLaCategoriaYLaPaginaLlegaranAlServicio() throws Exception {
        when(servicio.periodo("2026-10-01", "2026-10-31")).thenReturn(PERIODO);
        when(servicio.pagina(any(), any(), anyInt(), anyInt()))
                .thenReturn(new InformeSinMovimiento(PERIODO, 0, BigDecimal.ZERO, List.of(), 0));

        mvc.perform(get(RUTA).with(administrador()).param("desde", "2026-10-01").param("hasta", "2026-10-31")
                        .param("categoriaId", "12").param("pagina", "2").param("tamano", "500"))
                .andExpect(status().isOk());

        verify(servicio).pagina(PERIODO, 12, 2, 500);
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
    void unaPaginaQueNoEsUnNumeroEsUn400() throws Exception {
        mvc.perform(get(RUTA).with(administrador()).param("pagina", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elExcelSeDescargaComoAdjuntoConElNombreDelServicio() throws Exception {
        when(servicio.periodo("2026-10-01", "2026-10-31")).thenReturn(PERIODO);
        when(servicio.nombreDeArchivo(PERIODO)).thenReturn("informe-sin-movimiento-2026-08-28-2026-11-26.xlsx");
        doAnswer(llamada -> {
            OutputStream salida = llamada.getArgument(2);
            salida.write(new byte[]{1, 2, 3});
            return null;
        }).when(servicio).escribirExcel(any(), any(), any());

        var resultado = mvc.perform(get(RUTA + "/excel").with(administrador())
                        .param("desde", "2026-10-01").param("hasta", "2026-10-31").param("categoriaId", "12"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"informe-sin-movimiento-2026-08-28-2026-11-26.xlsx\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();

        assertEquals(3, resultado.getResponse().getContentAsByteArray().length);
        verify(servicio).escribirExcel(eq(PERIODO), eq(12), any());
    }

    @Test
    void sinFiltrosElExcelPideElPeriodoPorOmisionYTodasLasCategorias() throws Exception {
        when(servicio.periodo(null, null)).thenReturn(PERIODO);
        when(servicio.nombreDeArchivo(PERIODO)).thenReturn("informe-sin-movimiento-2026-08-28-2026-11-26.xlsx");

        mvc.perform(get(RUTA + "/excel").with(administrador())).andExpect(status().isOk());

        verify(servicio).escribirExcel(eq(PERIODO), isNull(), any());
    }
}

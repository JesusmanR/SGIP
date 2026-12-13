package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.InformePendientes;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.ValidadorDePlan;
import co.com.bspstore.sgip.logica.informes.EstadoDeReposicion;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * Lo que el controlador de los pendientes de reposición pasa al servicio y cómo contesta: el estado mal escrito
 * como 400 antes de abrir la descarga, la forma del JSON y las cabeceras. Quién entra lo prueba
 * {@code InformesRolesTest}; las cifras, {@code InformePendientesConBaseTest}.
 */
@WebMvcTest(controllers = InformesControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class InformePendientesControladorTest {

    private static final String RUTA = "/api/v1/informes/pendientes-reposicion";
    private static final String TEXTO_DEL_ESTADO = "Filtra por estado pendiente o llegó.";

    @Autowired MockMvc mvc;

    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;
    // El controlador lo recibe; aquí no se prueba el plan (lo prueba InformesPlanTest).
    @MockitoBean ValidadorDePlan planes;
    @MockitoBean ServicioInformePendientes servicio;
    // No son de este informe, pero el controlador los recibe.
    @MockitoBean ServicioInformeInventario inventario;
    @MockitoBean ServicioInformeSinMovimiento sinMovimiento;
    @MockitoBean ServicioInformeVentas ventasNetas;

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
    void sinParametrosPideLosPendientesYLaPrimeraPaginaDe50() throws Exception {
        var fila = new InformePendientes.Fila(31L, "V-0004", LocalDateTime.of(2026, 11, 26, 9, 30), "Ana Pérez",
                "C-1", "Disco", 2, LocalDate.of(2026, 12, 3), "Vendedor", "Prueba");
        when(servicio.pagina(EstadoDeReposicion.PENDIENTE, 0, 0))
                .thenReturn(new InformePendientes("PENDIENTE", 1, 2, 5, List.of(fila), 1));

        mvc.perform(get(RUTA).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.encargos").value(1))
                .andExpect(jsonPath("$.unidadesPorReponer").value(2))
                .andExpect(jsonPath("$.unidadesBajoCero").value(5))
                .andExpect(jsonPath("$.totalFilas").value(1))
                .andExpect(jsonPath("$.filas[0].ventaId").value(31))
                .andExpect(jsonPath("$.filas[0].venta").value("V-0004"))
                .andExpect(jsonPath("$.filas[0].cliente").value("Ana Pérez"))
                .andExpect(jsonPath("$.filas[0].unidades").value(2))
                .andExpect(jsonPath("$.filas[0].entregaEstimada").value("2026-12-03"))
                .andExpect(jsonPath("$.filas[0].vendedor").value("Vendedor"))
                .andExpect(jsonPath("$.filas[0].autorizo").value("Prueba"));
    }

    @Test
    void elEstadoYLaPaginaLlegaranAlServicio() throws Exception {
        when(servicio.pagina(any(), anyInt(), anyInt()))
                .thenReturn(new InformePendientes("LLEGO", 0, 0, 0, List.of(), 0));

        mvc.perform(get(RUTA).with(administrador()).param("estado", " Llego ").param("pagina", "2")
                        .param("tamano", "500"))
                .andExpect(status().isOk());

        verify(servicio).pagina(EstadoDeReposicion.LLEGO, 2, 500);
    }

    @Test
    void unEstadoInvalidoEsUn400ConSuTextoEnLaPantallaYEnElExcelYNoLeeNada() throws Exception {
        for (String ruta : List.of(RUTA, RUTA + "/excel")) {
            mvc.perform(get(ruta).with(administrador()).param("estado", "entregado"))
                    .andExpect(status().isBadRequest())
                    .andExpect(header().doesNotExist("Content-Disposition"))
                    .andExpect(jsonPath("$.detail").value(TEXTO_DEL_ESTADO));
        }

        verify(servicio, never()).pagina(any(), anyInt(), anyInt());
        verify(servicio, never()).escribirExcel(any(), any());
    }

    @Test
    void elExcelSeDescargaComoAdjuntoConElNombreDelServicio() throws Exception {
        when(servicio.nombreDeArchivo()).thenReturn("informe-pendientes-reposicion-2026-11-26.xlsx");
        doAnswer(llamada -> {
            OutputStream salida = llamada.getArgument(1);
            salida.write(new byte[]{1, 2, 3});
            return null;
        }).when(servicio).escribirExcel(any(), any());

        var resultado = mvc.perform(get(RUTA + "/excel").with(administrador()).param("estado", "llego"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"informe-pendientes-reposicion-2026-11-26.xlsx\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();

        assertEquals(3, resultado.getResponse().getContentAsByteArray().length);
        verify(servicio).escribirExcel(eq(EstadoDeReposicion.LLEGO), any());
    }

    @Test
    void unaPaginaQueNoEsUnNumeroEsUn400() throws Exception {
        mvc.perform(get(RUTA).with(administrador()).param("pagina", "abc"))
                .andExpect(status().isBadRequest());
    }
}

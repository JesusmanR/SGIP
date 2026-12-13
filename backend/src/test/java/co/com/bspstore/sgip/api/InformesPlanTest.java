package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.ServicioPlan;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.ValidadorDePlan;
import co.com.bspstore.sgip.logica.informes.ServicioInformeInventario;
import co.com.bspstore.sgip.logica.informes.ServicioInformePendientes;
import co.com.bspstore.sgip.logica.informes.ServicioInformeSinMovimiento;
import co.com.bspstore.sgip.logica.informes.ServicioInformeVentas;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las descargas de Excel de los informes son de los planes Crece y Pro (spec de planes y límites, §4.3): con
 * Emprende dan 403 con el código {@code PLAN_NO_INCLUYE}, y las consultas en pantalla (JSON) siguen abiertas
 * porque la gráfica del Panel, que es de todos los planes, usa {@code ventas-netas}.
 *
 * El validador es el de verdad y la {@code ServicioPlan} se finge: aquí se prueba que cada una de las cuatro
 * rutas {@code /excel} pregunta, que lo hace antes de abrir la descarga y cómo sale el error en la respuesta.
 * Cuál es el plan efectivo lo prueba {@code ServicioPlanTest}.
 */
@WebMvcTest(controllers = InformesControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class, ValidadorDePlan.class})
class InformesPlanTest {

    private static final String RAIZ = "/api/v1/informes/";
    private static final int EMPRESA = 4;

    @Autowired MockMvc mvc;

    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;
    @MockitoBean ServicioPlan planes;
    @MockitoBean ServicioInformePendientes pendientes;
    @MockitoBean ServicioInformeInventario inventario;
    @MockitoBean ServicioInformeSinMovimiento sinMovimiento;
    @MockitoBean ServicioInformeVentas ventasNetas;

    private static RequestPostProcessor administrador() {
        var usuario = new UsuarioAutenticado(7, "ana@tienda.co", "ADMINISTRADOR", EMPRESA);
        return authentication(new UsernamePasswordAuthenticationToken(usuario, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(EMPRESA)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
    }

    @ParameterizedTest
    @ValueSource(strings = {"inventario-valorizado", "sin-movimiento", "ventas-netas", "pendientes-reposicion"})
    void conEmprendeLasCuatroDescargasDeExcelSon403ConElCodigoDelPlan(String informe) throws Exception {
        when(planes.planEfectivo(EMPRESA)).thenReturn(Plan.EMPRENDE);

        mvc.perform(get(RAIZ + informe + "/excel").with(administrador()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("urn:sgip:plan-no-incluye"))
                .andExpect(jsonPath("$.codigo").value("PLAN_NO_INCLUYE"))
                .andExpect(jsonPath("$.funcion").value("INFORMES"))
                .andExpect(jsonPath("$.planMinimo").value("CRECE"))
                .andExpect(jsonPath("$.detail").value(
                        "Tu plan Emprende no incluye informes en Excel. Está disponible desde el plan Crece."));

        // El plan es lo primero que se mira: ningún informe se tocó, ni para validar el período.
        verifyNoInteractions(inventario, sinMovimiento, ventasNetas, pendientes);
    }

    @ParameterizedTest
    @ValueSource(strings = {"inventario-valorizado", "sin-movimiento", "ventas-netas", "pendientes-reposicion"})
    void conEmprendeLasConsultasEnPantallaSiguenAbiertas(String informe) throws Exception {
        when(planes.planEfectivo(EMPRESA)).thenReturn(Plan.EMPRENDE);

        mvc.perform(get(RAIZ + informe).with(administrador()))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"inventario-valorizado", "sin-movimiento", "ventas-netas", "pendientes-reposicion"})
    void conCreceLasDescargasDeExcelSiPasan(String informe) throws Exception {
        when(planes.planEfectivo(EMPRESA)).thenReturn(Plan.CRECE);

        mvc.perform(get(RAIZ + informe + "/excel").with(administrador()))
                .andExpect(status().isOk());
    }
}

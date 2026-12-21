package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.ProductoImagenRepositorio;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.AlmacenArchivos;
import co.com.bspstore.sgip.api.dto.MiPlan;
import co.com.bspstore.sgip.logica.ServicioImagenes;
import co.com.bspstore.sgip.logica.ServicioMiPlan;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.Empresa;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/v1/empresa informa el plan contratado de la empresa de la sesión, o null si no tiene suscripción.
 * El plan sale de {@code RepositorioPlataforma.planDe} y se pide por la empresa de la sesión.
 */
@WebMvcTest(controllers = ImagenControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class EmpresaPlanControladorTest {

    @Autowired MockMvc mvc;

    @MockitoBean ServicioImagenes imagenes;
    @MockitoBean ProductoImagenRepositorio repositorioImagenes;
    @MockitoBean AlmacenArchivos almacen;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;
    @MockitoBean ServicioMiPlan miPlan;

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
        Empresa e = mock(Empresa.class);
        when(e.getId()).thenReturn(4);
        when(e.getNit()).thenReturn("900123456");
        when(e.getRazonSocial()).thenReturn("Black Steel Parts S.A.S.");
        when(e.getTipoDocumento()).thenReturn(TipoDocumentoEmpresa.NIT);
        when(imagenes.empresaActual()).thenReturn(e);
    }

    private static RequestPostProcessor vendedor() {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "VENDEDOR", 4);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR"))));
    }

    @Test
    void laEmpresaConSuscripcionInformaSuPlan() throws Exception {
        when(plataforma.planDe(4)).thenReturn(Optional.of("OPERADOR"));

        mvc.perform(get("/api/v1/empresa").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.plan").value("OPERADOR"));
    }

    @Test
    void laEmpresaSinSuscripcionInformaPlanNull() throws Exception {
        when(plataforma.planDe(4)).thenReturn(Optional.empty());

        mvc.perform(get("/api/v1/empresa").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.plan").value((Object) null));
    }

    /**
     * El objeto {@code miPlan} va en la raíz de la respuesta, junto a los datos de siempre ({@code id},
     * {@code plan}), con cada nulo escrito: «sin tope de productos» y «sin solicitud» son datos, no ausencias.
     */
    @Test
    void miPlanVaEnLaRaizConSusNulosEscritos() throws Exception {
        when(plataforma.planDe(4)).thenReturn(Optional.of("CRECE"));
        when(miPlan.de(4)).thenReturn(new MiPlan(Plan.CRECE, Plan.PRO, true, true,
                List.of(Funcion.IMPORTAR_PRECIOS, Funcion.INFORMES, Funcion.DOMICILIOS, Funcion.ENCARGOS,
                        Funcion.ORDENES_COMPRA, Funcion.CATALOGO_QR),
                new MiPlan.Limites(15, null), new MiPlan.Uso(3, 48), null, null));

        mvc.perform(get("/api/v1/empresa").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.plan").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.actual").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.efectivo").value("PRO"))
                .andExpect(jsonPath("$.miPlan.enPrueba").value(true))
                .andExpect(jsonPath("$.miPlan.porElegir").value(true))
                .andExpect(jsonPath("$.miPlan.funciones", contains("IMPORTAR_PRECIOS", "INFORMES", "DOMICILIOS",
                        "ENCARGOS", "ORDENES_COMPRA", "CATALOGO_QR")))
                .andExpect(jsonPath("$.miPlan.limites.usuarios").value(15))
                .andExpect(jsonPath("$.miPlan.limites", hasKey("productos")))
                .andExpect(jsonPath("$.miPlan.limites.productos").value((Object) null))
                .andExpect(jsonPath("$.miPlan.uso.usuarios").value(3))
                .andExpect(jsonPath("$.miPlan.uso.productos").value(48))
                .andExpect(jsonPath("$.miPlan", hasKey("solicitado")))
                .andExpect(jsonPath("$.miPlan", hasKey("solicitadoEn")))
                .andExpect(jsonPath("$.miPlan.solicitado").value((Object) null));
    }

    @Test
    void laSolicitudPendienteSeEscribeConSuFecha() throws Exception {
        when(plataforma.planDe(4)).thenReturn(Optional.of("EMPRENDE"));
        when(miPlan.de(4)).thenReturn(new MiPlan(Plan.EMPRENDE, Plan.EMPRENDE, false, false, List.of(),
                new MiPlan.Limites(2, 1000), new MiPlan.Uso(2, 10), Plan.CRECE,
                LocalDateTime.of(2026, 12, 12, 10, 0)));

        mvc.perform(get("/api/v1/empresa").with(vendedor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.miPlan.porElegir").value(false))
                .andExpect(jsonPath("$.miPlan.solicitado").value("CRECE"))
                .andExpect(jsonPath("$.miPlan.solicitadoEn").value("2026-12-12T10:00:00"))
                .andExpect(jsonPath("$.miPlan.limites.productos").value(1000));
    }
}

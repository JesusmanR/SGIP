package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.PaginaDeVitrina;
import co.com.bspstore.sgip.api.dto.Vitrina;
import co.com.bspstore.sgip.config.CabecerasPublicas;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.ArchivoDeVitrina;
import co.com.bspstore.sgip.logica.CatalogoNoDisponibleException;
import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.logica.ServicioVitrina;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La seguridad de las cuatro rutas públicas del catálogo (spec del catálogo QR, §4.6), por la cadena real y con
 * el servicio simulado: responden sin sesión, ninguna otra cosa de la ruta se abre, y las tres cabeceras salen
 * también del 401 y del 404.
 *
 * El servicio simulado no sabe de la empresa ni de la sesión, y es la idea: la empresa de estas rutas sale solo
 * de la clave.
 */
@WebMvcTest(controllers = VitrinaControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, CabecerasPublicas.class, ManejadorErrores.class})
class VitrinaSeguridadTest {

    private static final String CLAVE = "aB3_-".repeat(6) + "xy";
    private static final String BASE = "/api/v1/publico/catalogos/" + CLAVE;

    private static final List<String> LAS_CUATRO = List.of(BASE, BASE + "/productos",
            BASE + "/productos/11/imagen", BASE + "/logo");

    @Autowired MockMvc mvc;

    @MockitoBean ServicioVitrina servicio;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    @BeforeEach
    void respuestasDelServicio() {
        when(servicio.vitrina(CLAVE)).thenReturn(new Vitrina("Repuestos Pérez", true, List.of()));
        when(servicio.productos(any(), any(), any(), any())).thenReturn(new PaginaDeVitrina(List.of(), 0, 0, 24));
        when(servicio.imagen(any(), any())).thenReturn(new ArchivoDeVitrina(new byte[] {1, 2}, "image/jpeg"));
        when(servicio.logo(any())).thenReturn(new ArchivoDeVitrina(new byte[] {3}, "image/png"));
    }

    private static RequestPostProcessor conSesion(boolean cambioDeClavePendiente) {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "VENDEDOR", 9, cambioDeClavePendiente);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_VENDEDOR"))));
    }

    private static void lasTresCabeceras(ResultActions r) throws Exception {
        r.andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("X-Robots-Tag", "noindex"));
    }

    @Test
    void sinSesionLasCuatroRutasDan200() throws Exception {
        for (String ruta : LAS_CUATRO) {
            mvc.perform(get(ruta)).andExpect(status().isOk());
        }
    }

    @Test
    void sinSesionUnPostAEsasRutasDa401() throws Exception {
        for (String ruta : LAS_CUATRO) {
            ResultActions r = mvc.perform(post(ruta)).andExpect(status().isUnauthorized());
            // El 401 lo escribe la cadena de seguridad, no un controlador: aun así lleva las tres cabeceras.
            lasTresCabeceras(r);
        }
        verifyNoInteractions(servicio);
    }

    @Test
    void sinSesionPutDeleteYOtrosMetodosTampocoPasan() throws Exception {
        for (String ruta : LAS_CUATRO) {
            mvc.perform(put(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(delete(ruta)).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(servicio);
    }

    @Test
    void otraRutaBajoLaMismaBaseNoEstaAbierta() throws Exception {
        // Ni una ruta hermana, ni el prefijo, ni una barra final: solo las cuatro plantillas exactas.
        for (String ruta : List.of("/api/v1/publico/catalogos", "/api/v1/publico/catalogos/",
                BASE + "/", BASE + "/productos/", BASE + "/logo/", BASE + "/otra", BASE + "/productos/11", BASE + "/productos/11/imagen/mas",
                BASE + "/logo/mas", "/api/v1/publico/otra/" + CLAVE)) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void conSesionDeOtraEmpresaElGetPublicoTambienDa200() throws Exception {
        for (String ruta : LAS_CUATRO) {
            mvc.perform(get(ruta).with(conSesion(false))).andExpect(status().isOk());
        }
    }

    @Test
    void unUsuarioConElCambioDeClavePendienteRecibe200EnElGetPublico() throws Exception {
        for (String ruta : LAS_CUATRO) {
            mvc.perform(get(ruta).with(conSesion(true))).andExpect(status().isOk());
        }
    }

    @Test
    void conElCambioDeClavePendienteTodoLoDemasSigueDando403() throws Exception {
        for (String ruta : List.of("/api/v1/productos", BASE + "/otra", BASE + "/", "/api/v1/publico/catalogos")) {
            mvc.perform(get(ruta).with(conSesion(true)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("CAMBIO_CLAVE_REQUERIDO"));
        }
        // Y un POST a la ruta pública tampoco se salva: solo se exime el GET.
        mvc.perform(post(BASE).with(conSesion(true)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CAMBIO_CLAVE_REQUERIDO"));
    }

    @Test
    void lasTresCabecerasSalenEnExitoEImagen() throws Exception {
        for (String ruta : LAS_CUATRO) {
            lasTresCabeceras(mvc.perform(get(ruta)).andExpect(status().isOk()));
        }
    }

    @Test
    void elTipoYLosBytesDeLaImagenSonLosDelServicio() throws Exception {
        mvc.perform(get(BASE + "/productos/11/imagen"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(content().bytes(new byte[] {1, 2}));
    }

    @Test
    void elNoDisponibleEsUn404FijoConLasTresCabeceras() throws Exception {
        when(servicio.vitrina(any())).thenThrow(new CatalogoNoDisponibleException());

        ResultActions r = mvc.perform(get(BASE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Catálogo no disponible"))
                .andExpect(jsonPath("$.detail").value("Este catálogo no está disponible."))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("about:blank"));
        lasTresCabeceras(r);

        String cuerpo = r.andReturn().getResponse().getContentAsString();
        assertFalse(cuerpo.contains(CLAVE), "el 404 repite la clave: " + cuerpo);
        assertFalse(cuerpo.contains("/api/"), "el 404 repite la ruta: " + cuerpo);
    }

    @Test
    void elCuerpoDelNoDisponibleEsElMismoEnLasCuatroRutas() throws Exception {
        when(servicio.vitrina(any())).thenThrow(new CatalogoNoDisponibleException());
        when(servicio.productos(any(), any(), any(), any())).thenThrow(new CatalogoNoDisponibleException());
        when(servicio.imagen(any(), any())).thenThrow(new CatalogoNoDisponibleException());
        when(servicio.logo(any())).thenThrow(new CatalogoNoDisponibleException());

        String esperado = mvc.perform(get(BASE)).andReturn().getResponse().getContentAsString();
        for (String ruta : LAS_CUATRO) {
            String cuerpo = mvc.perform(get(ruta + "?pagina=-1")).andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString();
            assertEquals(esperado, cuerpo, ruta);
        }
    }

    @Test
    void elFiltroInvalidoDeLasRutasPublicasNoRepiteLaClaveNiLaRuta() throws Exception {
        when(servicio.productos(any(), any(), any(), any()))
                .thenThrow(new FiltroInvalidoException("La página debe ser un número entero, cero o mayor."));

        ResultActions r = mvc.perform(get(BASE + "/productos").param("pagina", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Filtro no válido"))
                .andExpect(jsonPath("$.instance").value("about:blank"));
        lasTresCabeceras(r);

        String cuerpo = r.andReturn().getResponse().getContentAsString();
        assertFalse(cuerpo.contains(CLAVE), "el 400 repite la clave: " + cuerpo);
        assertFalse(cuerpo.contains("/api/"), "el 400 repite la ruta: " + cuerpo);
    }

    @Test
    void unTramoCodificadoLlevaLasTresCabecerasYElFiltroInvalidoNoRepiteLaRuta() throws Exception {
        // «%69» es una «i»: Spring decodifica el tramo y el controlador responde, así que las cabeceras y el
        // `instance` neutro tienen que decidirse sobre la ruta decodificada y no sobre la cruda.
        when(servicio.productos(any(), any(), any(), any()))
                .thenThrow(new FiltroInvalidoException("La página debe ser un número entero, cero o mayor."));

        ResultActions r = mvc.perform(get(URI.create("/api/v1/publ%69co/catalogos/" + CLAVE + "/productos?pagina=-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.instance").value("about:blank"));
        lasTresCabeceras(r);
    }

    @Test
    void elHeadDeLasRutasNoQuedaAbierto() throws Exception {
        mvc.perform(head(BASE))
                .andExpect(status().isUnauthorized());
    }
}

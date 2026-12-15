package co.com.bspstore.sgip.api;

import co.com.bspstore.sgip.api.dto.ProductoEnCatalogo;
import co.com.bspstore.sgip.config.ConfiguracionSeguridad;
import co.com.bspstore.sgip.config.FiltroCambioClave;
import co.com.bspstore.sgip.config.FiltroEmpresaActiva;
import co.com.bspstore.sgip.config.FiltroSesion;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import co.com.bspstore.sgip.logica.ServicioProducto;
import co.com.bspstore.sgip.logica.ServicioProducto.PaginaDelCatalogo;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La página del catálogo (RF-16): los valores por omisión, quién puede filtrar por proveedor y qué forma recibe
 * cada rol. Pasa por la cadena de seguridad real, con el servicio simulado.
 */
@WebMvcTest(controllers = ProductoControlador.class)
@Import({ConfiguracionSeguridad.class, FiltroSesion.class, FiltroCambioClave.class,
        FiltroEmpresaActiva.class, ManejadorErrores.class})
class ProductoListaControladorTest {

    private static final String RUTA = "/api/v1/productos/lista";

    private static final ProductoEnCatalogo ARROZ = new ProductoEnCatalogo(55, "ARZ-500", "ARZ-500",
            "Arroz Diana", "500 g", null, null, 4, "Granos", 9, "Distribuidora La Esperanza",
            new BigDecimal("3100.00"), 120, 20, "ACTIVO", null, null, null, null, null, null, null, null,
            0, 0, 0, 0, null, 0, null, null, null, null, null, null, 1, false, "IVA");

    private static final PaginaDelCatalogo PAGINA = new PaginaDelCatalogo(List.of(ARROZ), 0, 25, 1);

    @Autowired MockMvc mvc;

    @MockitoBean ServicioProducto servicio;
    @MockitoBean ServicioSesion sesiones;
    @MockitoBean RepositorioPlataforma plataforma;

    @BeforeEach
    void empresaActiva() {
        when(plataforma.estadoDe(4)).thenReturn(Optional.of(EstadoEmpresa.ACTIVA));
    }

    private static RequestPostProcessor como(String rol) {
        var u = new UsuarioAutenticado(7, "ana@tienda.co", rol, 4);
        return authentication(new UsernamePasswordAuthenticationToken(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + rol))));
    }

    @Test
    void sinParametrosPideLaPaginaCeroDeVeinticinco() throws Exception {
        when(servicio.pagina(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(PAGINA);

        mvc.perform(get(RUTA).with(como("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamano").value(25))
                .andExpect(jsonPath("$.total").value(1));

        verify(servicio).pagina(isNull(), isNull(), isNull(), isNull(), eq(0), eq(25));
    }

    @Test
    void losFiltrosYLaPaginaPedidosLleganAlServicio() throws Exception {
        when(servicio.pagina(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(PAGINA);

        mvc.perform(get(RUTA).param("busqueda", "arroz").param("categoria", "4").param("proveedor", "9")
                        .param("estado", "CRITICO").param("pagina", "2").param("tamano", "100")
                        .with(como("ADMINISTRADOR")))
                .andExpect(status().isOk());

        verify(servicio).pagina("arroz", 4, 9, "CRITICO", 2, 100);
    }

    @Test
    void elAdministradorRecibeElProductoCompletoConCostoYProveedor() throws Exception {
        when(servicio.pagina(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(PAGINA);

        mvc.perform(get(RUTA).with(como("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].nombre").value("Arroz Diana"))
                .andExpect(jsonPath("$.elementos[0].costo").value(3100.00))
                .andExpect(jsonPath("$.elementos[0].proveedor").value("Distribuidora La Esperanza"));
    }

    @Test
    void elVendedorRecibeLaFormaDeVentaSinCostoNiProveedor() throws Exception {
        when(servicio.pagina(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(PAGINA);

        mvc.perform(get(RUTA).with(como("VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].nombre").value("Arroz Diana"))
                .andExpect(jsonPath("$.elementos[0].costo").doesNotExist())
                .andExpect(jsonPath("$.elementos[0].proveedor").doesNotExist())
                .andExpect(jsonPath("$.elementos[0].proveedorId").doesNotExist());
    }

    @Test
    void elVendedorNoFiltraPorProveedor() throws Exception {
        mvc.perform(get(RUTA).param("proveedor", "9").with(como("VENDEDOR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    void elProhibidoDelProveedorGanaAlTamanoInvalido() throws Exception {
        // El 403 sale en el controlador, antes de que el servicio llegue a mirar el tamaño.
        mvc.perform(get(RUTA).param("proveedor", "9").param("tamano", "0").with(como("VENDEDOR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    void unTamanoFueraDeRangoEsUn400ConSuTexto() throws Exception {
        when(servicio.pagina(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new FiltroInvalidoException("El tamaño de página va de 1 a 100."));

        mvc.perform(get(RUTA).param("tamano", "101").with(como("ADMINISTRADOR")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("El tamaño de página va de 1 a 100."));
    }

    @Test
    void unTamanoQueNoEsNumeroEsUn400() throws Exception {
        mvc.perform(get(RUTA).param("tamano", "abc").with(como("ADMINISTRADOR")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    void laRutaDeLaListaNoLaTomaElProductoPorIdentificador() throws Exception {
        when(servicio.pagina(any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(PAGINA);

        mvc.perform(get(RUTA).with(como("VENDEDOR"))).andExpect(status().isOk());

        verify(servicio, org.mockito.Mockito.never()).buscar(any());
    }
}

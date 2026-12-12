package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformePendientes;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioEncargos;
import co.com.bspstore.sgip.datos.RepositorioEncargos.TotalesDePendientes;
import co.com.bspstore.sgip.logica.FiltroInvalidoException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lo que no toca la base de los pendientes de reposición: el estado que se pide, el tope de la página y el
 * nombre del archivo. Las cifras las prueba {@code InformePendientesConBaseTest}.
 */
class ServicioInformePendientesTest {

    /** Mediodía en Bogotá del 26 de noviembre de 2026. */
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-26T17:00:00Z"), ZoneOffset.UTC);
    private static final TotalesDePendientes TOTALES = new TotalesDePendientes(3, 7, 9, 4);

    private final RepositorioEncargos repositorio = mock(RepositorioEncargos.class);
    private final ServicioInformePendientes servicio = new ServicioInformePendientes(repositorio, RELOJ);

    @BeforeEach
    void entrarComoAdministradorDeLaEmpresa4() {
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(7, "ana@tienda.co", "ADMINISTRADOR", 4), null, List.of()));
        SecurityContextHolder.setContext(contexto);
        when(repositorio.totalesParaInforme(4, false)).thenReturn(TOTALES);
        when(repositorio.paginaParaInforme(4, false, 0, 50)).thenReturn(List.of());
    }

    @AfterEach
    void salir() {
        SecurityContextHolder.clearContext();
    }

    // ------------------------------------------------------------------------------------ el estado

    @Test
    void sinEstadoEsPendiente() {
        assertEquals(EstadoDeReposicion.PENDIENTE, EstadoDeReposicion.de(null));
        assertEquals(EstadoDeReposicion.PENDIENTE, EstadoDeReposicion.de(""));
        assertEquals(EstadoDeReposicion.PENDIENTE, EstadoDeReposicion.de("   "));
    }

    @Test
    void elEstadoSeLeeSinEspaciosNiMayusculas() {
        assertEquals(EstadoDeReposicion.PENDIENTE, EstadoDeReposicion.de(" Pendiente "));
        assertEquals(EstadoDeReposicion.LLEGO, EstadoDeReposicion.de("LLEGO"));
        assertEquals(EstadoDeReposicion.LLEGO, EstadoDeReposicion.de("llego"));
        assertEquals(EstadoDeReposicion.LLEGO, EstadoDeReposicion.de("llegó"), "con la tilde que ve la pantalla");
    }

    @Test
    void elEstadoNoDependeDeLaConfiguracionRegional() {
        // En turco la «I» mayúscula baja a «ı» sin punto: con Locale.ROOT «PENDIENTE» sigue siendo pendiente.
        Locale anterior = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(EstadoDeReposicion.PENDIENTE, EstadoDeReposicion.de("PENDIENTE"));
            assertEquals(EstadoDeReposicion.LLEGO, EstadoDeReposicion.de("LLEGO"));
        } finally {
            Locale.setDefault(anterior);
        }
    }

    @Test
    void otroEstadoEsUn400ConSuTexto() {
        for (String malo : List.of("entregado", "todos", "pendientes", "lleg", "1")) {
            FiltroInvalidoException e = assertThrows(FiltroInvalidoException.class,
                    () -> EstadoDeReposicion.de(malo), malo);
            assertEquals("Filtra por estado pendiente o llegó.", e.getMessage());
        }
    }

    // ---------------------------------------------------------------------------- la página y el tope

    @Test
    void lasTarjetasSonLasDePendientesAunqueLaTablaSeaLaDeLosQueYaLlegaron() {
        when(repositorio.totalesParaInforme(4, true)).thenReturn(new TotalesDePendientes(3, 7, 9, 2));
        when(repositorio.paginaParaInforme(4, true, 0, 50)).thenReturn(List.of());

        InformePendientes informe = servicio.pagina(EstadoDeReposicion.LLEGO, 0, 50);

        assertEquals("LLEGO", informe.estado());
        assertEquals(3, informe.encargos());
        assertEquals(7, informe.unidadesPorReponer());
        assertEquals(9, informe.unidadesBajoCero());
        assertEquals(2, informe.totalFilas(), "solo el total de filas sigue al filtro");
    }

    @Test
    void elTamanoSeAcotaA200YLoQueNoEsPositivoUsaElDeOmision() {
        when(repositorio.paginaParaInforme(4, false, 0, 200)).thenReturn(List.of());
        when(repositorio.paginaParaInforme(4, false, 3, 200)).thenReturn(List.of());

        servicio.pagina(EstadoDeReposicion.PENDIENTE, 0, 1000);
        servicio.pagina(EstadoDeReposicion.PENDIENTE, 0, 0);
        servicio.pagina(EstadoDeReposicion.PENDIENTE, 0, -5);
        servicio.pagina(EstadoDeReposicion.PENDIENTE, 3, 200);

        verify(repositorio).paginaParaInforme(4, false, 0, 200);
        verify(repositorio, times(2)).paginaParaInforme(4, false, 0, 50);
        verify(repositorio).paginaParaInforme(4, false, 3, 200);
    }

    @Test
    void unaPaginaNegativaEsLaPrimera() {
        servicio.pagina(EstadoDeReposicion.PENDIENTE, -4, 50);

        verify(repositorio).paginaParaInforme(4, false, 0, 50);
    }

    @Test
    void laEmpresaSaleDeLaSesionNuncaDeUnParametro() {
        SecurityContext otra = SecurityContextHolder.createEmptyContext();
        otra.setAuthentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(8, "luis@otra.co", "ADMINISTRADOR", 9), null, List.of()));
        SecurityContextHolder.setContext(otra);
        when(repositorio.totalesParaInforme(9, false)).thenReturn(TOTALES);
        when(repositorio.paginaParaInforme(9, false, 0, 50)).thenReturn(List.of());

        InformePendientes informe = servicio.pagina(EstadoDeReposicion.PENDIENTE, 0, 50);

        assertEquals(TOTALES.encargos(), informe.encargos());
        verify(repositorio).paginaParaInforme(9, false, 0, 50);
    }

    // ------------------------------------------------------------------------------ el archivo

    @Test
    void elExcelSeLlamaComoElInformeYHoy() {
        assertEquals("informe-pendientes-reposicion-2026-11-26.xlsx", servicio.nombreDeArchivo());
    }

    @Test
    void sinTamanoElServicioPideLaPaginaDe50() {
        // El controlador pasa 0 cuando la dirección no trae «tamano»; el valor por omisión es de ParametrosComunes.
        servicio.pagina(EstadoDeReposicion.PENDIENTE, 0, 0);

        verify(repositorio).paginaParaInforme(4, false, 0, 50);
    }

    @Test
    void unTamanoMayorQueElTopeSeAcotaA200YUnaPaginaNegativaEsLaPrimera() {
        when(repositorio.paginaParaInforme(4, false, 0, 200)).thenReturn(List.of());

        servicio.pagina(EstadoDeReposicion.PENDIENTE, -3, 5000);

        verify(repositorio).paginaParaInforme(4, false, 0, 200);
    }
}

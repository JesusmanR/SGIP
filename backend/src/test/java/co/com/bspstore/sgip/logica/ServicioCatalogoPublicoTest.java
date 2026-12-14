package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioCatalogoPublico;
import co.com.bspstore.sgip.modelo.EstadoCatalogo;
import co.com.bspstore.sgip.modelo.Funcion;
import co.com.bspstore.sgip.modelo.Plan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Las reglas del lado del administrador del catálogo público, sin base: qué exige el plan, cuándo se crea la
 * clave y qué pasa si la clave generada ya existe. Lo que la base garantiza (la unicidad, las mayúsculas) lo
 * comprueba {@code CatalogoPublicoConBaseTest}.
 */
@ExtendWith(MockitoExtension.class)
class ServicioCatalogoPublicoTest {

    private static final Integer EMPRESA = 4;

    @Mock RepositorioCatalogoPublico repositorio;
    @Mock ValidadorDePlan planes;
    @Mock GeneradorDeClave generador;

    private ServicioCatalogoPublico servicio;

    @BeforeEach
    void preparar() {
        servicio = new ServicioCatalogoPublico(repositorio, planes, generador);
        var u = new UsuarioAutenticado(7, "ana@tienda.co", "ADMINISTRADOR", EMPRESA);
        SecurityContext c = SecurityContextHolder.createEmptyContext();
        c.setAuthentication(new UsernamePasswordAuthenticationToken(u, null, List.of()));
        SecurityContextHolder.setContext(c);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private void planNoIncluye() {
        doThrow(new PlanNoIncluyeException(Plan.CRECE, Funcion.CATALOGO_QR))
                .when(planes).exigir(EMPRESA, Funcion.CATALOGO_QR);
    }

    @Test
    void elEstadoEsElDeLaEmpresaDeLaSesion() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(false, null));

        assertEquals(new EstadoCatalogo(false, null), servicio.estado());
        verifyNoInteractions(planes);
    }

    @Test
    void encenderSinClaveLaCreaYLaDevuelve() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(false, null))
                .thenReturn(new EstadoCatalogo(true, "K".repeat(32)));
        when(generador.nueva()).thenReturn("K".repeat(32));
        when(repositorio.guardarClaveSiFalta(EMPRESA, "K".repeat(32))).thenReturn(true);

        EstadoCatalogo e = servicio.cambiarActivo(true);

        assertEquals(new EstadoCatalogo(true, "K".repeat(32)), e);
        InOrder orden = inOrder(planes, repositorio);
        orden.verify(planes).exigir(EMPRESA, Funcion.CATALOGO_QR);
        orden.verify(repositorio).guardarClaveSiFalta(EMPRESA, "K".repeat(32));
        orden.verify(repositorio).guardarActivo(EMPRESA, true);
    }

    @Test
    void encenderConClaveLaConservaYNoGeneraOtra() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(false, "V".repeat(32)));

        servicio.cambiarActivo(true);

        verify(repositorio).guardarActivo(EMPRESA, true);
        verifyNoInteractions(generador);
        verify(repositorio, never()).guardarClave(eq(EMPRESA), anyString());
        verify(repositorio, never()).guardarClaveSiFalta(eq(EMPRESA), anyString());
    }

    @Test
    void apagarNoExigeElPlanYConservaLaClave() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(true, "V".repeat(32)));

        servicio.cambiarActivo(false);

        verifyNoInteractions(planes, generador);
        verify(repositorio).guardarActivo(EMPRESA, false);
        verify(repositorio, never()).guardarClave(eq(EMPRESA), anyString());
        verify(repositorio, never()).guardarClaveSiFalta(eq(EMPRESA), anyString());
    }

    @Test
    void encenderSinElPlanLanzaYNoEscribeNada() {
        planNoIncluye();

        assertThrows(PlanNoIncluyeException.class, () -> servicio.cambiarActivo(true));

        verify(repositorio, never()).guardarActivo(eq(EMPRESA), org.mockito.ArgumentMatchers.anyBoolean());
        verifyNoInteractions(generador);
    }

    @Test
    void cambiarLaClaveSinElPlanLanzaYNoEscribeNada() {
        planNoIncluye();

        assertThrows(PlanNoIncluyeException.class, () -> servicio.cambiarClave());

        verify(repositorio, never()).guardarClave(eq(EMPRESA), anyString());
    }

    @Test
    void cambiarLaClaveGuardaUnaNuevaYDevuelveElEstado() {
        when(generador.nueva()).thenReturn("N".repeat(32));
        when(repositorio.guardarClave(EMPRESA, "N".repeat(32))).thenReturn(true);
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(true, "N".repeat(32)));

        assertEquals(new EstadoCatalogo(true, "N".repeat(32)), servicio.cambiarClave());

        verify(planes).exigir(EMPRESA, Funcion.CATALOGO_QR);
        verify(repositorio, never()).guardarActivo(eq(EMPRESA), org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void siLaClaveChocaDosVecesQuedaLaTercera() {
        when(generador.nueva()).thenReturn("A".repeat(32), "B".repeat(32), "C".repeat(32));
        when(repositorio.guardarClave(EMPRESA, "A".repeat(32))).thenReturn(false);
        when(repositorio.guardarClave(EMPRESA, "B".repeat(32))).thenReturn(false);
        when(repositorio.guardarClave(EMPRESA, "C".repeat(32))).thenReturn(true);
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(true, "C".repeat(32)));

        assertEquals("C".repeat(32), servicio.cambiarClave().clave());

        verify(generador, times(3)).nueva();
        verify(repositorio, times(3)).guardarClave(eq(EMPRESA), anyString());
    }

    @Test
    void encenderTambienReintentaSiLaClaveChoca() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(false, null))
                .thenReturn(new EstadoCatalogo(true, "B".repeat(32)));
        when(generador.nueva()).thenReturn("A".repeat(32), "B".repeat(32));
        when(repositorio.guardarClaveSiFalta(EMPRESA, "A".repeat(32))).thenReturn(false);
        when(repositorio.guardarClaveSiFalta(EMPRESA, "B".repeat(32))).thenReturn(true);

        assertEquals("B".repeat(32), servicio.cambiarActivo(true).clave());

        verify(repositorio).guardarActivo(EMPRESA, true);
        verify(repositorio, never()).guardarClave(eq(EMPRESA), anyString());
    }

    /**
     * El doble clic: otra petición dejó la clave entre la lectura y la escritura. {@code guardarClaveSiFalta}
     * devuelve true sin escribir, y la respuesta es la clave que quedó, no la que este hilo generó.
     */
    @Test
    void siOtraPeticionYaDejoLaClaveDevuelveEsaSinLanzar() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(false, null))
                .thenReturn(new EstadoCatalogo(true, "O".repeat(32)));
        when(generador.nueva()).thenReturn("G".repeat(32));
        when(repositorio.guardarClaveSiFalta(EMPRESA, "G".repeat(32))).thenReturn(true);

        EstadoCatalogo e = servicio.cambiarActivo(true);

        assertEquals(new EstadoCatalogo(true, "O".repeat(32)), e);
        verify(generador, times(1)).nueva();
        verify(repositorio, never()).guardarClave(eq(EMPRESA), anyString());
    }

    @Test
    void tras3ChoquesSeguidosSeRindeConUn409YNoEnciendeNada() {
        when(repositorio.estadoDe(EMPRESA)).thenReturn(new EstadoCatalogo(false, null));
        when(generador.nueva()).thenReturn("A".repeat(32));
        when(repositorio.guardarClaveSiFalta(EMPRESA, "A".repeat(32))).thenReturn(false);
        when(repositorio.guardarClave(EMPRESA, "A".repeat(32))).thenReturn(false);

        assertThrows(RegistroRepetidoException.class, () -> servicio.cambiarActivo(true));
        assertThrows(RegistroRepetidoException.class, () -> servicio.cambiarClave());

        verify(generador, times(6)).nueva();
        verify(repositorio, never()).guardarActivo(eq(EMPRESA), org.mockito.ArgumentMatchers.anyBoolean());
    }
}

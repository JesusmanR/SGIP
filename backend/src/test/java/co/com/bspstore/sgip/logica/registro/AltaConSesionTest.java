package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa;
import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.logica.AltaDeEmpresa;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El alta y la sesión en una sola transacción: el núcleo, la aceptación de los términos, el token y la bitácora. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AltaConSesionTest {

    /** La dirección completa, no su bloque /64: la sesión y el ingreso la guardan como en el ingreso normal. */
    private static final String DIRECCION = "2001:db8:1:2:aaaa::1";
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-22T03:30:00Z"), ZoneOffset.UTC);

    @Mock AltaDeEmpresa nucleo;
    @Mock ServicioSesion sesiones;
    @Mock AuditoriaAccesoRepositorio auditoria;

    private final Usuario ana = new Usuario(new Rol("ADMINISTRADOR", "Operación"), "Ana Pérez",
            "ana@tienda.co", "hash");
    private AltaConSesion alta;

    @BeforeEach
    void preparar() {
        alta = new AltaConSesion(nucleo, sesiones, auditoria, RELOJ);
        when(nucleo.crear(any(), any())).thenReturn(new AltaDeEmpresa.Alta(12, ana));
        when(sesiones.abrir(ana, DIRECCION, "Chrome")).thenReturn("token-nuevo");
    }

    private ServicioAutenticacion.Ingreso crear() {
        return crear(null);
    }

    private ServicioAutenticacion.Ingreso crear(String googleSub) {
        return alta.crear(new SolicitudRegistro("Tienda Ana S.A.S.", TipoDocumentoEmpresa.CC, "900123456",
                "Bucaramanga", "3001234567", "Ana Pérez", "ana@tienda.co", "Clave2026xyz", "2026-12-21"),
                DIRECCION, "Chrome", googleSub);
    }

    @Test
    void conGoogleElAdministradorQuedaVinculadoASuSubEnLaMismaAlta() {
        ServicioAutenticacion.Ingreso ingreso = crear("110169484474386276334");

        assertEquals("110169484474386276334", ingreso.usuario().getGoogleSub());
        assertEquals("2026-12-21", ana.getTerminosVersion());
        assertEquals("token-nuevo", ingreso.token());
    }

    @Test
    void sinGoogleElAdministradorNoQuedaVinculado() {
        crear();

        assertNull(ana.getGoogleSub());
    }

    @Test
    void elNucleoRecibeLosDatosSinPlanYConElCorreoDelAdministradorComoContacto() {
        crear();

        ArgumentCaptor<SolicitudAltaEmpresa> pedida = ArgumentCaptor.forClass(SolicitudAltaEmpresa.class);
        verify(nucleo).crear(pedida.capture(), eq(new AltaDeEmpresa.Origen.RegistroPropio()));
        assertNull(pedida.getValue().plan());
        assertEquals(new SolicitudAltaEmpresa(TipoDocumentoEmpresa.CC, "900123456", "Tienda Ana S.A.S.",
                "ana@tienda.co", "3001234567", "Bucaramanga", null, "Ana Pérez", "ana@tienda.co", "Clave2026xyz"),
                pedida.getValue());
    }

    @Test
    void elAdministradorQuedaConLaVersionDeLosTerminosYLaHoraDeBogota() {
        crear();

        assertEquals("2026-12-21", ana.getTerminosVersion());
        assertEquals(LocalDateTime.of(2026, 12, 21, 22, 30), ana.getTerminosAceptadosEn());
    }

    @Test
    void abreLaSesionYDejaElIngresoEnLaBitacora() {
        ServicioAutenticacion.Ingreso ingreso = crear();

        assertSame(ana, ingreso.usuario());
        assertEquals("token-nuevo", ingreso.token());
        ArgumentCaptor<AuditoriaAcceso> fila = ArgumentCaptor.forClass(AuditoriaAcceso.class);
        verify(auditoria).save(fila.capture());
        assertTrue(fila.getValue().isExitoso());
        assertNull(fila.getValue().getMotivo());
        assertEquals("ana@tienda.co", fila.getValue().getCorreo());
        assertEquals(DIRECCION, fila.getValue().getOrigen());
    }

    /** Con el nivel por omisión de MySQL, la siembra de genéricos bloquea huecos y dos altas a la vez se estorban. */
    @Test
    void esUnaTransaccionConLecturaConfirmada() throws NoSuchMethodException {
        Transactional transaccional = AltaConSesion.class
                .getMethod("crear", SolicitudRegistro.class, String.class, String.class, String.class)
                .getAnnotation(Transactional.class);

        assertNotNull(transaccional);
        assertEquals(Isolation.READ_COMMITTED, transaccional.isolation());
    }
}

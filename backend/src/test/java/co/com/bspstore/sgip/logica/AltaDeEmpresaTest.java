package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.RolRepositorio;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.modelo.AccionPlataforma;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El núcleo del alta se prueba solo, con el reloj fijo y los repositorios
 * simulados. Lo que cada camino (plataforma o registro propio) cambia llega
 * como {@link AltaDeEmpresa.Origen}; el resto del alta ya lo cubre
 * {@code ServicioPlataformaTest} a través de {@code darDeAlta}.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AltaDeEmpresaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 21);
    private static final int EMPRESA_ID = 12;
    private static final int ADMINISTRADOR_ID = 31;
    private static final int SUPER_ADMIN = 1;

    @Mock RepositorioPlataforma plataforma;
    @Mock UsuarioRepositorio usuarios;
    @Mock RolRepositorio roles;

    private AltaDeEmpresa alta;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(
                ZonedDateTime.of(HOY.atTime(10, 0), ZoneId.of("America/Bogota")).toInstant(),
                ZoneId.of("America/Bogota"));
        alta = new AltaDeEmpresa(plataforma, usuarios, roles, reloj);

        when(plataforma.existeNit(anyString())).thenReturn(false);
        when(usuarios.existsByCorreo(anyString())).thenReturn(false);
        when(plataforma.insertarEmpresa(any(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(EMPRESA_ID);
        when(plataforma.diasDePrueba(any())).thenReturn(30);
        when(roles.findByNombre("ADMINISTRADOR"))
                .thenReturn(Optional.of(new Rol("ADMINISTRADOR", "Operación del negocio")));
        // Lo que hace la base al guardar: asigna el identificador. Sin él, el
        // responsable esperado y el real serían los dos nulos.
        when(usuarios.save(any(Usuario.class))).thenAnswer(i -> {
            Usuario u = i.getArgument(0);
            ReflectionTestUtils.setField(u, "id", ADMINISTRADOR_ID);
            return u;
        });
    }

    private SolicitudAltaEmpresa solicitud() {
        return new SolicitudAltaEmpresa(
                TipoDocumentoEmpresa.NIT, "900.123.456", "Tienda Ana S.A.S.", "contacto@tienda.co",
                "3001234567", "Bucaramanga", null,
                "Ana Pérez", "Ana@Tienda.CO", "clave-de-prueba");
    }

    @Test
    void delegadaPorLaPlataformaExigeCambiarLaClave() {
        AltaDeEmpresa.Alta creada = alta.crear(solicitud(), new AltaDeEmpresa.Origen.Plataforma(SUPER_ADMIN));

        assertEquals(Integer.valueOf(EMPRESA_ID), creada.empresaId());
        assertTrue(creada.administrador().isCambioClaveRequerido());
        verify(plataforma).registrar(SUPER_ADMIN, EMPRESA_ID, AccionPlataforma.EMPRESA_ALTA,
                "empresas", "900123456", null, "PRUEBA", "administrador inicial ana@tienda.co");
    }

    @Test
    void elRegistroPropioNoExigeCambiarLaClaveYRespondeElNuevoAdministrador() {
        AltaDeEmpresa.Alta creada = alta.crear(solicitud(), new AltaDeEmpresa.Origen.RegistroPropio());

        assertFalse(creada.administrador().isCambioClaveRequerido());
        assertEquals(Integer.valueOf(ADMINISTRADOR_ID), creada.administrador().getId());
        verify(plataforma).registrar(eq(ADMINISTRADOR_ID), eq(EMPRESA_ID),
                eq(AccionPlataforma.EMPRESA_ALTA), eq("empresas"), eq("900123456"),
                isNull(), eq("PRUEBA"), eq("registro propio"));
    }

    @Test
    void elRegistroPropioNaceEnEmprendeConTreintaDiasDePrueba() {
        alta.crear(solicitud(), new AltaDeEmpresa.Origen.RegistroPropio());

        verify(plataforma).insertarSuscripcion(EMPRESA_ID, Plan.EMPRENDE, HOY, HOY.plusDays(30));
    }

    @Test
    void crearExigeUnaTransaccionAbierta() throws NoSuchMethodException {
        Transactional transaccional = AltaDeEmpresa.class
                .getMethod("crear", SolicitudAltaEmpresa.class, AltaDeEmpresa.Origen.class)
                .getAnnotation(Transactional.class);

        assertEquals(Propagation.MANDATORY, transaccional.propagation());
    }

    /** Ni la empresa, ni el usuario, ni la bitácora: el choque se dice antes de la primera escritura. */
    private void noEscribioNada() {
        verify(plataforma, never()).insertarEmpresa(any(), any(), any(), any(), any(), any());
        verify(usuarios, never()).save(any());
        verify(plataforma, never()).registrar(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void unCorreoRepetidoNoEscribeNada() {
        when(usuarios.existsByCorreo("ana@tienda.co")).thenReturn(true);

        assertThrows(CorreoRepetidoException.class,
                () -> alta.crear(solicitud(), new AltaDeEmpresa.Origen.RegistroPropio()));

        noEscribioNada();
    }

    @Test
    void unDocumentoRepetidoNoEscribeNada() {
        when(plataforma.existeNit("900123456")).thenReturn(true);

        assertThrows(NitRepetidoException.class,
                () -> alta.crear(solicitud(), new AltaDeEmpresa.Origen.Plataforma(SUPER_ADMIN)));

        noEscribioNada();
    }
}

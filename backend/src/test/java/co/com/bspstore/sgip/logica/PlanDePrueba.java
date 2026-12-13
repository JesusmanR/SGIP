package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import org.mockito.Mockito;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Un {@link ValidadorDePlan} de verdad sobre un {@link ServicioPlan} de verdad, con solo la base simulada.
 *
 * Las pruebas de los puntos de entrada lo usan en lugar de un validador simulado a propósito: un simulado que
 * lanza «cuando se le pide» solo prueba que el servicio lo llama; con este, el plan efectivo (la prueba
 * vigente vale Pro) se calcula como en producción y la prueba falla si alguien cambia esa regla.
 */
final class PlanDePrueba {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final Instant AHORA = Instant.parse("2026-12-12T15:00:00Z");
    private static final LocalDate FIN_PRUEBA = LocalDate.of(2026, 12, 22);

    private PlanDePrueba() {
        // Clase de ayudas: no se instancia
    }

    /** Una empresa activa con el plan guardado {@code guardado}: el efectivo es el mismo. */
    static ValidadorDePlan validador(Plan guardado) {
        return validador(guardado, EstadoEmpresa.ACTIVA);
    }

    /** Una empresa en su prueba gratuita vigente, con {@code guardado} en la suscripción: el efectivo es Pro. */
    static ValidadorDePlan validadorEnPrueba(Plan guardado) {
        return validador(guardado, EstadoEmpresa.PRUEBA);
    }

    private static ValidadorDePlan validador(Plan guardado, EstadoEmpresa estado) {
        return new ValidadorDePlan(servicio(Mockito.mock(RepositorioPlataforma.class), guardado, estado));
    }

    /**
     * Un {@link ServicioPlan} de verdad sobre la {@code plataforma} que da la prueba (para poder verificar
     * después qué se le pidió, p. ej. el bloqueo de la suscripción): empresa activa con ese plan guardado.
     */
    static ServicioPlan servicio(RepositorioPlataforma plataforma, Plan guardado) {
        return servicio(plataforma, guardado, EstadoEmpresa.ACTIVA);
    }

    /** Lo mismo con la prueba gratuita vigente: el efectivo es Pro aunque el guardado sea {@code guardado}. */
    static ServicioPlan servicioEnPrueba(RepositorioPlataforma plataforma, Plan guardado) {
        return servicio(plataforma, guardado, EstadoEmpresa.PRUEBA);
    }

    private static ServicioPlan servicio(RepositorioPlataforma plataforma, Plan guardado, EstadoEmpresa estado) {
        Mockito.lenient().when(plataforma.estadoDe(Mockito.anyInt())).thenReturn(Optional.of(estado));
        Mockito.lenient().when(plataforma.finDePruebaDe(Mockito.anyInt())).thenReturn(Optional.of(FIN_PRUEBA));
        Mockito.lenient().when(plataforma.planDe(Mockito.anyInt())).thenReturn(Optional.of(guardado.name()));
        return new ServicioPlan(plataforma, Clock.fixed(AHORA, BOGOTA));
    }
}

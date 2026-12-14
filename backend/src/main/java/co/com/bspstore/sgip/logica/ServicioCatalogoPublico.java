package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.RepositorioCatalogoPublico;
import co.com.bspstore.sgip.modelo.EstadoCatalogo;
import co.com.bspstore.sgip.modelo.Funcion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que el administrador hace con el catálogo público de su empresa: ver su estado, encenderlo o apagarlo y
 * cambiar el enlace (spec del catálogo QR, §4.2 y §4.3).
 *
 * La empresa es siempre la de la sesión. Encender y cambiar el enlace exigen la función del plan; apagar no, para
 * que el servidor nunca impida retirar un catálogo; sin el plan, la puerta pública ya responde 404. Bajar de plan no apaga la bandera: la página
 * pública deja de responder mientras la puerta no se cumpla y vuelve con el mismo enlace si regresa a Pro.
 */
@Service
public class ServicioCatalogoPublico {

    /** Cuántas veces se intenta guardar una clave generada antes de rendirse (un choque es casi imposible). */
    private static final int INTENTOS = 3;

    private final RepositorioCatalogoPublico repositorio;
    private final ValidadorDePlan planes;
    private final GeneradorDeClave generador;

    public ServicioCatalogoPublico(RepositorioCatalogoPublico repositorio, ValidadorDePlan planes,
                                   GeneradorDeClave generador) {
        this.repositorio = repositorio;
        this.planes = planes;
        this.generador = generador;
    }

    @Transactional(readOnly = true)
    public EstadoCatalogo estado() {
        return repositorio.estadoDe(ContextoEmpresa.empresaActual());
    }

    /**
     * Enciende o apaga. Al encender por primera vez se crea la clave; las veces siguientes se conserva, y apagar
     * nunca la toca.
     */
    @Transactional
    public EstadoCatalogo cambiarActivo(boolean activo) {
        Integer empresaId = ContextoEmpresa.empresaActual();
        if (activo) {
            planes.exigir(empresaId, Funcion.CATALOGO_QR);
            if (repositorio.estadoDe(empresaId).clave() == null) {
                crearClave(empresaId, true);
            }
        }
        repositorio.guardarActivo(empresaId, activo);
        return repositorio.estadoDe(empresaId);
    }

    /** Cambia el enlace: el anterior deja de funcionar. No cambia si está publicado o no. */
    @Transactional
    public EstadoCatalogo cambiarClave() {
        Integer empresaId = ContextoEmpresa.empresaActual();
        planes.exigir(empresaId, Funcion.CATALOGO_QR);
        crearClave(empresaId, false);
        return repositorio.estadoDe(empresaId);
    }

    /**
     * Genera y guarda una clave; si choca con la de otra empresa prueba con otra, hasta {@link #INTENTOS} veces.
     * Agotarlos es un 409 que pide repetir (con 192 bits al azar no ocurre; si ocurriera, repetir lo resuelve).
     *
     * Al encender solo se escribe si falta ({@code soloSiFalta}): si otra petición ya dejó la clave (doble clic),
     * no se pisa y quien llama relee la que quedó. Al cambiar el enlace se reemplaza siempre.
     */
    private void crearClave(Integer empresaId, boolean soloSiFalta) {
        for (int i = 0; i < INTENTOS; i++) {
            String clave = generador.nueva();
            boolean guardada = soloSiFalta
                    ? repositorio.guardarClaveSiFalta(empresaId, clave)
                    : repositorio.guardarClave(empresaId, clave);
            if (guardada) {
                return;
            }
        }
        throw new RegistroRepetidoException("No se pudo crear el enlace del catálogo. Vuelve a intentarlo.");
    }
}

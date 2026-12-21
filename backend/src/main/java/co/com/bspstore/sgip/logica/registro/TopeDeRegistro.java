package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.datos.RepositorioIntentosDeRegistro;
import co.com.bspstore.sgip.logica.LimiteDeRegistroException;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import co.com.bspstore.sgip.modelo.MotivoRechazo;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * Cuántos registros se admiten desde un mismo origen: diez intentos en la última hora, salgan bien o mal.
 *
 * No es transaccional, y quien lo llama tampoco puede serlo. {@code save} confirma la fila por sí solo y el conteo es
 * otra lectura: confirmar antes de contar es lo que impide que una ráfaga simultánea se cuele, porque el que confirma
 * de undécimo ve al menos once filas. Dentro de una transacción nadie vería las filas de los demás, y un alta que
 * fallara después desharía la suya.
 *
 * Un intento rechazado también cuenta, así que insistir alarga la espera.
 */
@Component
public class TopeDeRegistro {

    static final int INTENTOS_POR_HORA = 10;

    private final AuditoriaAccesoRepositorio auditoria;
    private final RepositorioIntentosDeRegistro intentos;
    private final Clock reloj;

    public TopeDeRegistro(AuditoriaAccesoRepositorio auditoria, RepositorioIntentosDeRegistro intentos,
                          Clock reloj) {
        this.auditoria = auditoria;
        this.intentos = intentos;
        this.reloj = reloj;
    }

    /**
     * Anota este intento y falla si con él el origen pasa del tope.
     *
     * @param origen el de {@link OrigenDeRegistro#de}: se cuenta por el mismo valor que se guarda
     * @throws LimiteDeRegistroException si ya van más de {@value #INTENTOS_POR_HORA} en la última hora
     */
    public void exigir(String correo, String origen) {
        auditoria.save(AuditoriaAcceso.evento(null, correo, false, MotivoRechazo.REGISTRO_INTENTO, origen));
        if (intentos.contarDesde(origen, Hoy.ahora(reloj).minusHours(1)) > INTENTOS_POR_HORA) {
            throw new LimiteDeRegistroException();
        }
    }
}

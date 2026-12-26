package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa;
import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.datos.AuditoriaAccesoRepositorio;
import co.com.bspstore.sgip.logica.AltaDeEmpresa;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.ServicioSesion;
import co.com.bspstore.sgip.modelo.AuditoriaAcceso;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Hoy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * La parte del registro que escribe, en una sola transacción: la empresa con su administrador, la aceptación de los
 * términos, la sesión y el ingreso en la bitácora. O queda todo, o no queda nada y la persona puede reintentar.
 *
 * Va en su propio componente porque {@link ServicioRegistro} no es transaccional y una llamada dentro de la misma
 * clase no abriría transacción.
 *
 * {@code READ_COMMITTED}: dos altas a la vez ya son normales, y con el nivel por omisión de MySQL la siembra de los
 * genéricos bloquea huecos del índice; dos negocios distintos se esperarían o se interbloquearían.
 *
 * No llama a {@code ServicioAutenticacion.ingresar}: este exige que leer al usuario sea la primera lectura de su
 * transacción, y repetiría el cálculo de una clave que se acaba de derivar.
 */
@Component
public class AltaConSesion {

    private final AltaDeEmpresa nucleo;
    private final ServicioSesion sesiones;
    private final AuditoriaAccesoRepositorio auditoria;
    private final Clock reloj;

    public AltaConSesion(AltaDeEmpresa nucleo, ServicioSesion sesiones, AuditoriaAccesoRepositorio auditoria,
                         Clock reloj) {
        this.nucleo = nucleo;
        this.sesiones = sesiones;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /**
     * @param s         ya normalizada y comprobada por {@link ServicioRegistro}
     * @param direccion la de la petición, completa: la sesión y el ingreso la guardan (y la recortan) como en el
     *                  ingreso normal. El bloque /64 de {@link OrigenDeRegistro} es solo para contar intentos.
     * @param googleSub la cuenta de Google con que se registra, o nulo en el registro con clave
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServicioAutenticacion.Ingreso crear(SolicitudRegistro s, String direccion, String dispositivo,
                                               String googleSub) {
        // 1. La empresa y su administrador. Sin plan: nace en el de omisión, que es el más pequeño. El correo de
        //    contacto es el suyo, para que la plataforma sepa a quién escribir; lo puede cambiar en «Mi empresa».
        Usuario administrador = nucleo.crear(
                new SolicitudAltaEmpresa(s.tipoDocumento(), s.nit(), s.razonSocial(), s.correo(), s.telefono(),
                        s.ciudad(), null, s.nombre(), s.correo(), s.clave()),
                new AltaDeEmpresa.Origen.RegistroPropio()).administrador();

        // 2. Qué texto aceptó y cuándo.
        administrador.aceptarTerminos(TerminosDelServicio.VERSION, Hoy.ahora(reloj));
        // Con Google, el vínculo nace con la cuenta y en su misma transacción: o quedan los dos, o ninguno.
        if (googleSub != null) {
            administrador.vincularGoogle(googleSub);
        }

        // 3. La sesión abierta y su ingreso en la bitácora, como en cualquier otro ingreso correcto.
        String token = sesiones.abrir(administrador, direccion, dispositivo);
        auditoria.save(AuditoriaAcceso.exitoso(administrador, direccion));
        return new ServicioAutenticacion.Ingreso(administrador, token);
    }
}

package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.api.dto.SolicitudRegistroGoogle;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.DocumentoEmpresa;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.TerminosDesactualizadosException;
import co.com.bspstore.sgip.logica.google.CuentaConClaveException;
import co.com.bspstore.sgip.logica.google.IdentidadGoogle;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * El registro público: una persona crea su propio negocio y queda con la sesión abierta.
 *
 * No es transaccional a propósito: el tope tiene que confirmar su fila antes de contar, y tiene que quedar aunque el
 * registro no termine. Lo que sí es una sola unidad, el alta con su sesión, vive en {@link AltaConSesion}.
 *
 * Los repetidos se comprueban aquí, con los textos de quien se registra, y otra vez en el núcleo del alta. Si dos
 * registros iguales pasan a la vez las dos comprobaciones, la clave única rechaza al segundo y su transacción se
 * deshace entera.
 */
@Service
public class ServicioRegistro {

    static final String CORREO_REPETIDO = "Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.";
    static final String DOCUMENTO_REPETIDO = "Ya hay un negocio registrado con ese número de documento.";

    private static final SecureRandom AZAR = new SecureRandom();

    private final UsuarioRepositorio usuarios;
    private final RepositorioPlataforma plataforma;
    private final TopeDeRegistro tope;
    private final AltaConSesion alta;

    public ServicioRegistro(UsuarioRepositorio usuarios, RepositorioPlataforma plataforma, TopeDeRegistro tope,
                            AltaConSesion alta) {
        this.usuarios = usuarios;
        this.plataforma = plataforma;
        this.tope = tope;
        this.alta = alta;
    }

    /**
     * Registra el negocio y devuelve al administrador con el token de su sesión.
     *
     * @param direccion la de la petición, sin tratar. Se reduce al origen solo para contar el tope; la sesión y el
     *                  ingreso guardan la dirección completa, como cualquier otro ingreso
     */
    public ServicioAutenticacion.Ingreso registrar(SolicitudRegistro s, String direccion, String dispositivo) {
        return registrar(s, direccion, dispositivo, null, () -> new CorreoRepetidoException(CORREO_REPETIDO));
    }

    /**
     * Registra el negocio con una cuenta de Google ya verificada y deja al administrador vinculado a ella.
     *
     * Es el mismo camino que {@link #registrar(SolicitudRegistro, String, String)}, en el mismo orden: términos, tope,
     * correo, documento y alta. El correo es el del token y la contraseña una aleatoria que nadie conoce ni se
     * muestra: para tener contraseña, la persona usa «¿Olvidaste tu contraseña?».
     *
     * Un correo que ya tiene cuenta no se vincula (toma anticipada): es {@link CuentaConClaveException}, también si
     * otro registro lo creó un instante antes y solo lo nota el núcleo del alta.
     *
     * Sin {@code Validator} programático: el correo lo validó el verificador con la regla del registro, lo demás lo
     * validó {@code @Valid} sobre {@link SolicitudRegistroGoogle}, y la clave aleatoria siempre cumple.
     */
    public ServicioAutenticacion.Ingreso registrarConGoogle(SolicitudRegistroGoogle s, IdentidadGoogle identidad,
                                                            String direccion, String dispositivo) {
        SolicitudRegistro conClaveAleatoria = new SolicitudRegistro(s.razonSocial(), s.tipoDocumento(), s.nit(),
                s.ciudad(), s.telefono(), s.nombre(), identidad.correo(), claveAleatoria(), s.terminosVersion());
        try {
            return registrar(conClaveAleatoria, direccion, dispositivo, identidad.sub(), CuentaConClaveException::new);
        } catch (CorreoRepetidoException e) {
            throw new CuentaConClaveException();
        }
    }

    /** 32 bytes al azar en Base64 URL sin relleno: 43 caracteres, dentro del largo que admite una clave. */
    private static String claveAleatoria() {
        byte[] bytes = new byte[32];
        AZAR.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * El cuerpo común de los dos registros.
     *
     * @param googleSub      la cuenta de Google que se vincula, o nulo en el registro con clave
     * @param correoRepetido lo que se lanza si el correo ya tiene cuenta: cada registro lo dice a su manera
     */
    private ServicioAutenticacion.Ingreso registrar(SolicitudRegistro s, String direccion, String dispositivo,
                                                    String googleSub,
                                                    Supplier<? extends RuntimeException> correoRepetido) {
        // 1. Lo que la persona puede corregir en el formulario, antes de contar: un error al escribir no gasta intento.
        String nit = DocumentoEmpresa.normalizar(s.nit());
        if (!TerminosDelServicio.VERSION.equals(s.terminosVersion())) {
            throw new TerminosDesactualizadosException();
        }
        String correo = s.correo().toLowerCase(Locale.ROOT);

        // 2. El tope, antes de consultar nada: quien lo pasó tampoco averigua qué correos tienen cuenta.
        String origen = OrigenDeRegistro.de(direccion);
        tope.exigir(correo, origen);

        // 3. El correo primero: quien reintenta tras perder la conexión ya tiene su cuenta, y debe leer
        //    «Inicia sesión», no que alguien usó su documento.
        if (usuarios.existsByCorreo(correo)) {
            throw correoRepetido.get();
        }
        if (plataforma.existeNit(nit)) {
            throw new NitRepetidoException(DOCUMENTO_REPETIDO);
        }

        // 4. El alta y la sesión, juntas en una transacción.
        return alta.crear(new SolicitudRegistro(s.razonSocial(), s.tipoDocumento(), nit, s.ciudad(), s.telefono(),
                s.nombre(), correo, s.clave(), s.terminosVersion()), direccion, dispositivo, googleSub);
    }
}

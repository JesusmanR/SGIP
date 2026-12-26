package co.com.bspstore.sgip.logica.registro;

import co.com.bspstore.sgip.api.dto.SolicitudRegistro;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.logica.CorreoRepetidoException;
import co.com.bspstore.sgip.logica.DocumentoEmpresa;
import co.com.bspstore.sgip.logica.NitRepetidoException;
import co.com.bspstore.sgip.logica.ServicioAutenticacion;
import co.com.bspstore.sgip.logica.TerminosDesactualizadosException;
import org.springframework.stereotype.Service;

import java.util.Locale;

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
            throw new CorreoRepetidoException(CORREO_REPETIDO);
        }
        if (plataforma.existeNit(nit)) {
            throw new NitRepetidoException(DOCUMENTO_REPETIDO);
        }

        // 4. El alta y la sesión, juntas en una transacción.
        return alta.crear(new SolicitudRegistro(s.razonSocial(), s.tipoDocumento(), nit, s.ciudad(), s.telefono(),
                s.nombre(), correo, s.clave(), s.terminosVersion()), direccion, dispositivo, null);
    }

    public ServicioAutenticacion.Ingreso registrarConGoogle(co.com.bspstore.sgip.api.dto.SolicitudRegistroGoogle s,
                                                            co.com.bspstore.sgip.logica.google.IdentidadGoogle identidad,
                                                            String direccion, String dispositivo) {
        throw new UnsupportedOperationException("sin implementar");
    }
}

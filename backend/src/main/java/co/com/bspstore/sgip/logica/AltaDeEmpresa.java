package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.SolicitudAltaEmpresa;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.datos.RolRepositorio;
import co.com.bspstore.sgip.datos.UsuarioRepositorio;
import co.com.bspstore.sgip.modelo.AccionPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.Rol;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.Usuario;
import co.com.bspstore.sgip.util.Hoy;
import co.com.bspstore.sgip.util.Seguridad;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Lo que es crear una empresa con su administrador, una sola vez para los dos
 * caminos que la crean: el alta que hace la plataforma ({@code ServicioPlataforma})
 * y el registro público de quien se da de alta solo.
 *
 * No abre transacción: se une a la de quien la llama
 * ({@link Propagation#MANDATORY}). Las escrituras van juntas o no va ninguna,
 * y quien decide dónde empieza y dónde termina esa unidad es quien llama, que
 * puede tener más pasos suyos dentro (la sesión, la aceptación de los
 * términos). Sin transacción abierta falla en alto en lugar de escribir a
 * medias.
 *
 * Los dos choques posibles (documento y correo) se comprueban antes de escribir
 * para poder decir cuál es. La clave única de la base sigue ahí debajo por si
 * dos altas simultáneas pasan la comprobación a la vez: una de las dos revienta
 * con un 1062 y la transacción se deshace entera.
 */
@Component
public class AltaDeEmpresa {

    private static final String ROL_ADMINISTRADOR = "ADMINISTRADOR";
    private static final Plan PLAN_POR_OMISION = Plan.EMPRENDE;

    private final RepositorioPlataforma plataforma;
    private final UsuarioRepositorio usuarios;
    private final RolRepositorio roles;
    private final Clock reloj;

    public AltaDeEmpresa(RepositorioPlataforma plataforma,
                         UsuarioRepositorio usuarios,
                         RolRepositorio roles,
                         Clock reloj) {
        this.plataforma = plataforma;
        this.usuarios = usuarios;
        this.roles = roles;
        this.reloj = reloj;
    }

    /** Quién responde por el alta en la bitácora y si el administrador debe cambiar su clave al entrar. */
    public sealed interface Origen {
        /** El super administrador da de alta: motivo «administrador inicial <correo>» y cambio de clave obligatorio. */
        record Plataforma(Integer responsableId) implements Origen {}

        /** La persona se registra sola: responde el administrador creado, motivo «registro propio», sin cambio de clave. */
        record RegistroPropio() implements Origen {}
    }

    /** Lo que quedó escrito: el identificador de la empresa y su administrador ya guardado (con su id). */
    public record Alta(Integer empresaId, Usuario administrador) {}

    /**
     * Las ocho escrituras —empresa, suscripción, configuración, medios
     * de pago, consumidor final, proveedor y categoría genéricos (V45), usuario y bitácora—
     * en la transacción de quien llama. A medias queda una empresa en la que nadie puede
     * entrar, o que no puede cobrar, y nadie de fuera puede crearle el primer
     * usuario, porque crear usuarios es cosa de su propio administrador
     * (RF-12). El estado irrecuperable no sería un dato perdido, sería
     * un comercio inservible que además ocupa su identificación
     * tributaria.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Alta crear(SolicitudAltaEmpresa solicitud, Origen origen) {
        // 1. Se normalizan los datos de entrada: el documento de la empresa y el correo del administrador.
        // NIT o CC más el número, sin puntos ni espacios y sin dígito de verificación (que nunca se
        // pide). Es la misma regla del cambio de identidad, para que las dos rutas no discrepen.
        TipoDocumentoEmpresa tipoDocumento = solicitud.tipoDocumento() == null
                ? TipoDocumentoEmpresa.NIT : solicitud.tipoDocumento();
        String nit = DocumentoEmpresa.normalizar(solicitud.nit());
        String correoAdmin = solicitud.administradorCorreo().trim().toLowerCase(Locale.ROOT);

        // 2. Se comprueban antes de escribir los dos choques posibles (documento y correo), para poder decir cuál es.
        if (plataforma.existeNit(nit)) {
            throw new NitRepetidoException(
                    "Ya existe una empresa con el número de documento " + nit + ".");
        }
        if (usuarios.existsByCorreo(correoAdmin)) {
            throw new CorreoRepetidoException(
                    "El correo " + correoAdmin + " ya pertenece a un usuario de la plataforma.");
        }

        // 3. La empresa.
        Integer empresaId = plataforma.insertarEmpresa(
                tipoDocumento,
                nit,
                texto(solicitud.razonSocial()),
                texto(solicitud.correoContacto()),
                texto(solicitud.telefono()),
                texto(solicitud.ciudad()));

        // 4. Su suscripción de prueba y su configuración.
        LocalDate hoy = Hoy.de(reloj);
        // Treinta días calendario contados desde mañana (RF-04 de la v4,
        // ADR-0031): el alta del 31 de enero vence el 2 de marzo. El número
        // sale del parámetro vigente hoy, y fin_prueba es el último día de
        // prueba, completo.
        plataforma.insertarSuscripcion(
                empresaId,
                solicitud.plan() == null ? PLAN_POR_OMISION : solicitud.plan(),
                hoy,
                VigenciaDePrueba.finDePrueba(hoy, plataforma.diasDePrueba(hoy)));

        plataforma.insertarConfiguracion(empresaId);

        // 5. Lo que se siembra para que la empresa pueda operar desde el primer día: medios de pago, cliente genérico,
        //    proveedor y categoría genéricos.
        // Los medios de pago son lo único que se siembra, porque sin ellos
        // no se puede registrar ninguna venta. Los márgenes NO: los decide
        // el comercio producto por producto. Los impuestos tampoco: son
        // opcionales, y una empresa sin reglas de IVA vende al precio
        // (ADR-0024). Sembrar «valores por omisión» aquí le impondría al
        // comercio un cobro que nadie le pidió.
        plataforma.sembrarMediosDePago(empresaId, ServicioMediosPago.MEDIOS_DEL_ALTA);

        // Y el cliente genérico: la primera venta del mostrador suele ser sin
        // datos del comprador y la venta exige un cliente (RF-66).
        plataforma.sembrarConsumidorFinal(empresaId,
                ServicioClientes.NOMBRE_CONSUMIDOR_FINAL,
                ServicioClientes.TIPO_CONSUMIDOR_FINAL,
                ServicioClientes.IDENTIFICACION_CONSUMIDOR_FINAL,
                texto(solicitud.ciudad()));

        // Y el proveedor y la categoría del producto que se crea dentro de la venta: las dos
        // columnas son obligatorias y la venta solo los busca, nunca los crea a mitad de una venta.
        plataforma.sembrarSinProveedorYSinCategoria(empresaId);

        // 6. El administrador inicial de la empresa, con la clave derivada (hash).
        Rol rolAdministrador = roles.findByNombre(ROL_ADMINISTRADOR)
                .orElseThrow(() -> new IllegalStateException(
                        "No existe el rol " + ROL_ADMINISTRADOR
                                + ". La semilla de la V7 no se aplicó."));
        String claveHash = Seguridad.derivar(solicitud.administradorClave());
        Usuario administrador = new Usuario(
                rolAdministrador,
                texto(solicitud.administradorNombre()),
                correoAdmin,
                claveHash);
        administrador.asignarEmpresa(empresaId);
        // Quien se registra sola acaba de elegir su clave: no tiene sentido pedirle cambiarla.
        // cambiarClave apaga la marca de cambio obligatorio, que es como nace todo usuario.
        if (origen instanceof Origen.RegistroPropio) {
            administrador.cambiarClave(claveHash);
        }
        usuarios.save(administrador);

        // 7. El alta queda en la bitácora de plataforma, en la misma transacción.
        // Si se registra sola, el responsable es el administrador que acaba de nacer (ya con su id).
        Integer responsable = switch (origen) {
            case Origen.Plataforma p -> p.responsableId();
            case Origen.RegistroPropio r -> administrador.getId();
        };
        String motivo = switch (origen) {
            case Origen.Plataforma p -> "administrador inicial " + correoAdmin;
            case Origen.RegistroPropio r -> "registro propio";
        };
        plataforma.registrar(responsable, empresaId, AccionPlataforma.EMPRESA_ALTA,
                "empresas", nit, null, EstadoEmpresa.PRUEBA.name(), motivo);

        return new Alta(empresaId, administrador);
    }

    /** Recorta y convierte el vacío en nulo, que es lo que la columna admite. */
    private static String texto(String valor) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }
}

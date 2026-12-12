package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.api.dto.SolicitudDatosEmpresa;
import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.EmpresaRepositorio;
import co.com.bspstore.sgip.modelo.Empresa;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que el administrador cambia de su propia empresa: los datos de contacto que salen en el recibo.
 *
 * La empresa sale del contexto de seguridad y nunca del cuerpo, de modo que no hay forma de pedir la de
 * otro comercio. Lo que NO está aquí es la identidad (NIT o CC, número y razón social): la cambia solo la
 * plataforma, con motivo y bitácora, en {@link ServicioPlataforma#cambiarIdentidad}. Que esta clase no
 * pueda tocarla no depende de la buena voluntad de quien la llame: la entidad {@link Empresa} no tiene cómo
 * escribirla.
 */
@Service
public class ServicioEmpresa {

    private final EmpresaRepositorio empresas;

    /** @param empresas repositorio de empresas (capa de datos) */
    public ServicioEmpresa(EmpresaRepositorio empresas) {
        this.empresas = empresas;
    }

    /** Los datos de la empresa de la sesión, los de «Mi empresa», para los documentos (el PDF de la cotización). */
    @Transactional(readOnly = true)
    public EmpresaResumen resumen() {
        // 1. La empresa es la de la sesión; si no se encuentra, es un 404.
        Integer id = ContextoEmpresa.empresaActual();
        return EmpresaResumen.de(empresas.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe.")));
    }

    /**
     * Sustituye los cinco datos de contacto de la empresa de la sesión y devuelve cómo quedó.
     * {@code flush} para que, si la base rechazara algo, el error salga aquí y no en el cierre de la
     * transacción.
     */
    @Transactional
    public EmpresaResumen actualizarDatos(SolicitudDatosEmpresa solicitud) {
        // 1. La empresa es la de la sesión, nunca una que venga en el cuerpo.
        Empresa empresa = empresas.findById(ContextoEmpresa.empresaActual())
                .orElseThrow(() -> new RecursoNoEncontradoException("La empresa no existe."));
        // 2. La entidad cambia solo los cinco datos de contacto (no tiene cómo tocar la identidad).
        empresa.actualizarContacto(solicitud.nombreComercial(), solicitud.direccion(), solicitud.ciudad(),
                solicitud.telefono(), solicitud.correoContacto());
        // 3. Se escribe ya, para que un rechazo de la base salga aquí, y se devuelve cómo quedó.
        empresas.flush();
        return EmpresaResumen.de(empresa);
    }
}

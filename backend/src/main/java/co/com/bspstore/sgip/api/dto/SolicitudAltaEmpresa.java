package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Lo que hace falta para dar de alta una empresa (RF-01).
 *
 * Lleva en el mismo cuerpo los datos del comercio y los de su
 * administrador inicial, y eso es deliberado: el requisito dice que «la
 * empresa queda creada con su administrador inicial», de modo que son
 * una sola operación. Partirlo en dos llamadas dejaría, al fallar la
 * segunda, una empresa sin nadie que pueda entrar en ella —y nadie que
 * pueda crear a ese alguien, porque crear usuarios es cosa de su propio
 * administrador (RF-12)—.
 *
 * El plan es opcional y es uno de los tres de {@link Plan}: nulo es EMPRENDE,
 * que es lo que la columna tiene por omisión, y un texto que no sea
 * EMPRENDE, CRECE o PRO ni llega al servicio: Jackson no lo convierte y es un
 * 400, en lugar de un 500 cuando el CHECK de la base lo rechace.
 * El valor tiene que escribirse exactamente así, en mayúsculas (EMPRENDE, CRECE o
 * PRO), o no escribirse: Jackson compara el nombre de la constante sin
 * normalizarlo, de modo que «crece» o «Pro» también son un 400.
 *
 * No hay campo de estado. El estado inicial no lo elige quien registra:
 * es PRUEBA por la RN-14, y aceptarlo desde fuera permitiría dar de alta
 * una empresa ya activa saltándose el periodo de prueba.
 */
public record SolicitudAltaEmpresa(

        /**
         * NIT o CC. Es opcional y, si falta, es NIT: así el formulario del alta que todavía no lo manda
         * sigue funcionando. Del número no se pide ni se valida dígito de verificación.
         */
        TipoDocumentoEmpresa tipoDocumento,

        /**
         * El número, con o sin puntos o espacios y SIN dígito de verificación: un guion es un 400. Se
         * normaliza (solo dígitos, de 5 a 15) antes de
         * comprobar que no esté repetido y de guardarlo.
         */
        @NotBlank(message = "La identificación tributaria es obligatoria")
        @Size(max = 40, message = "La identificación tributaria no puede pasar de 40 caracteres")
        String nit,

        @NotBlank(message = "La razón social es obligatoria")
        @Size(max = 160, message = "La razón social no puede pasar de 160 caracteres")
        String razonSocial,

        @Email(message = "El correo de contacto no tiene forma de correo")
        @Size(max = 120, message = "El correo de contacto no puede pasar de 120 caracteres")
        String correoContacto,

        @Size(max = 20, message = "El teléfono no puede pasar de 20 caracteres")
        String telefono,

        @Size(max = 80, message = "La ciudad no puede pasar de 80 caracteres")
        String ciudad,

        Plan plan,

        @NotBlank(message = "El nombre del administrador es obligatorio")
        @Size(max = 120, message = "El nombre del administrador no puede pasar de 120 caracteres")
        String administradorNombre,

        @NotBlank(message = "El correo del administrador es obligatorio")
        @Email(message = "El correo del administrador no tiene forma de correo")
        @Size(max = 120, message = "El correo del administrador no puede pasar de 120 caracteres")
        String administradorCorreo,

        /**
         * La contraseña con la que entrará la primera vez. El mínimo de
         * ocho caracteres es el que ya aplica el inicializador del
         * administrador de arranque; no se inventa otro aquí.
         *
         * El usuario nace con {@code cambio_clave_req} en cierto, de modo
         * que esta clave sirve para entrar una vez y hay que cambiarla.
         * Por eso no se devuelve en la respuesta: quien la escribió ya la
         * conoce, y repetirla en el cuerpo de un 201 la dejaría escrita
         * en cualquier registro de peticiones.
         */
        @NotBlank(message = "La contraseña del administrador es obligatoria")
        @Size(min = 8, max = 100, message = "La contraseña debe tener al menos 8 caracteres")
        String administradorClave
) {

    /** Un registro imprime todos sus campos; la contraseña no debe llegar a un log por accidente. */
    @Override
    public String toString() {
        return "SolicitudAltaEmpresa[***]";
    }
}

package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.util.Texto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * El registro de un negocio con una cuenta de Google ({@code POST /api/v1/auth/registro/google}): la credencial y los
 * mismos datos del comercio que {@link SolicitudRegistro}, con sus mismas reglas y recortes.
 *
 * No trae correo ni contraseña: el correo sale del token ya verificado y la contraseña es una aleatoria que nadie
 * conoce. Quien quiera tener contraseña usa «¿Olvidaste tu contraseña?».
 */
public record SolicitudRegistroGoogle(

        @NotBlank(message = "Falta la credencial de Google")
        @Size(max = 4096, message = "La credencial de Google no puede pasar de 4096 caracteres")
        String credencial,

        @NotBlank(message = "El nombre del negocio es obligatorio")
        @Size(max = 160, message = "El nombre del negocio no puede pasar de 160 caracteres")
        String razonSocial,

        @NotNull(message = "El tipo de documento es obligatorio")
        TipoDocumentoEmpresa tipoDocumento,

        @NotBlank(message = "El número de documento es obligatorio")
        @Size(max = 40, message = "El número de documento no puede pasar de 40 caracteres")
        String nit,

        @Size(max = 80, message = "La ciudad no puede pasar de 80 caracteres")
        String ciudad,

        @Size(max = 20, message = "El teléfono no puede pasar de 20 caracteres")
        String telefono,

        @NotBlank(message = "Tu nombre es obligatorio")
        @Size(max = 120, message = "Tu nombre no puede pasar de 120 caracteres")
        String nombre,

        @NotBlank(message = "Debes aceptar los términos")
        String terminosVersion
) {

    public SolicitudRegistroGoogle {
        razonSocial = recortar(razonSocial);
        nit = recortar(nit);
        ciudad = Texto.oNulo(ciudad);
        telefono = Texto.oNulo(telefono);
        nombre = recortar(nombre);
        terminosVersion = recortar(terminosVersion);
    }

    private static String recortar(String texto) {
        return texto == null ? null : texto.strip();
    }

    /** La credencial abre una sesión durante su hora de vida: no debe llegar a un log por accidente. */
    @Override
    public String toString() {
        return "SolicitudRegistroGoogle[***]";
    }
}

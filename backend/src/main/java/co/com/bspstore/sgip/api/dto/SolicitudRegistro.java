package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.util.Texto;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Lo que escribe quien registra su propio negocio ({@code POST /api/v1/auth/registro}): los datos del comercio, los
 * de su cuenta y la versión de los términos que aceptó.
 *
 * No hay campos de plan, estado, rol ni fechas: si llegan se ignoran, porque quien se registra no elige con qué nace
 * su empresa. Los textos se recortan antes de validar, como en {@link SolicitudIdentidad}, de modo que un espacio
 * de más al pegar el correo no lo rechaza y unos espacios no cuentan como un nombre. La contraseña no se toca.
 */
public record SolicitudRegistro(

        @NotBlank(message = "El nombre del negocio es obligatorio")
        @Size(max = 160, message = "El nombre del negocio no puede pasar de 160 caracteres")
        String razonSocial,

        @NotNull(message = "El tipo de documento es obligatorio")
        TipoDocumentoEmpresa tipoDocumento,

        /** Con o sin puntos y sin dígito de verificación: el formato lo decide {@code DocumentoEmpresa}. */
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

        /**
         * Dos reglas en una sola anotación, para que un correo malo dé un solo mensaje. {@code @Email} es la misma
         * del ingreso: sin ella, alguien podría registrarse con un correo ({@code ana..b@tienda.co}) con el que
         * después no lo dejaría entrar. La expresión es la del {@code CHECK ck_usuarios_correo}, un poco más
         * estricta: exige un dominio completo, de modo que {@code juan@gmail} es un 400 y no un error de la base, y
         * no admite espacios duros ni caracteres invisibles, con los que nadie podría volver a escribirlo al entrar.
         * El vacío lo deja pasar a propósito: de ese ya avisa {@code @NotBlank}.
         */
        @NotBlank(message = "El correo es obligatorio")
        @Email(regexp = CORREO_CON_DOMINIO, message = "Escribe un correo completo, como nombre@dominio.com")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String correo,

        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 100, message = "La contraseña debe tener entre 8 y 100 caracteres")
        String clave,

        @NotBlank(message = "Debes aceptar los términos")
        String terminosVersion
) {

    /**
     * Lo que no puede ir en ninguna parte del correo. Los códigos del final son letras y marcas que Unicode no cuenta
     * como invisibles, pero que no se ven: rellenos coreanos, el unidor de grafemas y los selectores de variación.
     */
    private static final String NO_VA_EN_UN_CORREO = "\\s@\\p{Cntrl}\\p{Z}\\p{C}"
            + "\\u034F\\u115F\\u1160\\u3164\\uFFA0\\uFE00-\\uFE0F";

    /** Pública para que la verificación de Google aplique la misma regla al correo que llega en el token. */
    public static final String CORREO_CON_DOMINIO = "(?:[^" + NO_VA_EN_UN_CORREO + "]+@[^" + NO_VA_EN_UN_CORREO
            + "]+\\.[^." + NO_VA_EN_UN_CORREO + "]{2,})?";

    public SolicitudRegistro {
        razonSocial = recortar(razonSocial);
        nit = recortar(nit);
        // Los dos opcionales: en blanco es lo mismo que no haberlos escrito.
        ciudad = Texto.oNulo(ciudad);
        telefono = Texto.oNulo(telefono);
        nombre = recortar(nombre);
        correo = recortar(correo);
        terminosVersion = recortar(terminosVersion);
    }

    private static String recortar(String texto) {
        return texto == null ? null : texto.strip();
    }

    /** Un registro imprime todos sus campos; la contraseña no debe llegar a un log por accidente. */
    @Override
    public String toString() {
        return "SolicitudRegistro[***]";
    }
}

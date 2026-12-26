package co.com.bspstore.sgip.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * La entrada con Google ({@code POST /api/v1/auth/google/ingreso}): solo la credencial, el ID token que entregó el
 * botón de Google. El tope de largo evita decodificar lo que ningún token de Google alcanza.
 */
public record SolicitudIngresoGoogle(

        @NotBlank(message = "Falta la credencial de Google")
        @Size(max = 4096, message = "La credencial de Google no puede pasar de 4096 caracteres")
        String credencial
) {

    /** La credencial abre una sesión durante su hora de vida: no debe llegar a un log por accidente. */
    @Override
    public String toString() {
        return "SolicitudIngresoGoogle[***]";
    }
}

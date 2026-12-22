package co.com.bspstore.sgip.api.dto;

import co.com.bspstore.sgip.modelo.Plan;
import jakarta.validation.constraints.Size;

/**
 * La activación de una empresa ({@code POST /api/v1/plataforma/empresas/{id}/activar}, RF-02). Los dos datos son
 * opcionales, y el cuerpo entero también: sin {@code plan}, la empresa queda con el que tiene guardado.
 *
 * El plan va aquí y no en una llamada aparte para que quien activa confirme el plan que está viendo, en una sola
 * operación. El estado al que se va no viene en el cuerpo: lo dice la ruta.
 */
public record SolicitudActivacion(

        @Size(max = 200, message = "El motivo no puede pasar de 200 caracteres")
        String motivo,

        Plan plan
) {}

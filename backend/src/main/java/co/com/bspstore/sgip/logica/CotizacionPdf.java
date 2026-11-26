package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import org.springframework.stereotype.Component;

/** Pendiente: el PDF carta de la cotización (RF-39). */
@Component
public class CotizacionPdf {

    public byte[] generar(CotizacionDetalle cotizacion, EmpresaResumen empresa) {
        return new byte[0];
    }
}

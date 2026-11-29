package co.com.bspstore.sgip.logica;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * El número de la cotización se escribe con cifras latinas sea cual sea el idioma de la máquina: con un idioma por
 * defecto que tenga otros dígitos, {@code %08d} sin {@code Locale.ROOT} escribiría «COT-٠٠٠٠٠٠١٢».
 */
class NumeroDeCotizacionTest {

    @Test
    void elNumeroSeFormateaConCifrasLatinasConCualquierIdiomaPorDefecto() {
        Locale anterior = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"));

            assertEquals("COT-00000012", ServicioCotizaciones.numero(12));
            assertEquals("COT-00000012", ServicioCotizaciones.normalizarNumero("12").orElseThrow());
        } finally {
            Locale.setDefault(anterior);
        }
    }
}

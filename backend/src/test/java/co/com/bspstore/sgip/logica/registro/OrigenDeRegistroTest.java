package co.com.bspstore.sgip.logica.registro;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A quién se le cuentan los intentos de registro: la dirección IPv4, o el bloque /64 de una IPv6. */
class OrigenDeRegistroTest {

    @Test
    void unaIpv4QuedaIgual() {
        assertEquals("203.0.113.7", OrigenDeRegistro.de("203.0.113.7"));
    }

    @Test
    void dosDireccionesDelMismoBloque64SonElMismoOrigen() {
        String una = OrigenDeRegistro.de("2001:db8:1:2:aaaa::1");

        assertEquals("2001:db8:1:2::/64", una);
        assertEquals(una, OrigenDeRegistro.de("2001:db8:1:2:bbbb::9"));
        // La misma dirección escrita entera, con ceros y en mayúsculas.
        assertEquals(una, OrigenDeRegistro.de("2001:0DB8:0001:0002:0000:0000:0000:0001"));
    }

    @Test
    void otroBloque64EsOtroOrigen() {
        assertNotEquals(OrigenDeRegistro.de("2001:db8:1:2:aaaa::1"), OrigenDeRegistro.de("2001:db8:1:3::1"));
    }

    @Test
    void unaIpv4EscritaComoIpv6EsLaMismaIpv4() {
        assertEquals("203.0.113.7", OrigenDeRegistro.de("::ffff:203.0.113.7"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void sinDireccionEsDesconocido(String direccion) {
        assertEquals("(desconocido)", OrigenDeRegistro.de(direccion));
    }

    @Test
    void unaZonaNoFallaNiCambiaElOrigen() {
        assertEquals(OrigenDeRegistro.de("fe80::1"),
                assertDoesNotThrow(() -> OrigenDeRegistro.de("fe80::1%eth0")));
    }

    @Test
    void loQueNoEsUnaDireccionSeConservaRecortadoALaColumna() {
        String raro = "no:es:una:direccion:" + "x".repeat(100);

        String origen = assertDoesNotThrow(() -> OrigenDeRegistro.de(raro));

        assertEquals(60, origen.length());
        assertTrue(raro.startsWith(origen));
    }
}

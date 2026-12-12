package co.com.bspstore.sgip.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Los atributos de la cookie de sesión son parte de la defensa: se fijan aquí y no se repiten a mano. */
class CookieDeSesionTest {

    @Test
    void laCookieDeEmisionEsHttpOnlySameSiteStrictConRutaApiYSinCaducidadPropia() {
        ResponseCookie cookie = CookieDeSesion.emitir("token-1", false);

        assertEquals("sgip_sesion", cookie.getName());
        assertEquals("token-1", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertFalse(cookie.isSecure());
        assertEquals("Strict", cookie.getSameSite());
        assertEquals("/api", cookie.getPath());
        // Sin Max-Age: es una cookie de sesión del navegador; la caducidad real es la de la tabla.
        assertTrue(cookie.getMaxAge().isNegative());
    }

    @Test
    void conLaPropiedadSeguraAmbasCookiesLlevanSecure() {
        assertTrue(CookieDeSesion.emitir("token-1", true).isSecure());
        assertTrue(CookieDeSesion.borrar(true).isSecure());
    }

    @Test
    void laCookieDeBorradoVaciaElValorConMaxAgeCeroYLosMismosAtributos() {
        ResponseCookie cookie = CookieDeSesion.borrar(false);

        assertEquals("sgip_sesion", cookie.getName());
        assertEquals("", cookie.getValue());
        assertEquals(0, cookie.getMaxAge().getSeconds());
        assertTrue(cookie.isHttpOnly());
        assertEquals("Strict", cookie.getSameSite());
        assertEquals("/api", cookie.getPath());
    }
}

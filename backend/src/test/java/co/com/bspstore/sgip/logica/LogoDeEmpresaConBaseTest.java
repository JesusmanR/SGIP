package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El aislamiento del logo entre empresas, contra el esquema real (RF-64, antiobjetivo A2): con la sesión de una
 * empresa, {@link LogoDeEmpresa#deLaEmpresaActual()} devuelve el logo de esa empresa y nunca el de la otra. Se
 * prueba aquí, donde se decide, y no montando ventas por HTTP.
 *
 * Cada empresa tiene un PNG de color sólido distinto (rojo la A, azul la B), guardado en una carpeta temporal que se
 * usa como raíz de archivos: nunca la carpeta {@code archivos} del directorio de trabajo.
 */
@Tag("conBase")
@SpringBootTest
class LogoDeEmpresaConBaseTest {

    private static final int ROJO = Color.RED.getRGB() & 0xFFFFFF;
    private static final int AZUL = Color.BLUE.getRGB() & 0xFFFFFF;

    @TempDir
    static Path raizDeArchivos;

    @DynamicPropertySource
    static void raiz(DynamicPropertyRegistry registro) {
        registro.add("sgip.archivos.raiz", () -> raizDeArchivos.toString());
    }

    @Autowired JdbcClient jdbc;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired AlmacenArchivos almacen;
    @Autowired LogoDeEmpresa logo;

    private String marca;
    private String nitA;
    private String nitB;
    private Integer empresaA;
    private Integer empresaB;

    @BeforeEach
    void crearDosEmpresasConLogoDistinto() throws IOException {
        marca = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toLowerCase();
        nitA = numeroAlAzar();
        nitB = numeroAlAzar();
        empresaA = plataforma.insertarEmpresa(nitA, "Logo A " + marca, "a@ejemplo.co", "3000000001", "Cúcuta");
        empresaB = plataforma.insertarEmpresa(nitB, "Logo B " + marca, "b@ejemplo.co", "3000000002", "Pamplona");
        plataforma.cambiarEstado(empresaA, EstadoEmpresa.ACTIVA);
        plataforma.cambiarEstado(empresaB, EstadoEmpresa.ACTIVA);
        asignarLogo(empresaA, Color.RED);
        asignarLogo(empresaB, Color.BLUE);
    }

    @AfterEach
    void borrarLoQueCreo() {
        SecurityContextHolder.clearContext();
        for (Integer empresa : List.of(empresaA, empresaB)) {
            for (String tabla : List.of("auditoria_plataforma", "clientes", "medios_pago", "proveedores",
                    "categorias", "empresa_config", "suscripciones", "usuarios", "empresas")) {
                jdbc.sql("DELETE FROM " + tabla + " WHERE empresa_id = :empresa")
                        .param("empresa", empresa).update();
            }
        }
    }

    private static String numeroAlAzar() {
        return String.valueOf(ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 9_999_999_999_999L));
    }

    /** Guarda un PNG de un solo color como logo de la empresa, por la misma vía que usa el servidor. */
    private void asignarLogo(Integer empresa, Color color) throws IOException {
        BufferedImage imagen = new BufferedImage(60, 30, BufferedImage.TYPE_INT_RGB);
        var g = imagen.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 60, 30);
        g.dispose();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(imagen, "png", png);
        String ruta = almacen.guardar(png.toByteArray(), empresa, "logo");
        jdbc.sql("UPDATE empresas SET logo_ruta = :ruta WHERE empresa_id = :empresa")
                .param("ruta", ruta).param("empresa", empresa).update();
    }

    private void conLaSesionDe(Integer empresa) {
        var usuario = new UsuarioAutenticado(1, "u" + empresa + "@ejemplo.co", "ADMINISTRADOR", empresa);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                usuario, null, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))));
    }

    private int colorDelCentro(Optional<BufferedImage> imagen) {
        BufferedImage i = imagen.orElseThrow(() -> new AssertionError("la empresa debía tener logo"));
        return i.getRGB(i.getWidth() / 2, i.getHeight() / 2) & 0xFFFFFF;
    }

    @Test
    void conLaSesionDeLaEmpresaADevuelveSuLogoRojo() {
        conLaSesionDe(empresaA);

        assertEquals(ROJO, colorDelCentro(logo.deLaEmpresaActual()));
    }

    @Test
    void conLaSesionDeLaEmpresaBDevuelveSuLogoAzul() {
        conLaSesionDe(empresaB);

        assertEquals(AZUL, colorDelCentro(logo.deLaEmpresaActual()));
    }

    @Test
    void cambiarDeSesionNoArrastraElLogoDeLaOtraEmpresa() {
        conLaSesionDe(empresaA);
        int primero = colorDelCentro(logo.deLaEmpresaActual());
        conLaSesionDe(empresaB);
        int segundo = colorDelCentro(logo.deLaEmpresaActual());

        assertEquals(ROJO, primero);
        assertEquals(AZUL, segundo);
    }

    @Test
    void unaEmpresaSinLogoNoRecibeElDeOtra() {
        jdbc.sql("UPDATE empresas SET logo_ruta = NULL WHERE empresa_id = :empresa")
                .param("empresa", empresaB).update();
        conLaSesionDe(empresaB);

        assertTrue(logo.deLaEmpresaActual().isEmpty());
    }
}

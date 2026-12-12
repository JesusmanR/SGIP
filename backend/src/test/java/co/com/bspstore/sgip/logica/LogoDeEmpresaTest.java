package co.com.bspstore.sgip.logica;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.EmpresaRepositorio;
import co.com.bspstore.sgip.modelo.Empresa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LogoDeEmpresaTest {

    private static final int DOS_MB = 2 * 1024 * 1024;

    @TempDir Path raiz;

    private AlmacenArchivos almacen;
    private LogoDeEmpresa logo;
    private ListAppender<ILoggingEvent> avisos;
    private Logger registro;

    @BeforeEach
    void preparar() {
        almacen = new AlmacenArchivos(raiz.toString());
        logo = new LogoDeEmpresa(almacen, mock(EmpresaRepositorio.class));
        registro = (Logger) LoggerFactory.getLogger(LogoDeEmpresa.class);
        avisos = new ListAppender<>();
        avisos.start();
        registro.addAppender(avisos);
    }

    @AfterEach
    void limpiar() {
        registro.detachAppender(avisos);
        SecurityContextHolder.clearContext();
    }

    private static byte[] imagen(int ancho, int alto, int tipo, String formato) throws IOException {
        BufferedImage i = new BufferedImage(ancho, alto, tipo);
        var g = i.createGraphics();
        g.setColor(java.awt.Color.RED);
        g.fillRect(0, 0, ancho, alto);
        g.dispose();
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(i, formato, salida);
        return salida.toByteArray();
    }

    private String guardar(String nombre, byte[] contenido) throws IOException {
        String ruta = "empresa-7/logo/" + nombre;
        Path destino = raiz.resolve(ruta);
        Files.createDirectories(destino.getParent());
        Files.write(destino, contenido);
        return ruta;
    }

    @Test
    void sinRutaNoHayLogo() {
        assertTrue(logo.de(7, null).isEmpty());
        assertTrue(avisos.list.isEmpty(), "no tener logo no es un fallo que avisar");
    }

    @Test
    void unArchivoAusenteNoHayLogo() {
        assertTrue(logo.de(7, "empresa-7/logo/no-existe.png").isEmpty());
    }

    @Test
    void unPngTruncadoNoHayLogo() throws IOException {
        byte[] completo = imagen(100, 100, BufferedImage.TYPE_INT_RGB, "png");
        String ruta = guardar("roto.png", Arrays.copyOf(completo, completo.length / 2));

        assertTrue(logo.de(7, ruta).isEmpty());
    }

    @Test
    void unArchivoDeMasDeDosMegasNoHayLogoAunqueSeaUnaImagenValida() throws IOException {
        // Un PNG válido con relleno tras su fin: si se decodificara, se aceptaría; solo el tope lo rechaza.
        byte[] valido = imagen(50, 50, BufferedImage.TYPE_INT_RGB, "png");
        String ruta = guardar("grande.png", Arrays.copyOf(valido, DOS_MB + 1));

        assertTrue(logo.de(7, ruta).isEmpty());
    }

    @Test
    void unArchivoDeExactamenteDosMegasSeAcepta() throws IOException {
        byte[] valido = imagen(50, 50, BufferedImage.TYPE_INT_RGB, "png");
        String ruta = guardar("justo.png", Arrays.copyOf(valido, DOS_MB));

        assertTrue(logo.de(7, ruta).isPresent());
    }

    @Test
    void unaImagenDeMasDeDosMilPixelesPorLadoNoHayLogo() throws IOException {
        String ruta = guardar("ancho.png", imagen(3000, 100, BufferedImage.TYPE_INT_RGB, "png"));

        assertTrue(logo.de(7, ruta).isEmpty());
    }

    @Test
    void unaImagenDeExactamenteDosMilPixelesSeAcepta() throws IOException {
        String ruta = guardar("limite.png", imagen(2000, 100, BufferedImage.TYPE_INT_RGB, "png"));

        assertTrue(logo.de(7, ruta).isPresent());
    }

    @Test
    void unJpegAntiguoSeAcepta() throws IOException {
        String ruta = guardar("viejo.jpg", imagen(120, 60, BufferedImage.TYPE_INT_RGB, "jpeg"));

        Optional<BufferedImage> resultado = logo.de(7, ruta);

        assertTrue(resultado.isPresent());
        assertEquals(BufferedImage.TYPE_INT_RGB, resultado.get().getType());
        assertEquals(120, resultado.get().getWidth());
        assertEquals(60, resultado.get().getHeight());
    }

    @Test
    void unPngConTransparenciaSaleSinAlfaYLoTransparenteQuedaBlanco() throws IOException {
        BufferedImage origen = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        origen.setRGB(0, 0, 0xFF0000FF);   // un píxel azul opaco
        // el resto queda transparente (alfa 0)
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(origen, "png", salida);
        String ruta = guardar("alfa.png", salida.toByteArray());

        BufferedImage resultado = logo.de(7, ruta).orElseThrow();

        assertEquals(BufferedImage.TYPE_INT_RGB, resultado.getType());
        assertEquals(0xFFFFFF, resultado.getRGB(5, 5) & 0xFFFFFF);
        assertEquals(0x0000FF, resultado.getRGB(0, 0) & 0xFFFFFF);
    }

    @Test
    void elAvisoNombraLaEmpresaPeroNuncaLaRuta() throws IOException {
        byte[] completo = imagen(100, 100, BufferedImage.TYPE_INT_RGB, "png");
        String ruta = guardar("secreto-abc.png", Arrays.copyOf(completo, completo.length / 2));

        logo.de(7, ruta);
        logo.de(7, "empresa-7/logo/secreto-ausente.png");

        assertEquals(2, avisos.list.size());
        for (ILoggingEvent aviso : avisos.list) {
            assertEquals(Level.WARN, aviso.getLevel());
            String mensaje = aviso.getFormattedMessage();
            assertTrue(mensaje.contains("empresa 7"), mensaje);
            assertFalse(mensaje.contains("secreto"), mensaje);
            assertFalse(mensaje.contains("empresa-7"), mensaje);
            // La traza arrastraría el mensaje de la excepción, que trae la ruta.
            assertNull(aviso.getThrowableProxy());
        }
    }

    @Test
    void deLaEmpresaActualLeeElLogoDeLaEmpresaDeLaSesion() throws IOException {
        String ruta = guardar("actual.png", imagen(30, 30, BufferedImage.TYPE_INT_RGB, "png"));
        Empresa empresa = mock(Empresa.class);
        when(empresa.getLogoRuta()).thenReturn(ruta);
        EmpresaRepositorio empresas = mock(EmpresaRepositorio.class);
        when(empresas.findById(7)).thenReturn(Optional.of(empresa));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(1, "ana@tienda.co", "ADMINISTRADOR", 7), null, List.of()));

        assertTrue(new LogoDeEmpresa(almacen, empresas).deLaEmpresaActual().isPresent());
    }

    @Test
    void deLaEmpresaActualDeUnaEmpresaQueNoExisteNoHayLogoYSeAvisaConSuIdentificador() {
        EmpresaRepositorio empresas = mock(EmpresaRepositorio.class);
        when(empresas.findById(7)).thenReturn(Optional.empty());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(1, "ana@tienda.co", "ADMINISTRADOR", 7), null, List.of()));

        assertTrue(new LogoDeEmpresa(almacen, empresas).deLaEmpresaActual().isEmpty());

        assertEquals(1, avisos.list.size());
        assertEquals(Level.WARN, avisos.list.get(0).getLevel());
        assertTrue(avisos.list.get(0).getFormattedMessage().contains("empresa 7"));
    }

    @Test
    void deLaEmpresaActualSinLogoNoHayLogo() {
        Empresa empresa = mock(Empresa.class);
        EmpresaRepositorio empresas = mock(EmpresaRepositorio.class);
        when(empresas.findById(7)).thenReturn(Optional.of(empresa));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(1, "ana@tienda.co", "ADMINISTRADOR", 7), null, List.of()));

        assertTrue(new LogoDeEmpresa(almacen, empresas).deLaEmpresaActual().isEmpty());
    }
}

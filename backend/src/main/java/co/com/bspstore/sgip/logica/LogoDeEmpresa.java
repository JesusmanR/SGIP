package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.config.ContextoEmpresa;
import co.com.bspstore.sgip.datos.EmpresaRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;

/**
 * El logo de una empresa listo para dibujarlo en un PDF.
 *
 * {@link #de} nunca lanza: un logo que falta, está dañado o es desmesurado deja el documento sin logo, no sin
 * documento (una venta no puede quedar sin recibo por una imagen). Por eso los topes de tamaño y el aviso al
 * registro. {@link #deLaEmpresaActual} solo lanza cuando no hay una sesión de empresa (sin usuario, o de la
 * plataforma): es la precondición de los controladores que lo llaman, que ya exigen un usuario de empresa.
 */
@Component
public class LogoDeEmpresa {

    private static final Logger LOG = LoggerFactory.getLogger(LogoDeEmpresa.class);

    /** Los logos nuevos salen de 400 px y pesan unos KB; esto solo frena un archivo ajeno a esa normalización. */
    private static final long BYTES_MAXIMOS = 2L * 1024 * 1024;
    private static final int LADO_MAXIMO_PX = 2000;

    private final AlmacenArchivos almacen;
    private final EmpresaRepositorio empresas;

    public LogoDeEmpresa(AlmacenArchivos almacen, EmpresaRepositorio empresas) {
        this.almacen = almacen;
        this.empresas = empresas;
    }

    /**
     * El logo de la empresa de la sesión, o vacío si no tiene o no se puede usar. No es transaccional a propósito:
     * {@code findById} abre y cierra la suya, y la lectura del disco y la decodificación no deben tener una conexión
     * de la base ocupada.
     */
    public Optional<BufferedImage> deLaEmpresaActual() {
        Integer empresaId = ContextoEmpresa.empresaActual();
        return empresas.findById(empresaId)
                .map(empresa -> de(empresaId, empresa.getLogoRuta()))
                .orElseGet(() -> noUtilizable(empresaId, "EmpresaInexistente"));
    }

    /**
     * El logo guardado en {@code logoRuta}, aplanado sobre blanco (RGB, sin alfa), o vacío.
     * {@code empresaId} solo sirve para el aviso del registro.
     */
    public Optional<BufferedImage> de(Integer empresaId, String logoRuta) {
        if (logoRuta == null) {
            return Optional.empty();
        }
        try {
            byte[] bytes = almacen.leer(logoRuta);
            if (bytes.length > BYTES_MAXIMOS) {
                return noUtilizable(empresaId, "ArchivoDemasiadoGrande");
            }
            return decodificar(empresaId, bytes);
        } catch (IOException | RuntimeException e) {
            // Solo la clase: el mensaje de estas excepciones trae la ruta del archivo.
            return noUtilizable(empresaId, e.getClass().getSimpleName());
        }
    }

    private Optional<BufferedImage> decodificar(Integer empresaId, byte[] bytes) throws IOException {
        // MemoryCache y no ImageIO.createImageInputStream: este último puede escribir un archivo temporal.
        try (ImageInputStream flujo = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(flujo);
            if (!lectores.hasNext()) {
                return noUtilizable(empresaId, "FormatoDesconocido");
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(flujo);
                // Las dimensiones se miran antes de decodificar: un PNG de 3000 px comprime a casi nada.
                if (lector.getWidth(0) > LADO_MAXIMO_PX || lector.getHeight(0) > LADO_MAXIMO_PX) {
                    return noUtilizable(empresaId, "ImagenDemasiadoGrande");
                }
                return Optional.of(aplanar(lector.read(0)));
            } finally {
                lector.dispose();
            }
        }
    }

    /** Dibuja la imagen sobre blanco: una impresora o un visor pintaría de negro lo transparente. */
    private static BufferedImage aplanar(BufferedImage origen) {
        BufferedImage plana = new BufferedImage(
                origen.getWidth(), origen.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = plana.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, plana.getWidth(), plana.getHeight());
            g.drawImage(origen, 0, 0, null);
        } finally {
            g.dispose();
        }
        return plana;
    }

    private static Optional<BufferedImage> noUtilizable(Integer empresaId, String motivo) {
        LOG.warn("Logo de la empresa {} no utilizable ({})", empresaId, motivo);
        return Optional.empty();
    }
}

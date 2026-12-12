package co.com.bspstore.sgip.logica;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Optional;

/**
 * Incrusta el logo en un documento PDF una sola vez, sin pérdida. Si la imagen no se puede incrustar, el documento sale
 * sin logo y no con un error: un recibo o una cotización no pueden quedar sin imprimir por una imagen (RF-64, A1).
 */
final class LogoEnPdf {

    private static final Logger LOG = LoggerFactory.getLogger(LogoEnPdf.class);

    private LogoEnPdf() {}

    /** La imagen lista para dibujar en {@code documento}, o {@code null} si no hay logo o no se pudo incrustar. */
    static PDImageXObject incrustar(PDDocument documento, Optional<BufferedImage> logo) {
        if (logo.isEmpty()) {
            return null;
        }
        try {
            return LosslessFactory.createFromImage(documento, logo.get());
        } catch (IOException | RuntimeException e) {
            // Solo la clase: el mensaje de la excepción no aporta nada que el operador necesite y podría traer datos.
            LOG.warn("Logo no incrustable en el PDF ({})", e.getClass().getSimpleName());
            return null;
        }
    }
}

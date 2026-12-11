package co.com.bspstore.sgip.logica;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.pdfbox.util.Matrix;

import java.awt.Color;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Lo que las pruebas de los PDF con logo necesitan mirar: cuántas imágenes tiene cada página, dónde quedó dibujada
 * la imagen y en qué altura se escribió un texto. Las alturas se miden desde el borde superior de la página.
 */
final class ImagenesEnPdf {

    private ImagenesEnPdf() {}

    /** Dónde quedó una imagen: esquina izquierda, borde superior y borde inferior (desde arriba), ancho y alto, en puntos. */
    record Colocacion(float x, float arriba, float abajo, float ancho, float alto) {}

    /** Un logo de prueba de {@code ancho} x {@code alto} px, con dos colores para que no sea una imagen vacía. */
    static BufferedImage logo(int ancho, int alto) {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        var g = imagen.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, ancho, alto);
        g.setColor(Color.BLUE);
        g.fillRect(ancho / 4, alto / 4, ancho / 2, alto / 2);
        g.dispose();
        return imagen;
    }

    /** Cuántas imágenes dibuja la página directamente (sus XObject de tipo imagen). */
    static int imagenes(PDPage pagina) throws IOException {
        int cuantas = 0;
        for (COSName nombre : pagina.getResources().getXObjectNames()) {
            if (pagina.getResources().isImageXObject(nombre)) {
                cuantas++;
            }
        }
        return cuantas;
    }

    /** Las imágenes de cada página, en orden. */
    static List<Integer> imagenesPorPagina(PDDocument documento) throws IOException {
        List<Integer> cuantas = new ArrayList<>();
        for (PDPage pagina : documento.getPages()) {
            cuantas.add(imagenes(pagina));
        }
        return cuantas;
    }

    /** Dónde se dibujó la única imagen de la página. */
    static Colocacion colocacionDelLogo(PDPage pagina) throws IOException {
        List<Colocacion> halladas = new ArrayList<>();
        float alto = pagina.getMediaBox().getHeight();
        new PDFGraphicsStreamEngine(pagina) {
            @Override public void drawImage(PDImage imagen) {
                Matrix m = getGraphicsState().getCurrentTransformationMatrix();
                float arriba = alto - m.getTranslateY() - m.getScalingFactorY();
                halladas.add(new Colocacion(m.getTranslateX(), arriba, arriba + m.getScalingFactorY(),
                        m.getScalingFactorX(), m.getScalingFactorY()));
            }
            @Override public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {}
            @Override public void clip(int regla) {}
            @Override public void moveTo(float x, float y) {}
            @Override public void lineTo(float x, float y) {}
            @Override public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {}
            @Override public Point2D getCurrentPoint() { return new Point2D.Float(); }
            @Override public void closePath() {}
            @Override public void endPath() {}
            @Override public void strokePath() {}
            @Override public void fillPath(int regla) {}
            @Override public void fillAndStrokePath(int regla) {}
            @Override public void shadingFill(COSName sombreado) {}
        }.processPage(pagina);
        if (halladas.size() != 1) {
            throw new AssertionError("la página debía dibujar una imagen y dibuja " + halladas.size());
        }
        return halladas.get(0);
    }

    /** La altura de la línea de base de la primera palabra que contiene {@code fragmento} (PDFBox entrega el texto palabra por palabra). */
    static float alturaDelTexto(PDDocument documento, int pagina, String fragmento) throws IOException {
        float[] hallada = {-1f};
        PDFTextStripper lector = new PDFTextStripper() {
            @Override
            protected void writeString(String texto, List<TextPosition> posiciones) throws IOException {
                if (hallada[0] < 0 && texto.contains(fragmento)) {
                    hallada[0] = posiciones.get(0).getYDirAdj();
                }
                super.writeString(texto, posiciones);
            }
        };
        lector.setStartPage(pagina);
        lector.setEndPage(pagina);
        lector.getText(documento);
        if (hallada[0] < 0) {
            throw new AssertionError("no hay «" + fragmento + "» en la página " + pagina);
        }
        return hallada[0];
    }
}

package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.Recibo;
import co.com.bspstore.sgip.api.dto.Recibo.LineaDeRecibo;
import co.com.bspstore.sgip.api.dto.Recibo.PagoDeRecibo;
import co.com.bspstore.sgip.modelo.TipoMedio;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.springframework.stereotype.Component;

import static co.com.bspstore.sgip.logica.CajaDeLogo.mm;
import static co.com.bspstore.sgip.logica.TextoDePdf.ancho;
import static co.com.bspstore.sgip.logica.TextoDePdf.cargarFuente;
import static co.com.bspstore.sgip.logica.TextoDePdf.limpiar;
import static co.com.bspstore.sgip.logica.TextoDePdf.pesos;
import static co.com.bspstore.sgip.logica.TextoDePdf.renglones;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * El recibo en PDF (RF-70, ADR-0035): páginas de 80 mm de ancho, como la tirilla de la impresora, con el alto que
 * pide el contenido. Casi siempre es una sola página; una venta tan larga que pasaría el máximo de una página PDF
 * ({@value #ALTO_MAXIMO} pt) sigue en otra del mismo ancho. Es la única clase que conoce PDFBox.
 *
 * La plantilla es sobria y está toda aquí, en {@link #componer}: el usuario diseñará el recibo después y basta
 * con cambiar ese método (el orden, los rótulos) o las constantes de tamaño. El resto, el ajuste de líneas, el
 * alto y el dibujo, no depende de qué se escribe.
 *
 * Se compone en dos pasadas: primero se colocan los textos en una {@link Hoja}, que va sumando el alto, y luego
 * se crean las páginas con ese alto y se dibuja.
 *
 * <h2>La fuente</h2>
 *
 * Liberation Sans Regular, que el propio jar de PDFBox trae ({@value TextoDePdf#FUENTE}), incrustada en cada documento y
 * subconjunta: no se descarga nada, no se instala nada y no se usa el mapeador de fuentes de PDFBox, que recorre las
 * fuentes del sistema y escribe una caché en la carpeta personal. Por eso esta clase no toca ninguna fuente al
 * construirse ni al cargarse. Cada recibo carga la suya (un {@code PDType0Font} guarda mapas que se llenan al usarlo
 * y PDFBox no es seguro entre hilos).
 *
 * <h2>El logo</h2>
 *
 * Si la empresa tiene logo, va centrado arriba del nombre, dentro de una caja de 50 x 20 mm (se encaja sin deformarse
 * ni recortarse, {@link CajaDeLogo}), y solo en la primera página. Esta clase recibe el logo ya leído y aplanado
 * sobre blanco ({@link LogoDeEmpresa}): no lee disco ni sesión. Es siempre el logo <b>actual</b> de la empresa,
 * también al reimprimir una venta vieja: los textos del recibo son los de la fecha de la venta, pero el recibo no
 * es documento fiscal y guardar una copia del logo por venta no aporta nada hoy. Se incrusta una sola vez por
 * documento ({@link LogoEnPdf}, sin pérdida) y, como la fuente, no se comparte entre hilos. Si no se puede
 * incrustar, el recibo sale sin logo.
 *
 * La negrita es falsa: la misma fuente con trazo (modo {@code FILL_STROKE}) de {@value #TRAZO_DE_NEGRITA} veces el
 * tamaño. Se prefirió a usar la fuente normal un poco más grande porque el trazo conserva el ancho de las letras,
 * que es lo que mantiene los importes alineados a la derecha y evita que un título ocupe otro renglón.
 *
 * <b>Todo texto pasa por {@link TextoDePdf#limpiar}.</b> PDFBox lanza una excepción con cualquier carácter que la fuente
 * no tenga, y los nombres de producto los teclea el usuario: un emoji, un alfabeto no latino o un espacio de ancho
 * especial no puede tumbar el recibo, así que lo que la fuente no tiene sale como «?».
 */
@Component
public class ReciboPdf {

    /** 80 mm en puntos tipográficos (72 por pulgada). */
    static final float ANCHO = 80f / 25.4f * 72f;

    /** El alto máximo de una página PDF que los visores aceptan. */
    static final float ALTO_MAXIMO = 14400f;

    static final float TRAZO_DE_NEGRITA = 0.035f;

    private static final float MARGEN = 10f;
    private static final float TAMANO = 8.5f;
    private static final float TAMANO_PEQUENO = 7.5f;
    private static final float TAMANO_TITULO = 11f;
    private static final float INTERLINEADO = 1.25f;
    private static final float SEPARACION = 4f;

    private static final DateTimeFormatter FECHA_Y_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private enum Estilo { NORMAL, NEGRITA }

    /**
     * Genera el recibo de una venta en PDF, en el ancho de una impresora térmica de 80 mm. El alto de la página
     * se ajusta a lo que hay que imprimir.
     *
     * @param logo el logo de la empresa, ya aplanado sobre blanco, o vacío para un recibo sin logo
     * @return los bytes del PDF
     */
    public byte[] generar(Recibo recibo, Optional<BufferedImage> logo) {
        // 1. Se carga la fuente, se compone el recibo en una hoja (textos y rayas colocados) y luego se dibuja y se guarda.
        try (PDDocument documento = new PDDocument()) {
            PDFont fuente = cargarFuente(documento);
            Hoja hoja = new Hoja(fuente);
            PDImageXObject imagen = LogoEnPdf.incrustar(documento, logo);
            componer(hoja, recibo, imagen);
            documento.getDocumentInformation().setTitle(limpiar("Recibo " + recibo.consecutivo(), fuente));
            hoja.dibujar(documento);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el PDF del recibo.", e);
        }
    }

    // ------------------------------------------------------------ la plantilla

    /** Coloca en la hoja, de arriba abajo, todo lo que lleva el recibo. {@code logo} es nulo si no hay. */
    private static void componer(Hoja h, Recibo r, PDImageXObject logo) {
        // 1. Encabezado: el logo si hay, el nombre de la empresa, documento, dirección y teléfono (los que existan).
        if (logo != null) {
            h.imagen(logo, mm(50), mm(20));
        }
        h.centrado(r.empresa(), Estilo.NEGRITA, TAMANO_TITULO);
        if (r.nitEmpresa() != null) {
            String tipo = r.tipoDocumentoEmpresa() == null ? "NIT" : r.tipoDocumentoEmpresa();
            h.centrado(tipo + " " + r.nitEmpresa(), Estilo.NORMAL, TAMANO);
        }
        if (r.direccionEmpresa() != null && !r.direccionEmpresa().isBlank()) {
            h.centrado(r.direccionEmpresa(), Estilo.NORMAL, TAMANO);
        }
        if (r.telefonoEmpresa() != null && !r.telefonoEmpresa().isBlank()) {
            h.centrado("Tel. " + r.telefonoEmpresa(), Estilo.NORMAL, TAMANO);
        }
        h.espacio();

        // 2. Datos de la venta: número, fecha, cajero y cliente.
        h.izquierda("Venta " + r.consecutivo(), Estilo.NORMAL, TAMANO);
        h.izquierda("Fecha: " + r.fecha().format(FECHA_Y_HORA), Estilo.NORMAL, TAMANO);
        h.izquierda("Cajero: " + r.cajero(), Estilo.NORMAL, TAMANO);
        h.izquierda("Cliente: " + r.cliente() + (r.identificacionCliente() == null ? "" : " (" + r.identificacionCliente() + ")"),
                Estilo.NORMAL, TAMANO);
        h.raya();

        // 3. Las líneas: nombre e importe, y debajo cantidad por precio con su descuento y su impuesto (IVA o INC) si los hay.
        for (LineaDeRecibo l : r.lineas()) {
            h.fila(l.nombre(), pesos(l.total()), Estilo.NORMAL, TAMANO);
            StringBuilder detalle = new StringBuilder(l.cantidad() + " × " + pesos(l.precioUnitario()));
            if (l.descuento() != null && l.descuento().signum() > 0) {
                detalle.append(" · descuento ").append(pesos(l.descuento()));
            }
            if (l.iva() != null && l.iva().signum() > 0) {
                detalle.append(" · ").append("INC".equals(l.claseImpuesto()) ? "INC" : "IVA").append(' ')
                        .append(pesos(l.iva()));
            }
            h.izquierda(detalle.toString(), Estilo.NORMAL, TAMANO_PEQUENO);
            h.hueco(SEPARACION / 2);
        }
        h.raya();

        // 4. Los totales: subtotal, descuento, IVA e impuesto al consumo (si aplican) y el total en negrita.
        h.fila("Subtotal", pesos(r.subtotal()), Estilo.NORMAL, TAMANO);
        if (r.descuento() != null && r.descuento().signum() > 0) {
            h.fila("Descuento", pesos(r.descuento()), Estilo.NORMAL, TAMANO);
        }
        if (r.iva() != null) {
            h.fila("IVA", pesos(r.iva()), Estilo.NORMAL, TAMANO);
        }
        if (r.inc() != null && r.inc().signum() > 0) {
            h.fila("Impuesto al consumo", pesos(r.inc()), Estilo.NORMAL, TAMANO);
        }
        h.fila("Total", pesos(r.total()), Estilo.NEGRITA, TAMANO_TITULO);
        h.raya();

        // 5. Los pagos, con lo recibido y la referencia cuando aplican, y el cambio.
        for (PagoDeRecibo p : r.pagos()) {
            String medio = p.tipo() == TipoMedio.SALDO_A_FAVOR ? "Saldo a favor" : p.medio();
            h.fila(medio, pesos(p.monto()), Estilo.NORMAL, TAMANO);
            if (p.recibido() != null && p.recibido().compareTo(p.monto()) != 0) {
                h.fila("Recibido", pesos(p.recibido()), Estilo.NORMAL, TAMANO_PEQUENO);
            }
            if (p.referencia() != null && !p.referencia().isBlank()) {
                h.izquierda("Ref. " + p.referencia(), Estilo.NORMAL, TAMANO_PEQUENO);
            }
        }
        if (r.cambio() != null && r.cambio().signum() > 0) {
            h.fila("Cambio", pesos(r.cambio()), Estilo.NEGRITA, TAMANO);
        }
        if (!r.pagos().isEmpty() || (r.cambio() != null && r.cambio().signum() > 0)) {
            h.raya();
        }

        // 6. Las marcas (encargo, domicilio, por cobrar) y el pie del recibo.
        for (String marca : r.marcas()) {
            h.izquierda(marca, Estilo.NEGRITA, TAMANO);
        }
        if (!r.marcas().isEmpty()) {
            h.espacio();
        }
        h.centrado(Recibo.PIE, Estilo.NORMAL, TAMANO_PEQUENO);
    }

    // ------------------------------------------------------------ la hoja

    /** Lo ya colocado y el alto de cada página; se dibuja cuando se conoce el alto total. */
    private static final class Hoja {

        private record Texto(String texto, boolean negrita, float tamano, float x, float arriba, int pagina) {}

        private record Raya(float arriba, int pagina) {}

        private record Imagen(PDImageXObject imagen, float x, float arriba, float ancho, float alto, int pagina) {}

        private static final float UTIL = ANCHO - 2 * MARGEN;
        private static final float HOLGURA = 3 * SEPARACION;

        private final PDFont fuente;
        private final List<Object> piezas = new ArrayList<>();
        private final List<Float> altosCerrados = new ArrayList<>();
        private float y = MARGEN;

        /** Una hoja nueva que escribe con la fuente dada. */
        Hoja(PDFont fuente) {
            this.fuente = fuente;
        }

        /** El número de la página actual (empieza en 0). */
        private int pagina() {
            return altosCerrados.size();
        }

        /** Las páginas que quedan: las que se cerraron por llenarse y la actual con el alto que lleva. */
        private List<Float> altos() {
            List<Float> altos = new ArrayList<>(altosCerrados);
            altos.add(y + MARGEN);
            return altos;
        }

        /**
         * Si lo que sigue no cabe en la página actual, la cierra y sigue en otra. Deja de holgura lo que pueden
         * sumar los huecos entre renglones, que no se comprueban uno a uno.
         */
        private void asegurar(float altura) {
            if (y + altura + MARGEN + HOLGURA > ALTO_MAXIMO && y > MARGEN) {
                altosCerrados.add(y + MARGEN);
                y = MARGEN;
            }
        }

        /** Un espacio vertical entre bloques. */
        void espacio() {
            hueco(SEPARACION * 2);
        }

        /** Baja la posición en los puntos indicados. */
        void hueco(float puntos) {
            y += puntos;
        }

        /** Una raya punteada que separa bloques. */
        void raya() {
            asegurar(SEPARACION * 2);
            y += SEPARACION / 2;
            piezas.add(new Raya(y, pagina()));
            y += SEPARACION;
        }

        /** Una imagen centrada, encajada en la caja dada sin deformarse; baja lo que mide más la separación. */
        void imagen(PDImageXObject imagen, float anchoMaximo, float altoMaximo) {
            CajaDeLogo caja = CajaDeLogo.encajar(imagen.getWidth(), imagen.getHeight(), anchoMaximo, altoMaximo);
            asegurar(caja.alto());
            piezas.add(new Imagen(imagen, MARGEN + (UTIL - caja.ancho()) / 2, y, caja.ancho(), caja.alto(), pagina()));
            y += caja.alto() + SEPARACION;
        }

        /** Un texto alineado a la izquierda; si es largo, se parte en renglones. */
        void izquierda(String texto, Estilo estilo, float tamano) {
            for (String renglon : renglones(limpiar(texto, fuente), fuente, tamano, UTIL)) {
                colocar(renglon, estilo, tamano, MARGEN);
            }
        }

        /** Un texto centrado; si es largo, se parte en renglones. */
        void centrado(String texto, Estilo estilo, float tamano) {
            for (String renglon : renglones(limpiar(texto, fuente), fuente, tamano, UTIL)) {
                colocar(renglon, estilo, tamano, MARGEN + (UTIL - ancho(renglon, fuente, tamano)) / 2);
            }
        }

        /** Un rótulo a la izquierda y su importe pegado a la derecha, en el primer renglón del rótulo. */
        void fila(String rotulo, String importe, Estilo estilo, float tamano) {
            String valor = limpiar(importe, fuente);
            float anchoDelValor = ancho(valor, fuente, tamano);
            List<String> partes = renglones(limpiar(rotulo, fuente), fuente, tamano,
                    UTIL - anchoDelValor - SEPARACION * 1.5f);
            for (int i = 0; i < partes.size(); i++) {
                asegurar(tamano * INTERLINEADO);
                if (i == 0) {
                    piezas.add(new Texto(valor, estilo == Estilo.NEGRITA, tamano, ANCHO - MARGEN - anchoDelValor, y,
                            pagina()));
                }
                colocar(partes.get(i), estilo, tamano, MARGEN);
            }
        }

        /** Coloca un renglón en la posición actual y baja una línea; abre otra página si ya no cabe. */
        private void colocar(String renglon, Estilo estilo, float tamano, float x) {
            asegurar(tamano * INTERLINEADO);
            piezas.add(new Texto(renglon, estilo == Estilo.NEGRITA, tamano, x, y, pagina()));
            y += tamano * INTERLINEADO;
        }

        /** Crea las páginas con su alto y dibuja en cada una lo que le tocó. */
        void dibujar(PDDocument documento) throws IOException {
            List<Float> altos = altos();
            for (int numero = 0; numero < altos.size(); numero++) {
                float alto = altos.get(numero);
                PDPage pagina = new PDPage(new PDRectangle(ANCHO, alto));
                documento.addPage(pagina);
                try (PDPageContentStream contenido = new PDPageContentStream(documento, pagina)) {
                    for (Object pieza : piezas) {
                        if (pieza instanceof Texto t && t.pagina() == numero) {
                            dibujarTexto(contenido, t, alto);
                        } else if (pieza instanceof Imagen i && i.pagina() == numero) {
                            contenido.drawImage(i.imagen(), i.x(), alto - i.arriba() - i.alto(), i.ancho(), i.alto());
                        } else if (pieza instanceof Raya r && r.pagina() == numero) {
                            contenido.setLineWidth(0.5f);
                            contenido.setLineDashPattern(new float[]{2f, 2f}, 0);
                            contenido.moveTo(MARGEN, alto - r.arriba());
                            contenido.lineTo(ANCHO - MARGEN, alto - r.arriba());
                            contenido.stroke();
                            contenido.setLineDashPattern(new float[0], 0);
                        }
                    }
                }
            }
        }

        /** Dibuja un texto; la negrita es la misma fuente con trazo, para no cambiar el ancho de las letras. */
        private void dibujarTexto(PDPageContentStream contenido, Texto t, float alto) throws IOException {
            if (t.negrita()) {
                contenido.setRenderingMode(RenderingMode.FILL_STROKE);
                contenido.setLineWidth(t.tamano() * TRAZO_DE_NEGRITA);
            }
            contenido.beginText();
            contenido.setFont(fuente, t.tamano());
            contenido.newLineAtOffset(t.x(), alto - t.arriba() - t.tamano());
            contenido.showText(t.texto());
            contenido.endText();
            if (t.negrita()) {
                contenido.setRenderingMode(RenderingMode.FILL);
            }
        }
    }
}

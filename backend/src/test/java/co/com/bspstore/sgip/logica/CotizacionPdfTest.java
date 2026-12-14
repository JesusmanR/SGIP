package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.api.dto.LineaDeCotizacion;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El PDF carta de la cotización (RF-39): lo que pide el requisito, la página carta, las páginas que hagan falta, la
 * marca del estado, el IVA discriminado por tarifa y un texto cualquiera del usuario sin que rompa. No hay base: el
 * PDF sale de {@link CotizacionDetalle} y de los datos de la empresa.
 */
class CotizacionPdfTest {

    private final CotizacionPdf pdf = new CotizacionPdf();

    private static BigDecimal d(String valor) {
        return new BigDecimal(valor);
    }

    private static EmpresaResumen empresa() {
        return new EmpresaResumen(4, "900123456", "Black Steel Parts S.A.S.", null, TipoDocumentoEmpresa.NIT,
                "Black Steel Parts", "Calle 10 # 5-20", "Medellín", "3001234567", "ventas@bsp.co", null);
    }

    /** 1 x 12 345 al 19 %: el IVA con centavos (2 345,55) se redondea a 2 346, como en la venta. */
    private static LineaDeCotizacion discoDeCorte() {
        return new LineaDeCotizacion(7, "A-1", "Disco de corte", 1, d("12345.00"), d("0.1900"), "GRAVADO",
                d("12345.00"), d("2346.00"), null, true, null, null, null, null, "IVA", null);
    }

    private static CotizacionDetalle cotizacion(String estado, List<LineaDeCotizacion> lineas, String observaciones) {
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal iva = BigDecimal.ZERO;
        BigDecimal inc = BigDecimal.ZERO;
        for (LineaDeCotizacion l : lineas) {
            subtotal = subtotal.add(l.subtotal());
            if ("INC".equals(l.claseImpuesto())) {
                inc = inc.add(l.valorIva());
            } else {
                iva = iva.add(l.valorIva());
            }
        }
        return new CotizacionDetalle(1L, "COT-00000001", estado, LocalDate.of(2026, 4, 1),
                LocalDate.of(2026, 4, 10), 5, 3, "Ferretería Ruiz", "1020304050", 7, "Ana Pérez", lineas, subtotal,
                iva, inc.signum() > 0 ? inc : null, subtotal.add(iva).add(inc), observaciones, null, "ANULADA".equals(estado) ? "Ya compró en otra parte" : null, false, null);
    }

    private static CotizacionDetalle cotizacion(String estado) {
        return cotizacion(estado, List.of(discoDeCorte()), "Entrega en el taller");
    }

    private static List<LineaDeCotizacion> lineas(int cuantas) {
        List<LineaDeCotizacion> l = new ArrayList<>();
        for (int i = 1; i <= cuantas; i++) {
            l.add(new LineaDeCotizacion(i, "P-" + i, "Producto de prueba número " + i, 2, d("10000.00"),
                    d("0.1900"), "GRAVADO", d("20000.00"), d("3800.00"), null, true, null, null, null, null, "IVA", null));
        }
        return l;
    }

    private static String texto(byte[] bytes) throws IOException {
        try (PDDocument documento = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    private static String textoDeLaPagina(byte[] bytes, int pagina) throws IOException {
        try (PDDocument documento = Loader.loadPDF(bytes)) {
            PDFTextStripper lector = new PDFTextStripper();
            lector.setStartPage(pagina);
            lector.setEndPage(pagina);
            return lector.getText(documento);
        }
    }

    private static int veces(String texto, String patron) {
        Matcher m = Pattern.compile(patron).matcher(texto);
        int cuantas = 0;
        while (m.find()) {
            cuantas++;
        }
        return cuantas;
    }

    // ------------------------------------------------------- lo que pide RF-39

    @Test
    void contieneLoQuePideRf39() throws IOException {
        String t = texto(pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.empty()));

        assertTrue(t.contains("Black Steel Parts"), t);
        assertTrue(t.contains("NIT 900123456"), t);
        assertTrue(t.contains("Ferretería Ruiz"), t);
        assertTrue(t.contains("1020304050"), t);
        assertTrue(t.contains("COT-00000001"), t);
        assertTrue(t.contains("Disco de corte"), t);
        assertTrue(t.contains("Subtotal"), t);
        assertTrue(t.contains("$12.345"), t);
        assertTrue(t.contains("IVA 19 %"), t);
        assertTrue(t.contains("$2.346"), "el IVA redondeado a pesos de la línea, el de la venta convertida: " + t);
        assertTrue(veces(t, "\\bTotal\\b") == 1 && t.contains("$14.691"), t);
        assertTrue(t.contains("Válida hasta el 10 de abril de 2026"), t);
        assertTrue(t.contains("1 de abril de 2026"), t);
        assertTrue(t.contains("Entrega en el taller"), t);
    }

    @Test
    void laEmpresaSinNombreComercialUsaLaRazonSocial() throws IOException {
        EmpresaResumen sinComercial = new EmpresaResumen(4, "900123456", "Black Steel Parts S.A.S.", null,
                TipoDocumentoEmpresa.NIT, null, null, null, null, null, null);

        String t = texto(pdf.generar(cotizacion("VIGENTE"), sinComercial, Optional.empty()));

        assertTrue(t.contains("Black Steel Parts S.A.S."), t);
    }

    @Test
    void laDireccionYElTelefonoDeLaEmpresaSalenSiLosHay() throws IOException {
        String t = texto(pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.empty()));

        assertTrue(t.contains("Calle 10 # 5-20"), t);
        assertTrue(t.contains("Tel. 3001234567"), t);
    }

    @Test
    void lasFechasVanEnEspanolAunqueElIdiomaDeLaMaquinaSeaOtro() throws IOException {
        Locale anterior = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            String t = texto(pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.empty()));

            assertTrue(t.contains("Válida hasta el 10 de abril de 2026"), t);
            assertFalse(t.contains("April"), t);
        } finally {
            Locale.setDefault(anterior);
        }
    }

    @Test
    void elIncSeDiscriminaAparteConSuClaseYSuTarifa() throws IOException {
        LineaDeCotizacion iva = new LineaDeCotizacion(8, "B-2", "Tornillo", 1, d("9000.00"), d("0.1900"), "GRAVADO",
                d("9000.00"), d("1710.00"), null, true, null, null, null, null, "IVA", null);
        LineaDeCotizacion inc = new LineaDeCotizacion(9, "C-3", "Hamburguesa", 1, d("9000.00"), d("0.0800"),
                "GRAVADO", d("9000.00"), d("720.00"), null, true, null, null, null, null, "INC", null);

        String t = texto(pdf.generar(cotizacion("VIGENTE", List.of(iva, inc), null), empresa(), Optional.empty()));

        assertTrue(t.contains("IVA 19 %"), t);
        assertTrue(t.contains("INC 8 %"), t);
        assertTrue(t.contains("$1.710") && t.contains("$720"), "el impuesto de cada clase: " + t);
        assertTrue(t.contains("$20.430"), "el total: " + t);
        assertFalse(t.contains("IVA 8 %"), "el INC no se rotula como IVA: " + t);
    }

    @Test
    void unaLineaConClaseIncYTarifaCeroNoTraeRenglonDeIncEnLosTotales() throws IOException {
        // la vista puede dar clase INC con tarifa 0 cuando el interruptor está apagado: no es una línea de INC
        LineaDeCotizacion sinTarifa = new LineaDeCotizacion(9, "C-3", "Libro técnico", 1, d("30000.00"), d("0.0000"),
                "NO_GRAVADO", d("30000.00"), d("0.00"), null, true, null, null, null, null, "INC", null);

        String t = texto(pdf.generar(cotizacion("VIGENTE", List.of(sinTarifa), null), empresa(), Optional.empty()));

        assertFalse(t.contains("INC"), t);
    }

    @Test
    void elIvaSeDiscriminaPorTarifaYLasLineasSinIvaNoLoMuestran() throws IOException {
        LineaDeCotizacion al5 = new LineaDeCotizacion(8, "B-2", "Tornillo", 10, d("1000.00"), d("0.0500"), "GRAVADO",
                d("10000.00"), d("500.00"), null, true, null, null, null, null, "IVA", null);
        LineaDeCotizacion excluida = new LineaDeCotizacion(9, "C-3", "Libro técnico", 1, d("30000.00"),
                d("0.0000"), "EXCLUIDO", d("30000.00"), d("0.00"), null, true, null, null, null, null, "IVA", null);

        String t = texto(pdf.generar(cotizacion("VIGENTE", List.of(discoDeCorte(), al5, excluida), null), empresa(), Optional.empty()));

        assertTrue(t.contains("IVA 19 %"), t);
        assertTrue(t.contains("IVA 5 %"), t);
        assertFalse(t.contains("IVA 0 %"), t);
        assertTrue(t.contains("$52.345"), "el subtotal: " + t);
        assertTrue(t.contains("$2.346") && t.contains("$500"), "el IVA de cada tarifa: " + t);
        assertTrue(t.contains("$55.191"), "el total: " + t);
    }

    // ------------------------------------------------------- la página

    @Test
    void paginaCarta() throws IOException {
        byte[] bytes = pdf.generar(cotizacion("VIGENTE", lineas(60), "Para el taller"), empresa(), Optional.empty());

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            assertTrue(documento.getNumberOfPages() > 1);
            for (int i = 0; i < documento.getNumberOfPages(); i++) {
                PDRectangle caja = documento.getPage(i).getMediaBox();
                assertEquals(PDRectangle.LETTER.getWidth(), caja.getWidth(), 0.01f, "ancho de la página " + i);
                assertEquals(PDRectangle.LETTER.getHeight(), caja.getHeight(), 0.01f, "alto de la página " + i);
            }
        }
    }

    @Test
    void veinteLineasEnMenosDeTresSegundos() {
        CotizacionDetalle c = cotizacion("VIGENTE", lineas(20), null);

        byte[] bytes = assertTimeoutPreemptively(Duration.ofSeconds(3), () -> new CotizacionPdf().generar(c, empresa(), Optional.empty()));

        assertTrue(bytes.length > 0);
    }

    @Test
    void muchasLineasPasanDePaginaYElTotalSaleUnaSolaVezEnLaUltima() throws IOException {
        byte[] bytes = pdf.generar(cotizacion("VIGENTE", lineas(60), "Para el taller"), empresa(), Optional.empty());

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            int paginas = documento.getNumberOfPages();
            assertTrue(paginas > 1, "60 líneas caben en " + paginas + " página");
            String todo = texto(bytes);
            assertEquals(1, veces(todo, "\\bTotal\\b"), todo);
            for (int p = 1; p < paginas; p++) {
                assertEquals(0, veces(textoDeLaPagina(bytes, p), "\\bTotal\\b"), "el total aparece en la página " + p);
            }
            assertEquals(1, veces(textoDeLaPagina(bytes, paginas), "\\bTotal\\b"), "el total no está en la última");
            assertTrue(textoDeLaPagina(bytes, paginas).contains("Para el taller"));
            // la tabla repite su encabezado y cada página dice cuántas hay
            assertTrue(textoDeLaPagina(bytes, 2).contains("Producto"), textoDeLaPagina(bytes, 2));
            assertTrue(textoDeLaPagina(bytes, 2).contains("Página 2 de " + paginas), textoDeLaPagina(bytes, 2));
        }
    }

    @Test
    void lasSesentaLineasSalenTodasYEnOrden() throws IOException {
        String t = texto(pdf.generar(cotizacion("VIGENTE", lineas(60), null), empresa(), Optional.empty()));

        for (int i = 1; i <= 60; i++) {
            assertTrue(t.contains("Producto de prueba número " + i), "falta la línea " + i);
        }
        assertTrue(t.indexOf("número 1\n") < t.indexOf("número 60"));
    }

    // ------------------------------------------------------- el estado

    @ParameterizedTest
    @ValueSource(strings = {"ANULADA", "VENCIDA", "CONVERTIDA"})
    void marcaElEstado(String estado) throws IOException {
        String t = texto(pdf.generar(cotizacion(estado), empresa(), Optional.empty()));

        assertTrue(t.contains(estado), t);
    }

    @Test
    void unaVigenteNoLlevaMarca() throws IOException {
        String t = texto(pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.empty()));

        assertFalse(t.contains("VENCIDA") || t.contains("ANULADA") || t.contains("CONVERTIDA"), t);
    }

    @Test
    void unaAnuladaDiceElMotivo() throws IOException {
        String t = texto(pdf.generar(cotizacion("ANULADA"), empresa(), Optional.empty()));

        assertTrue(t.contains("Ya compró en otra parte"), t);
    }

    // ------------------------------------------------------- ronda 1

    /** Lo más a la derecha que llega cualquier texto del PDF, en puntos desde el borde izquierdo. */
    private static float masALaDerecha(byte[] bytes) throws IOException {
        float[] maximo = {0f};
        try (PDDocument documento = Loader.loadPDF(bytes)) {
            PDFTextStripper lector = new PDFTextStripper() {
                @Override
                protected void writeString(String texto, List<TextPosition> posiciones) throws IOException {
                    for (TextPosition p : posiciones) {
                        maximo[0] = Math.max(maximo[0], p.getXDirAdj() + p.getWidthDirAdj());
                    }
                    super.writeString(texto, posiciones);
                }
            };
            lector.getText(documento);
        }
        return maximo[0];
    }

    @Test
    void unNombreLargoDeQuienLaElaboroSeParteYNoPasaDelMargenDerecho() throws IOException {
        String nombre = "Ana María Fernanda de los Ángeles Rodríguez Gutiérrez Pérez.";
        assertEquals(60, nombre.length());
        CotizacionDetalle base = cotizacion("VIGENTE");
        CotizacionDetalle c = new CotizacionDetalle(base.id(), base.numero(), base.estado(), base.fechaEmision(),
                base.fechaVencimiento(), base.vigenciaDias(), base.clienteId(), base.clienteNombre(),
                base.clienteIdentificacion(), base.usuarioId(), nombre, base.lineas(), base.subtotal(), base.iva(),
                base.inc(), base.total(), base.observaciones(), base.ventaId(), base.motivoAnulacion(), false, null);

        byte[] bytes = pdf.generar(c, empresa(), Optional.empty());

        float margenDerecho = PDRectangle.LETTER.getWidth() - 48f;
        assertTrue(masALaDerecha(bytes) <= margenDerecho + 0.5f, "el texto llega a " + masALaDerecha(bytes));
        String t = texto(bytes).replaceAll("\\s+", " ");
        assertTrue(t.contains("Elaborada por: Ana María Fernanda de los"), t);
        assertTrue(t.contains("Gutiérrez Pérez"), t);
    }

    @Test
    void ningunaPaginaTerminaConElEncabezadoDeLaTablaSinUnaFila() throws IOException {
        CotizacionDetalle base = cotizacion("ANULADA", lineas(3), null);
        int paginasConEncabezado = 0;
        // el motivo largo empuja el encabezado de la tabla hasta el fondo de la primera página, palabra a palabra
        for (int palabras = 300; palabras <= 700; palabras += 4) {
            CotizacionDetalle c = new CotizacionDetalle(base.id(), base.numero(), base.estado(), base.fechaEmision(),
                    base.fechaVencimiento(), base.vigenciaDias(), base.clienteId(), base.clienteNombre(),
                    base.clienteIdentificacion(), base.usuarioId(), base.creadaPor(), base.lineas(), base.subtotal(),
                    base.iva(), base.inc(), base.total(), base.observaciones(), base.ventaId(), "palabra ".repeat(palabras), false, null);
            byte[] bytes = pdf.generar(c, empresa(), Optional.empty());
            try (PDDocument documento = Loader.loadPDF(bytes)) {
                for (int p = 1; p <= documento.getNumberOfPages(); p++) {
                    String pagina = textoDeLaPagina(bytes, p);
                    if (pagina.contains("Código")) {
                        paginasConEncabezado++;
                        assertTrue(pagina.contains("Producto de prueba"),
                                "con " + palabras + " palabras la página " + p + " deja el encabezado sin filas: " + pagina);
                    }
                }
            }
        }
        assertTrue(paginasConEncabezado > 0);
    }

    @Test
    void lasLineasExentasYNoGravadasDicenSuTratamientoYNoGeneranFilaDeIva() throws IOException {
        LineaDeCotizacion exenta = new LineaDeCotizacion(8, "B-2", "Medicina", 1, d("10000.00"), d("0.0000"),
                "EXENTO", d("10000.00"), d("0.00"), null, true, null, null, null, null, "IVA", null);
        LineaDeCotizacion noGravada = new LineaDeCotizacion(9, "C-3", "Servicio", 1, d("5000.00"), d("0.0000"),
                "NO_GRAVADO", d("5000.00"), d("0.00"), null, true, null, null, null, null, "IVA", null);

        String t = texto(pdf.generar(cotizacion("VIGENTE", List.of(exenta, noGravada), null), empresa(), Optional.empty()));

        assertTrue(t.contains("Exento"), t);
        assertTrue(t.contains("No gravado"), t);
        assertEquals(0, veces(t, "IVA [0-9]"), t);
        assertTrue(t.contains("$15.000"), t);
    }

    @Test
    void laMarcaDelEstadoSaleTambienEnLasPaginasSiguientes() throws IOException {
        byte[] bytes = pdf.generar(cotizacion("ANULADA", lineas(60), null), empresa(), Optional.empty());

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            assertTrue(documento.getNumberOfPages() > 1);
            for (int p = 1; p <= documento.getNumberOfPages(); p++) {
                assertTrue(textoDeLaPagina(bytes, p).contains("ANULADA"), "falta la marca en la página " + p);
            }
        }
    }

    // ------------------------------------------------------- el logo de la empresa (RF-64)

    @Test
    void unaImagenQueNoSePuedeIncrustarDejaLaCotizacionSinLogoEnVezDeFallar() throws IOException {
        BufferedImage rara = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB) {
            @Override public int[] getRGB(int x, int y, int ancho, int alto, int[] destino, int desde, int paso) {
                throw new IllegalStateException("imagen dañada");
            }
        };

        byte[] bytes = assertDoesNotThrow(() -> pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.of(rara)));

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            assertEquals(List.of(0), ImagenesEnPdf.imagenesPorPagina(documento));
        }
        assertEquals(texto(pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.empty())), texto(bytes));
    }

    @Test
    void sinLogoNingunaPaginaTieneImagenes() throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf.generar(cotizacion("VIGENTE", lineas(60), null), empresa(),
                Optional.empty()))) {
            assertTrue(documento.getNumberOfPages() > 1);
            assertEquals(0, ImagenesEnPdf.imagenesPorPagina(documento).stream().mapToInt(Integer::intValue).sum());
        }
    }

    @Test
    void conLogoLaPrimeraPaginaTieneUnaImagenYLasDemasNinguna() throws IOException {
        byte[] bytes = pdf.generar(cotizacion("VIGENTE", lineas(60), null), empresa(),
                Optional.of(ImagenesEnPdf.logo(400, 160)));

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            int paginas = documento.getNumberOfPages();
            assertTrue(paginas > 1);
            List<Integer> esperado = new ArrayList<>();
            esperado.add(1);
            for (int i = 1; i < paginas; i++) {
                esperado.add(0);
            }
            assertEquals(esperado, ImagenesEnPdf.imagenesPorPagina(documento));
        }
        assertTrue(texto(bytes).contains("Black Steel Parts"), "el nombre comercial sigue en el texto");
    }

    @Test
    void elLogoSeEncajaEnLaCajaDe60x22MmALaIzquierdaYElNombreVaDebajo() throws IOException {
        byte[] bytes = pdf.generar(cotizacion("VIGENTE"), empresa(), Optional.of(ImagenesEnPdf.logo(400, 160)));

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            ImagenesEnPdf.Colocacion logo = ImagenesEnPdf.colocacionDelLogo(documento.getPage(0));
            assertTrue(logo.ancho() <= CajaDeLogo.mm(60) + 0.01f, "ancho " + logo.ancho());
            assertTrue(logo.alto() <= CajaDeLogo.mm(22) + 0.01f, "alto " + logo.alto());
            assertEquals(400f / 160f, logo.ancho() / logo.alto(), 0.01f, "se conserva la proporción");
            assertEquals(48f, logo.x(), 0.01f, "alineado al margen izquierdo");
            assertTrue(ImagenesEnPdf.alturaDelTexto(documento, 1, "Steel") > logo.abajo(),
                    "el nombre comercial va debajo del logo");
        }
    }

    @Test
    void conLogoLaTablaEmpiezaDebajoDelBloqueMasAltoYTodasLasFilasSalen() throws IOException {
        CotizacionDetalle larga = cotizacion("VIGENTE", lineas(60), null);

        byte[] bytes = pdf.generar(larga, empresa(), Optional.of(ImagenesEnPdf.logo(400, 160)));
        byte[] sinLogo = pdf.generar(larga, empresa(), Optional.empty());

        String t = texto(bytes);
        for (int i = 1; i <= 60; i++) {
            assertTrue(t.contains("Producto de prueba número " + i), "falta la línea " + i);
        }
        try (PDDocument con = Loader.loadPDF(bytes); PDDocument sin = Loader.loadPDF(sinLogo)) {
            ImagenesEnPdf.Colocacion logo = ImagenesEnPdf.colocacionDelLogo(con.getPage(0));
            float primeraFila = ImagenesEnPdf.alturaDelTexto(con, 1, "P-1");
            assertTrue(primeraFila > logo.abajo(), "la primera fila (" + primeraFila + ") pisa el logo (hasta "
                    + logo.abajo() + ")");
            assertTrue(primeraFila > ImagenesEnPdf.alturaDelTexto(sin, 1, "P-1"),
                    "con logo el encabezado ocupa más y la tabla baja");
        }
    }

    // ------------------------------------------------------- el texto del usuario

    @Test
    void unEmojiOUnAlfabetoRaroNoTumbanElPdf() throws IOException {
        List<LineaDeCotizacion> raras = List.of(new LineaDeCotizacion(7, "A\t1", "Disco 😀 de corte 漢字", 1,
                d("12345.00"), d("0.1900"), "GRAVADO", d("12345.00"), d("2346.00"), null, true, null, null, null, null, "IVA", null));
        CotizacionDetalle c = cotizacion("VIGENTE", raras, "Entrega 😀 antes del lunes\ny sin falta\t🚚");
        CotizacionDetalle conCliente = new CotizacionDetalle(c.id(), c.numero(), c.estado(), c.fechaEmision(),
                c.fechaVencimiento(), c.vigenciaDias(), c.clienteId(), "Ferretería 😀 Ruiz", c.clienteIdentificacion(),
                c.usuarioId(), c.creadaPor(), c.lineas(), c.subtotal(), c.iva(), c.inc(), c.total(), c.observaciones(),
                c.ventaId(), c.motivoAnulacion(), false, null);

        byte[] bytes = assertDoesNotThrow(() -> pdf.generar(conCliente, empresa(), Optional.empty()));
        String t = texto(bytes);

        assertTrue(t.contains("Entrega ? antes del lunes y sin falta ?"), t);
        assertTrue(t.contains("Ferretería ? Ruiz"), t);
    }

    @Test
    void unaObservacionMuyLargaSeParteEnRenglonesYSigueEnLaPagina() throws IOException {
        String larga = ("Condiciones de entrega y de pago acordadas con el cliente. ").repeat(40);

        byte[] bytes = pdf.generar(cotizacion("VIGENTE", lineas(3), larga), empresa(), Optional.empty());

        try (PDDocument documento = Loader.loadPDF(bytes)) {
            assertTrue(texto(bytes).contains("Condiciones de entrega"));
            assertEquals(PDRectangle.LETTER.getWidth(), documento.getPage(0).getMediaBox().getWidth(), 0.01f);
        }
    }

    // ------------------------------------------------------- la fuente

    @Test
    void elPdfIncrustaUnaFuenteTrueTypeYNoUsaLasEstandar() throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf.generar(cotizacion("VENCIDA", lineas(2), null), empresa(), Optional.empty()))) {
            List<COSName> nombres = new ArrayList<>();
            documento.getPage(0).getResources().getFontNames().forEach(nombres::add);
            assertFalse(nombres.isEmpty());
            for (COSName nombre : nombres) {
                PDFont fuente = documento.getPage(0).getResources().getFont(nombre);
                assertTrue(fuente instanceof PDType0Font, "la fuente " + nombre.getName() + " es " + fuente.getClass());
                assertTrue(fuente.isEmbedded(), "la fuente no va incrustada");
                assertFalse(fuente.isStandard14(), "la fuente es de las estándar");
            }
        }
    }
}

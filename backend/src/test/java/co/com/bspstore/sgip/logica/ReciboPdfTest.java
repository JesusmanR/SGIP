package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.Recibo;
import co.com.bspstore.sgip.api.dto.Recibo.LineaDeRecibo;
import co.com.bspstore.sgip.api.dto.Recibo.PagoDeRecibo;
import co.com.bspstore.sgip.modelo.TipoMedio;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.FontMappers;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El recibo en PDF (RF-70): una sola página de 80 mm de ancho cuyo alto sale del contenido, con los acentos del
 * español, sin que un carácter raro de un nombre de producto lo rompa, y rápido. No hay base: el PDF sale del
 * {@link Recibo}.
 */
class ReciboPdfTest {

    /** 80 mm en puntos tipográficos: 80 / 25,4 * 72. */
    private static final float OCHENTA_MM = 226.77f;

    private final ReciboPdf pdf = new ReciboPdf();

    private static BigDecimal d(String valor) {
        return new BigDecimal(valor);
    }

    private static Recibo recibo(List<LineaDeRecibo> lineas, BigDecimal iva, List<String> marcas) {
        return recibo(lineas, iva, null, marcas);
    }

    private static Recibo recibo(List<LineaDeRecibo> lineas, BigDecimal iva, BigDecimal inc, List<String> marcas) {
        return new Recibo("Black Steel Parts S.A.S.", "900123456-7", "V-00000012",
                OffsetDateTime.of(2026, 11, 21, 15, 30, 5, 0, ZoneOffset.ofHours(-5)), "Ana Gómez", "Carlos Ruiz",
                "CC 79123456", lineas, d("20000.00"), d("1000.00"), iva, inc, d("22610.00"),
                List.of(new PagoDeRecibo("Tarjeta", TipoMedio.TARJETA, d("12610.00"), null, "AUT-889"),
                        new PagoDeRecibo("Efectivo", TipoMedio.EFECTIVO, d("10000.00"), d("15000.00"), null)),
                d("5000.00"), marcas, "NIT", null, null);
    }

    private static LineaDeRecibo linea(String nombre) {
        return new LineaDeRecibo(nombre, 2, d("10000.00"), d("1000.00"), d("3610.00"), d("22610.00"), "IVA");
    }

    private static List<LineaDeRecibo> lineas(int cuantas) {
        List<LineaDeRecibo> l = new ArrayList<>();
        for (int i = 1; i <= cuantas; i++) {
            l.add(linea("Producto de prueba número " + i));
        }
        return l;
    }

    private static PDDocument abrir(byte[] bytes) throws IOException {
        return Loader.loadPDF(bytes);
    }

    private static String texto(byte[] bytes) throws IOException {
        try (PDDocument documento = abrir(bytes)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    // ------------------------------------------------------- la empresa (V48)

    private static Recibo conEmpresa(String tipo, String direccion, String telefono) {
        Recibo base = recibo(lineas(1), d("3610.00"), List.of());
        return new Recibo(base.empresa(), base.nitEmpresa(), base.consecutivo(), base.fecha(), base.cajero(),
                base.cliente(), base.identificacionCliente(), base.lineas(), base.subtotal(), base.descuento(),
                base.iva(), base.inc(), base.total(), base.pagos(), base.cambio(), base.marcas(), tipo, direccion,
                telefono);
    }

    @Test
    void elPdfImprimeLaDireccionYElTelefonoDeLaEmpresaBajoElDocumento() throws IOException {
        String t = texto(pdf.generar(conEmpresa("NIT", "Calle 5 # 6-7, Cali", "3001234567"), Optional.empty()));

        int documento = t.indexOf("NIT 900123456-7");
        assertTrue(documento >= 0, t);
        int direccion = t.indexOf("Calle 5 # 6-7, Cali");
        int telefono = t.indexOf("Tel. 3001234567");
        assertTrue(direccion > documento, t);
        assertTrue(telefono > direccion, t);
        assertTrue(telefono < t.indexOf("Venta V-00000012"), "van en el encabezado, antes de la venta: " + t);
    }

    @Test
    void sinDireccionNiTelefonoElPdfNoImprimeRenglonesVacios() throws IOException {
        String t = texto(pdf.generar(conEmpresa("NIT", null, "  "), Optional.empty()));

        assertFalse(t.contains("Tel."), t);
        assertTrue(t.contains("NIT 900123456-7"), t);
    }

    @Test
    void unaEmpresaConCedulaSeImprimeConCcNoConNit() throws IOException {
        String t = texto(pdf.generar(conEmpresa("CC", null, null), Optional.empty()));

        assertTrue(t.contains("CC 900123456-7"), t);
        assertFalse(t.contains("NIT 900123456-7"), t);
    }

    // ------------------------------------------------------- el impuesto al consumo (INC)

    /** El caso compartido: A (IVA 19 %) y B (INC 8 %); IVA 1 710 e INC 720, total 20 430. */
    private static Recibo mezclado() {
        return recibo(List.of(
                new LineaDeRecibo("Producto A", 1, d("10000.00"), d("1000.00"), d("1710.00"), d("10710.00"), "IVA"),
                new LineaDeRecibo("Producto B", 1, d("10000.00"), d("1000.00"), d("720.00"), d("9720.00"), "INC")),
                d("1710.00"), d("720.00"), List.of());
    }

    @Test
    void ventaMezcladaImprimeCadaLineaConSuImpuestoYLasFilasDeIvaEIncAparte() throws IOException {
        String t = texto(pdf.generar(mezclado(), Optional.empty()));

        assertTrue(t.contains("· IVA $1.710"), t);
        assertTrue(t.contains("· INC $720"), t);
        assertTrue(t.contains("Impuesto al consumo"), t);
        assertTrue(t.indexOf("Impuesto al consumo") > t.indexOf("Subtotal"), "es una fila de totales: " + t);
        assertTrue(t.contains("IVA") && t.contains("$1.710"), t);
        assertFalse(t.contains("$2.430"), "no se junta el impuesto: " + t);
    }

    @Test
    void sinIncElPdfNoTraeLaFilaDeImpuestoAlConsumoNiLaPalabraInc() throws IOException {
        String t = texto(pdf.generar(recibo(lineas(1), d("3610.00"), List.of()), Optional.empty()));

        assertFalse(t.contains("Impuesto al consumo"), t);
        assertFalse(t.contains("INC"), t);
        assertTrue(t.contains("· IVA $3.610"), t);
    }

    @Test
    void conIncPeroSinIvaElPdfNoTraeLaFilaDeIva() throws IOException {
        Recibo soloInc = recibo(List.of(new LineaDeRecibo("Producto B", 1, d("10000.00"), d("0.00"), d("720.00"),
                d("10720.00"), "INC")), null, d("720.00"), List.of());

        String t = texto(pdf.generar(soloInc, Optional.empty()));

        assertTrue(t.contains("Impuesto al consumo"), t);
        assertFalse(t.contains("IVA"), t);
    }

    // ------------------------------------------------------- el formato

    @Test
    void elPdfMideOchentaMilimetrosDeAncho() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(3), d("3610.00"), List.of()), Optional.empty());

        try (PDDocument documento = abrir(bytes)) {
            assertEquals(1, documento.getNumberOfPages(), "el recibo es una sola tirilla");
            assertEquals(OCHENTA_MM, documento.getPage(0).getMediaBox().getWidth(), 0.01f);
        }
    }

    @Test
    void elAltoSaleDelContenidoYSigueSiendoUnaPagina() throws IOException {
        byte[] corto = pdf.generar(recibo(lineas(1), d("3610.00"), List.of()), Optional.empty());
        byte[] largo = pdf.generar(recibo(lineas(60), d("3610.00"), List.of()), Optional.empty());

        try (PDDocument a = abrir(corto); PDDocument b = abrir(largo)) {
            assertEquals(1, b.getNumberOfPages());
            assertEquals(OCHENTA_MM, b.getPage(0).getMediaBox().getWidth(), 0.01f);
            assertTrue(b.getPage(0).getMediaBox().getHeight() > a.getPage(0).getMediaBox().getHeight() * 2,
                    "con sesenta líneas la tirilla es bastante más larga que con una");
        }
    }

    @Test
    void elPdfSeGeneraEnMenosDeTresSegundosCon20Lineas() throws Exception {
        Recibo recibo = recibo(lineas(20), d("3610.00"), List.of("Domicilio"));
        olvidarElMapeadorDeFuentes();

        // en frío: una instancia nueva dentro del cronómetro, sin calentamiento previo en esta prueba
        long inicio = System.nanoTime();
        byte[] bytes = new ReciboPdf().generar(recibo, Optional.empty());
        Duration tardo = Duration.ofNanos(System.nanoTime() - inicio);

        assertTrue(bytes.length > 0);
        assertTrue(tardo.compareTo(Duration.ofSeconds(3)) < 0, "el PDF tardó " + tardo.toMillis() + " ms");
    }

    // ------------------------------------------------------- la fuente

    /** Deja a PDFBox sin mapeador de fuentes, como en una JVM recién arrancada. */
    private static void olvidarElMapeadorDeFuentes() throws Exception {
        Field instancia = FontMappers.class.getDeclaredField("instance");
        instancia.setAccessible(true);
        instancia.set(null, null);
    }

    private static Object mapeadorDeFuentes() throws Exception {
        Field instancia = FontMappers.class.getDeclaredField("instance");
        instancia.setAccessible(true);
        return instancia.get(null);
    }

    @Test
    void elPdfIncrustaUnaFuenteTrueTypeYNoUsaLasEstandar() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(2), d("3610.00"), List.of("Domicilio")), Optional.empty());

        try (PDDocument documento = abrir(bytes)) {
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

    @Test
    void generarNoUsaElMapeadorDeFuentesNiEscribeLaCacheDeFuentes() throws Exception {
        Path cache = Files.createTempDirectory("recibo-cache").resolve("no-debe-existir");
        String anterior = System.getProperty("pdfbox.fontcache");
        System.setProperty("pdfbox.fontcache", cache.toString());
        try {
            olvidarElMapeadorDeFuentes();

            byte[] bytes = new ReciboPdf().generar(recibo(lineas(3), d("3610.00"), List.of("Domicilio")), Optional.empty());

            assertTrue(bytes.length > 0);
            assertEquals(null, mapeadorDeFuentes(), "el recibo pidió el mapeador de fuentes de PDFBox, que recorre el sistema");
            assertFalse(Files.exists(cache), "PDFBox escribió su caché de fuentes");
        } finally {
            if (anterior == null) {
                System.clearProperty("pdfbox.fontcache");
            } else {
                System.setProperty("pdfbox.fontcache", anterior);
            }
        }
    }

    // ------------------------------------------------------- el contenido

    @Test
    void traeLosDatosDelReciboEnFechaDeDocumentoYTerminaConLaFraseDeLaFactura() throws IOException {
        String t = texto(pdf.generar(recibo(lineas(2), d("3610.00"), List.of("Domicilio")), Optional.empty()));

        assertTrue(t.contains("Black Steel Parts S.A.S."), t);
        assertTrue(t.contains("900123456-7"), t);
        assertTrue(t.contains("V-00000012"), t);
        assertTrue(t.contains("21/11/2026"), "las fechas de un documento van en dd/mm/aaaa: " + t);
        assertTrue(t.contains("Ana Gómez"), t);
        assertTrue(t.contains("Carlos Ruiz"), t);
        assertTrue(t.contains("Producto de prueba número 2"), t);
        assertTrue(t.contains("Domicilio"), t);
        assertTrue(t.contains("AUT-889"), t);
        assertTrue(t.stripTrailing().endsWith("Este recibo no es una factura electrónica."), t);
    }

    @Test
    void elImporteVaEnLaMismaLineaQueSuRotulo() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(1), d("3610.00"), List.of()), Optional.empty());

        try (PDDocument documento = abrir(bytes)) {
            PDFTextStripper porPosicion = new PDFTextStripper();
            porPosicion.setSortByPosition(true);
            String t = porPosicion.getText(documento);
            assertTrue(t.lines().anyMatch(l -> l.matches("Subtotal\\s+\\$20\\.000")), t);
            assertTrue(t.lines().anyMatch(l -> l.matches("Total\\s+\\$22\\.610")), t);
            assertTrue(t.lines().anyMatch(l -> l.matches("Cambio\\s+\\$5\\.000")), t);
        }
    }

    @Test
    void sinIvaElPdfNoTraeLaFilaDeIva() throws IOException {
        String con = texto(pdf.generar(recibo(lineas(1), d("3610.00"), List.of()), Optional.empty()));
        String sin = texto(pdf.generar(recibo(List.of(new LineaDeRecibo("Libro", 1, d("100.00"), d("0.00"), null,
                d("100.00"), "IVA")), null, List.of()), Optional.empty()));

        assertTrue(con.contains("IVA"), con);
        assertFalse(sin.contains("IVA"), sin);
    }

    @Test
    void losImportesSeEscribenConPuntoDeMiles() throws IOException {
        String t = texto(pdf.generar(recibo(lineas(1), d("3610.00"), List.of()), Optional.empty()));

        assertTrue(t.contains("$22.610"), t);
    }

    // ------------------------------------------------------- los caracteres

    @Test
    void celularEconomicoConAcentoSeEscribeSinExcepcion() throws IOException {
        byte[] bytes = assertDoesNotThrow(() -> pdf.generar(
                recibo(List.of(linea("Celular económico")), d("3610.00"), List.of("¿Ñandú? ¡Sí! Año")), Optional.empty()));

        String t = texto(bytes);
        assertTrue(t.contains("Celular económico"), t);
        assertTrue(t.contains("¿Ñandú? ¡Sí! Año"), t);
    }

    @Test
    void unNombreConEmojiOCaracteresFueraDelAlfabetoLatinoSaleConInterrogacionYElRestoIntacto() throws IOException {
        List<LineaDeRecibo> raras = List.of(linea("Funda 📱 económico ñandú ¿qué? ¡sí! 日本語"),
                linea("Cable USB con espacios raros	 y tabulación"), linea(""));

        byte[] bytes = assertDoesNotThrow(() -> pdf.generar(recibo(raras, d("3610.00"), List.of("Entrega: Calle 1 😀")), Optional.empty()));

        String t = texto(bytes);
        assertTrue(t.contains("Funda ? económico ñandú ¿qué? ¡sí! ???"), t);
        assertTrue(t.contains("Cable USB con espacios raros y tabulación"), t);
        assertTrue(t.contains("Entrega: Calle 1 ?"), t);
    }

    @Test
    void unaVentaMuyLargaSigueEnPaginasDe80MilimetrosSinPasarElMaximoDeUnaPagina() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(1000), d("3610.00"), List.of("Domicilio")), Optional.empty());

        try (PDDocument documento = abrir(bytes)) {
            assertTrue(documento.getNumberOfPages() > 1, "mil líneas caben en una página de más de 14 400 pt");
            for (int i = 0; i < documento.getNumberOfPages(); i++) {
                assertEquals(OCHENTA_MM, documento.getPage(i).getMediaBox().getWidth(), 0.01f);
                assertTrue(documento.getPage(i).getMediaBox().getHeight() <= 14400f,
                        "la página " + (i + 1) + " mide " + documento.getPage(i).getMediaBox().getHeight());
            }
            String t = new PDFTextStripper().getText(documento);
            assertTrue(t.contains("Producto de prueba número 1000"), "falta la última línea");
            assertTrue(t.stripTrailing().endsWith("Este recibo no es una factura electrónica."), "falta el pie");
        }
    }

    @Test
    void unNombreLargoSinEspaciosSeParteYNoSaleDeLaTirilla() throws IOException {
        String largo = "X".repeat(300);
        byte[] bytes = pdf.generar(recibo(List.of(linea(largo)), d("3610.00"), List.of()), Optional.empty());

        try (PDDocument documento = abrir(bytes)) {
            assertEquals(OCHENTA_MM, documento.getPage(0).getMediaBox().getWidth(), 0.01f);
        }
        // el importe de la línea va a la derecha del primer trozo: se cuentan las letras, no la cadena entera
        assertEquals(largo.length(), texto(bytes).chars().filter(c -> c == 'X').count());
    }

    // ------------------------------------------------------- el logo de la empresa (RF-64)

    @Test
    void unaImagenQueNoSePuedeIncrustarDejaElReciboSinLogoEnVezDeFallar() throws IOException {
        Recibo recibo = recibo(lineas(2), d("3610.00"), List.of());
        // una imagen cuyos píxeles no se pueden leer: createFromImage lanza
        BufferedImage rara = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB) {
            @Override public int[] getRGB(int x, int y, int ancho, int alto, int[] destino, int desde, int paso) {
                throw new IllegalStateException("imagen dañada");
            }
        };

        byte[] bytes = assertDoesNotThrow(() -> pdf.generar(recibo, Optional.of(rara)));

        try (PDDocument documento = abrir(bytes)) {
            assertEquals(List.of(0), ImagenesEnPdf.imagenesPorPagina(documento));
        }
        assertEquals(texto(pdf.generar(recibo, Optional.empty())), texto(bytes));
    }

    @Test
    void sinLogoNingunaPaginaTieneImagenes() throws IOException {
        try (PDDocument documento = abrir(pdf.generar(recibo(lineas(3), d("3610.00"), List.of()), Optional.empty()))) {
            assertEquals(List.of(0), ImagenesEnPdf.imagenesPorPagina(documento));
        }
    }

    @Test
    void conLogoLaPaginaTieneExactamenteUnaImagenYElTextoNoCambia() throws IOException {
        Recibo recibo = recibo(lineas(3), d("3610.00"), List.of("Domicilio"));

        byte[] conLogo = pdf.generar(recibo, Optional.of(ImagenesEnPdf.logo(400, 160)));
        byte[] sinLogo = pdf.generar(recibo, Optional.empty());

        try (PDDocument documento = abrir(conLogo)) {
            assertEquals(List.of(1), ImagenesEnPdf.imagenesPorPagina(documento));
        }
        assertEquals(texto(sinLogo), texto(conLogo), "el logo no agrega ni quita texto");
    }

    @Test
    void elLogoSeEncajaEnLaCajaDe50x20MmCentradoYAntesDelNombreDeLaEmpresa() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(1), d("3610.00"), List.of()),
                Optional.of(ImagenesEnPdf.logo(400, 160)));

        try (PDDocument documento = abrir(bytes)) {
            ImagenesEnPdf.Colocacion logo = ImagenesEnPdf.colocacionDelLogo(documento.getPage(0));
            assertTrue(logo.ancho() <= CajaDeLogo.mm(50) + 0.01f, "ancho " + logo.ancho());
            assertTrue(logo.alto() <= CajaDeLogo.mm(20) + 0.01f, "alto " + logo.alto());
            assertEquals(400f / 160f, logo.ancho() / logo.alto(), 0.01f, "se conserva la proporción");
            assertEquals(OCHENTA_MM / 2, logo.x() + logo.ancho() / 2, 0.5f, "centrado en la tirilla");
            assertTrue(ImagenesEnPdf.alturaDelTexto(documento, 1, "S.A.S.") > logo.abajo(),
                    "el nombre de la empresa va debajo del logo");
        }
    }

    @Test
    void unLogoAltoTambienCabeEnLaCajaSinDeformarse() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(1), d("3610.00"), List.of()),
                Optional.of(ImagenesEnPdf.logo(40, 400)));

        try (PDDocument documento = abrir(bytes)) {
            ImagenesEnPdf.Colocacion logo = ImagenesEnPdf.colocacionDelLogo(documento.getPage(0));
            assertEquals(CajaDeLogo.mm(20), logo.alto(), 0.01f);
            assertEquals(40f / 400f, logo.ancho() / logo.alto(), 0.001f);
        }
    }

    @Test
    void laPaginaCreceLoQueMideElLogoMasLaSeparacion() throws IOException {
        Recibo recibo = recibo(lineas(2), d("3610.00"), List.of());

        try (PDDocument sin = abrir(pdf.generar(recibo, Optional.empty()));
             PDDocument con = abrir(pdf.generar(recibo, Optional.of(ImagenesEnPdf.logo(400, 160))))) {
            float altoDelLogo = ImagenesEnPdf.colocacionDelLogo(con.getPage(0)).alto();
            assertEquals(sin.getPage(0).getMediaBox().getHeight() + altoDelLogo + 4f,
                    con.getPage(0).getMediaBox().getHeight(), 0.01f);
        }
    }

    @Test
    void unReciboLargoConLogoLlevaElLogoSoloEnLaPrimeraPaginaYNoCortaLaUltimaLinea() throws IOException {
        byte[] bytes = pdf.generar(recibo(lineas(1000), d("3610.00"), List.of("Domicilio")),
                Optional.of(ImagenesEnPdf.logo(400, 160)));

        try (PDDocument documento = abrir(bytes)) {
            int paginas = documento.getNumberOfPages();
            assertTrue(paginas > 1, "mil líneas deben pasar a otra página");
            List<Integer> esperado = new ArrayList<>();
            esperado.add(1);
            for (int i = 1; i < paginas; i++) {
                esperado.add(0);
            }
            assertEquals(esperado, ImagenesEnPdf.imagenesPorPagina(documento));
            for (int i = 0; i < paginas; i++) {
                assertTrue(documento.getPage(i).getMediaBox().getHeight() <= ReciboPdf.ALTO_MAXIMO,
                        "la página " + (i + 1) + " pasa del máximo");
            }
            assertTrue(new PDFTextStripper().getText(documento).contains("Producto de prueba número 1000"),
                    "falta la última línea");
            float altoDeLaUltima = documento.getPage(paginas - 1).getMediaBox().getHeight();
            assertTrue(ImagenesEnPdf.alturaDelTexto(documento, paginas, "factura") < altoDeLaUltima,
                    "el pie quedó fuera de la última página");
        }
    }

    // ------------------------------------------------------- varios recibos a la vez

    /**
     * Las fuentes de PDFBox guardan mapas que se llenan al usarlas: compartirlas entre hilos las corrompe. Cada
     * hilo pide recibos con su propio consecutivo y cada PDF tiene que traer el suyo. La carrera no es
     * determinista: la prueba protege, no demuestra.
     */
    @Test
    void variosRecibosALaVezNoSeMezclanNiFallan() throws Exception {
        int hilos = 8;
        int porHilo = 25;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        try {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (int h = 0; h < hilos; h++) {
                int hilo = h;
                futuros.add(pool.submit(() -> {
                    int bien = 0;
                    for (int i = 0; i < porHilo; i++) {
                        String consecutivo = "V-H" + hilo + "N" + i;
                        Recibo base = recibo(List.of(linea("Celular económico " + consecutivo)), d("3610.00"),
                                List.of("Domicilio"));
                        Recibo suyo = new Recibo(base.empresa(), base.nitEmpresa(), consecutivo, base.fecha(),
                                base.cajero(), base.cliente(), base.identificacionCliente(), base.lineas(),
                                base.subtotal(), base.descuento(), base.iva(), base.inc(), base.total(),
                                base.pagos(), base.cambio(), base.marcas(), base.tipoDocumentoEmpresa(), base.direccionEmpresa(),
                                base.telefonoEmpresa());
                        String t = texto(pdf.generar(suyo, Optional.empty()));
                        if (t.contains("Venta " + consecutivo) && t.contains("Celular económico " + consecutivo)) {
                            bien++;
                        }
                    }
                    return bien;
                }));
            }
            for (Future<Integer> futuro : futuros) {
                assertEquals(porHilo, futuro.get(60, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
    }
}

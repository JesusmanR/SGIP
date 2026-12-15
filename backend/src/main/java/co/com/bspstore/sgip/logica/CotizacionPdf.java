package co.com.bspstore.sgip.logica;

import co.com.bspstore.sgip.api.dto.CotizacionDetalle;
import co.com.bspstore.sgip.api.dto.EmpresaResumen;
import co.com.bspstore.sgip.api.dto.LineaDeCotizacion;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import static co.com.bspstore.sgip.logica.CajaDeLogo.mm;
import static co.com.bspstore.sgip.logica.TextoDePdf.ancho;
import static co.com.bspstore.sgip.logica.TextoDePdf.cargarFuente;
import static co.com.bspstore.sgip.logica.TextoDePdf.limpiar;
import static co.com.bspstore.sgip.logica.TextoDePdf.pesos;
import static co.com.bspstore.sgip.logica.TextoDePdf.renglones;

/**
 * La cotización en PDF, tamaño carta (RF-39, ADR-0035). El recibo es una tirilla de 80 mm; esto es un documento
 * para entregar al cliente: la empresa arriba a la izquierda, el número y el estado a la derecha, los datos del
 * cliente y de la vigencia, la tabla de líneas, los totales con el impuesto discriminado por clase y tarifa («IVA 19 %»,
 * «INC 8 %») y las observaciones.
 *
 * Comparte con {@link ReciboPdf} la fuente y la limpieza del texto ({@link TextoDePdf}): todo lo que viene del
 * usuario (nombres, observaciones, el motivo de una anulación) pasa por {@code limpiar}, y lo que la fuente no tiene
 * sale como «?». Los importes usan el mismo formato de pesos del recibo.
 *
 * Una cotización larga sigue en otra página carta: la tabla repite su encabezado, cada página lleva «Página i de n»
 * y los totales van juntos, en la última tabla, una sola vez. Se compone en una pasada sobre una lista de piezas por
 * página y se dibuja al final, cuando ya se sabe cuántas páginas son.
 *
 * Una cotización vencida, convertida o anulada lo dice en el encabezado de cada página. Las fechas van en español de
 * Colombia sea cual sea el idioma de la máquina.
 *
 * <h2>El logo y el nombre</h2>
 *
 * Con logo (RF-64), el encabezado de la primera página lleva a la izquierda el logo, encajado sin deformarse ni
 * recortarse en una caja de 60 x 22 mm ({@link CajaDeLogo}), y debajo el nombre comercial en 12 pt negrita en vez de
 * 20 pt; las páginas siguientes siguen con su encabezado de una línea. Sin logo, el nombre comercial va grande como
 * siempre (si la empresa no lo tiene, sale la razón social). Esta clase recibe el logo ya leído y aplanado sobre
 * blanco ({@link LogoDeEmpresa}): no lee disco ni sesión. Se incrusta una sola vez por documento, sin pérdida
 * ({@link LogoEnPdf}); si no se puede, la cotización sale sin logo.
 */
@Component
public class CotizacionPdf {

    private static final float ANCHO_PAGINA = PDRectangle.LETTER.getWidth();
    private static final float ALTO_PAGINA = PDRectangle.LETTER.getHeight();
    private static final float MARGEN = 48f;
    private static final float UTIL = ANCHO_PAGINA - 2 * MARGEN;
    /** Hasta dónde llega el contenido: debajo va el pie con «Página i de n». */
    private static final float LIMITE = ALTO_PAGINA - 64f;

    private static final float TAMANO = 9.5f;
    private static final float TAMANO_PEQUENO = 8.5f;
    private static final float TAMANO_NOMBRE = 20f;
    private static final float TAMANO_NOMBRE_CON_LOGO = 12f;
    private static final float SEPARACION_DEL_LOGO = 4f;
    private static final float TAMANO_TITULO = 16f;
    private static final float INTERLINEADO = 1.3f;
    private static final float TRAZO_DE_NEGRITA = 0.035f;
    private static final float GRIS_DEL_ENCABEZADO = 0.92f;
    private static final float GRIS_DE_LA_RAYA = 0.6f;
    private static final float ALTO_DEL_ENCABEZADO_DE_TABLA = 18f;
    private static final float RELLENO_DE_FILA = 3.5f;

    // la tabla: código | producto | cantidad | precio | IVA | valor
    private static final float X_CODIGO = MARGEN;
    private static final float ANCHO_CODIGO = 60f;
    private static final float X_PRODUCTO = X_CODIGO + ANCHO_CODIGO;
    private static final float ANCHO_PRODUCTO = 179f;
    private static final float X_CANTIDAD = X_PRODUCTO + ANCHO_PRODUCTO + 40f;
    private static final float X_PRECIO = X_CANTIDAD + 85f;
    private static final float X_IVA = X_PRECIO + 62f;
    private static final float X_VALOR = X_IVA + 90f;
    private static final float SANGRIA = 3f;

    private static final float X_TOTALES = 330f;
    private static final float X_DERECHA = ANCHO_PAGINA - MARGEN;
    private static final float X_FECHAS = 330f;

    private static final DateTimeFormatter FECHA_LARGA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"));

    /**
     * Genera el PDF de una cotización (carta, con la fuente incrustada).
     *
     * @param cotizacion la cotización ya leída, con sus líneas y totales
     * @param empresa    los datos de «Mi empresa» que van en el encabezado
     * @param logo       el logo de la empresa, ya aplanado sobre blanco, o vacío para una cotización sin logo
     * @return los bytes del PDF
     */
    public byte[] generar(CotizacionDetalle cotizacion, EmpresaResumen empresa, Optional<BufferedImage> logo) {
        // 1. Se carga la fuente, se compone el documento en páginas de piezas (textos, rayas y rellenos) y recién entonces se dibuja y se guarda.
        try (PDDocument documento = new PDDocument()) {
            PDFont fuente = cargarFuente(documento);
            PDImageXObject imagen = LogoEnPdf.incrustar(documento, logo);
            Composicion composicion = new Composicion(fuente, cotizacion, empresa, imagen);
            composicion.componer();
            documento.getDocumentInformation().setTitle(limpiar("Cotización " + cotizacion.numero(), fuente));
            composicion.dibujar(documento);
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el PDF de la cotización.", e);
        }
    }

    // ------------------------------------------------------------ el impuesto de las líneas

    /**
     * Si una línea es de impuesto al consumo para rotularla: su clase es INC y de verdad cobra algo (tarifa o valor
     * mayores que cero). Una línea de clase INC con tarifa 0 no es de INC; la vista ya no la da (con el interruptor
     * apagado ignora la regla de INC), pero el rótulo no depende de eso. Solo afecta a los rótulos, nunca a las
     * sumas.
     */
    private static boolean esInc(LineaDeCotizacion linea) {
        return "INC".equals(linea.claseImpuesto())
                && ((linea.tarifaIva() != null && linea.tarifaIva().signum() > 0)
                    || (linea.valorIva() != null && linea.valorIva().signum() > 0));
    }

    /** Una clase de impuesto con su tarifa: lo que agrupa un renglón de los totales. */
    private record Impuesto(boolean inc, BigDecimal tarifa) {

        static Impuesto de(LineaDeCotizacion linea) {
            return new Impuesto(esInc(linea), linea.tarifaIva() == null ? BigDecimal.ZERO : linea.tarifaIva());
        }

        /** «IVA 19 %» o «INC 8 %». */
        String rotulo() {
            return (inc ? "INC " : "IVA ") + porcentaje(tarifa) + " %";
        }
    }

    /** Primero las de IVA, luego las de INC; en cada clase, de menor a mayor tarifa (por valor, no por escala). */
    private static final Comparator<Impuesto> ORDEN_DE_IMPUESTOS =
            Comparator.comparing(Impuesto::inc).thenComparing(Impuesto::tarifa);

    /** 0,19 es «19»; 0,025 es «2,5». */
    private static String porcentaje(BigDecimal tarifa) {
        return tarifa.movePointRight(2).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    // ------------------------------------------------------------ lo que se dibuja

    /** Un texto ya colocado: su contenido, estilo y posición (la altura se mide desde arriba de la página). */
    private record Texto(String texto, boolean negrita, float tamano, float x, float arriba) {}

    /** Una línea horizontal. */
    private record Raya(float x1, float x2, float arriba, float grosor) {}

    /**
     * El logo ya colocado: la imagen y su posición y tamaño en puntos (la altura se mide desde arriba de la
     * página).
     */
    private record Logo(PDImageXObject imagen, float x, float arriba, float ancho, float alto) {}

    /** Un rectángulo relleno de gris, para el encabezado de la tabla. */
    private record Relleno(float x, float arriba, float ancho, float alto, float gris) {}

    /** Una cotización compuesta en páginas de piezas, antes de dibujarla. De un solo uso, por el estado que lleva. */
    private static final class Composicion {

        private final PDFont fuente;
        private final CotizacionDetalle c;
        private final EmpresaResumen empresa;
        private final PDImageXObject logo;
        private final List<List<Object>> paginas = new ArrayList<>();
        private float arriba = MARGEN;

        Composicion(PDFont fuente, CotizacionDetalle c, EmpresaResumen empresa, PDImageXObject logo) {
            this.fuente = fuente;
            this.c = c;
            this.empresa = empresa;
            this.logo = logo;
            paginas.add(new ArrayList<>());
        }

        // ------------------------------------------------------------ la plantilla

        /** Compone el documento de arriba abajo: encabezado, datos, motivo de anulación, tabla, totales y observaciones. */
        void componer() {
            encabezado();
            datosDelDocumento();
            motivoDeAnulacion();
            tabla();
            totales();
            observaciones();
        }

        /**
         * El logo (si hay) y el nombre y datos de la empresa a la izquierda, título, número y estado de la
         * cotización a la derecha, y una raya debajo.
         */
        private void encabezado() {
            float izquierda = MARGEN;
            float tamanoDelNombre = TAMANO_NOMBRE;
            if (logo != null) {
                // El alto del logo ya encajado entra en lo que mide el bloque izquierdo, y con él `arriba` baja la tabla.
                CajaDeLogo caja = CajaDeLogo.encajar(logo.getWidth(), logo.getHeight(), mm(60), mm(22));
                actual().add(new Logo(logo, MARGEN, izquierda, caja.ancho(), caja.alto()));
                izquierda += caja.alto() + SEPARACION_DEL_LOGO;
                tamanoDelNombre = TAMANO_NOMBRE_CON_LOGO;
            }
            for (String renglon : renglones(l(nombreDeLaEmpresa()), fuente, tamanoDelNombre, 320f)) {
                texto(renglon, true, tamanoDelNombre, MARGEN, izquierda);
                izquierda += tamanoDelNombre * INTERLINEADO;
            }
            izquierda = lineaSuelta(identificacionDeLaEmpresa(), izquierda);
            izquierda = lineaSuelta(direccionDeLaEmpresa(), izquierda);
            if (hayTexto(empresa.telefono())) {
                izquierda = lineaSuelta("Tel. " + empresa.telefono(), izquierda);
            }

            float derecha = MARGEN;
            derecha = alaDerecha("COTIZACIÓN", true, TAMANO_TITULO, derecha);
            derecha = alaDerecha(c.numero(), true, 11f, derecha);
            if (marcaDelEstado() != null) {
                derecha = alaDerecha(marcaDelEstado(), true, TAMANO_TITULO, derecha + 4f);
            }
            arriba = Math.max(izquierda, derecha) + 6f;
            raya(MARGEN, X_DERECHA, 0.8f);
            arriba += 10f;
        }

        /** El cliente a la izquierda; las fechas (emisión y vencimiento) y quien la elaboró a la derecha. */
        private void datosDelDocumento() {
            float izquierda = arriba;
            texto("Cliente", false, TAMANO_PEQUENO, MARGEN, izquierda);
            izquierda += TAMANO_PEQUENO * INTERLINEADO;
            for (String renglon : renglones(l(c.clienteNombre()), fuente, TAMANO + 1.5f, X_FECHAS - MARGEN - 12f)) {
                texto(renglon, true, TAMANO + 1.5f, MARGEN, izquierda);
                izquierda += (TAMANO + 1.5f) * INTERLINEADO;
            }
            if (hayTexto(c.clienteIdentificacion())) {
                izquierda = lineaSuelta("Identificación: " + c.clienteIdentificacion(), izquierda);
            }

            float derecha = arriba;
            derecha = fecha("Fecha: " + FECHA_LARGA.format(c.fechaEmision()), false, derecha);
            derecha = fecha("Válida hasta el " + largo(c.fechaVencimiento()), true, derecha);
            if (hayTexto(c.creadaPor())) {
                derecha = fecha("Elaborada por: " + c.creadaPor(), false, derecha);
            }
            arriba = Math.max(izquierda, derecha) + 8f;
        }

        /** Si la cotización está anulada, el motivo, en un párrafo. */
        private void motivoDeAnulacion() {
            if (hayTexto(c.motivoAnulacion())) {
                parrafo("Motivo de anulación: " + c.motivoAnulacion(), false, TAMANO, MARGEN, UTIL);
                arriba += 4f;
            }
        }

        // ------------------------------------------------------------ la tabla

        /** La tabla de líneas (código, producto, cantidad, precio, IVA y valor), que pasa a otra página repitiendo su encabezado si no cabe. */
        private void tabla() {
            // el encabezado nunca queda solo al pie de una página: si no caben él y la primera fila, va a la siguiente
            // El encabezado de la tabla nunca queda solo al pie de una página: si no caben él y la primera fila, va a la siguiente.
            float primera = c.lineas().isEmpty() ? 0f : altoDeFila(c.lineas().get(0)) + 2f;
            asegurar(ALTO_DEL_ENCABEZADO_DE_TABLA + primera, false);
            encabezadoDeTabla();
            // Por cada línea: se parten el código y el nombre en renglones, se reserva su alto y se escriben sus seis columnas.
            for (LineaDeCotizacion linea : c.lineas()) {
                List<String> codigo = renglonesDelCodigo(linea);
                List<String> producto = renglonesDelProducto(linea);
                float alto = altoDeFila(linea);
                asegurar(alto + 2f, true);

                float y = arriba + RELLENO_DE_FILA;
                for (int i = 0; i < codigo.size(); i++) {
                    texto(codigo.get(i), false, TAMANO, X_CODIGO + SANGRIA, y + i * TAMANO * INTERLINEADO);
                }
                for (int i = 0; i < producto.size(); i++) {
                    texto(producto.get(i), false, TAMANO, X_PRODUCTO + SANGRIA, y + i * TAMANO * INTERLINEADO);
                }
                alineadoALaDerecha(String.valueOf(linea.cantidad()), false, TAMANO, X_CANTIDAD - SANGRIA, y);
                alineadoALaDerecha(pesos(linea.precioUnitario()), false, TAMANO, X_PRECIO - SANGRIA, y);
                alineadoALaDerecha(textoDelIva(linea), false, TAMANO_PEQUENO, X_IVA - SANGRIA, y);
                alineadoALaDerecha(pesos(linea.subtotal()), false, TAMANO, X_VALOR - SANGRIA, y);
                arriba += alto;
                actual().add(new Raya(MARGEN, X_DERECHA, arriba, 0.3f));
            }
            arriba += 10f;
        }

        /** El código del producto partido en renglones que caben en su columna. */
        private List<String> renglonesDelCodigo(LineaDeCotizacion linea) {
            return renglones(l(linea.codigo()), fuente, TAMANO, ANCHO_CODIGO - 2 * SANGRIA);
        }

        /** El nombre del producto partido en renglones que caben en su columna. */
        private List<String> renglonesDelProducto(LineaDeCotizacion linea) {
            return renglones(l(linea.nombre()), fuente, TAMANO, ANCHO_PRODUCTO - 2 * SANGRIA);
        }

        /** El alto de una fila: el de la columna con más renglones más el relleno de arriba y abajo. */
        private float altoDeFila(LineaDeCotizacion linea) {
            int renglones = Math.max(renglonesDelCodigo(linea).size(), renglonesDelProducto(linea).size());
            return renglones * TAMANO * INTERLINEADO + 2 * RELLENO_DE_FILA;
        }

        /** La franja gris con los títulos de las columnas. */
        private void encabezadoDeTabla() {
            actual().add(new Relleno(MARGEN, arriba, UTIL, ALTO_DEL_ENCABEZADO_DE_TABLA, GRIS_DEL_ENCABEZADO));
            float y = arriba + 4.5f;
            texto("Código", true, TAMANO_PEQUENO, X_CODIGO + SANGRIA, y);
            texto("Producto", true, TAMANO_PEQUENO, X_PRODUCTO + SANGRIA, y);
            alineadoALaDerecha("Cant.", true, TAMANO_PEQUENO, X_CANTIDAD - SANGRIA, y);
            alineadoALaDerecha("Precio unit.", true, TAMANO_PEQUENO, X_PRECIO - SANGRIA, y);
            alineadoALaDerecha(c.lineas().stream().anyMatch(CotizacionPdf::esInc) ? "Impuesto" : "IVA", true,
                    TAMANO_PEQUENO, X_IVA - SANGRIA, y);
            alineadoALaDerecha("Valor", true, TAMANO_PEQUENO, X_VALOR - SANGRIA, y);
            arriba += ALTO_DEL_ENCABEZADO_DE_TABLA;
        }

        // ------------------------------------------------------------ los totales

        /** Subtotal, el impuesto de cada clase y tarifa y el total, juntos en una misma página. */
        private void totales() {
            // 1. Se suma el impuesto de cada línea agrupado por clase y tarifa (un renglón por cada una distinta):
            //    primero las de IVA y luego las de INC, cada grupo de menor a mayor tarifa.
            Map<Impuesto, BigDecimal> ivaPorTarifa = new TreeMap<>(ORDEN_DE_IMPUESTOS);
            for (LineaDeCotizacion linea : c.lineas()) {
                if (linea.valorIva() != null && linea.valorIva().signum() > 0) {
                    ivaPorTarifa.merge(Impuesto.de(linea), linea.valorIva(), BigDecimal::add);
                }
            }
            // 2. Los totales van juntos: si no caben en la página, se pasan todos a la siguiente.
            float fila = TAMANO * INTERLINEADO + 2f;
            asegurar(fila * (1 + ivaPorTarifa.size()) + 16f * INTERLINEADO + 14f, false);

            raya(X_TOTALES, X_DERECHA, 0.5f);
            arriba += 6f;
            filaDeTotal("Subtotal", pesos(c.subtotal()), false, TAMANO, fila);
            for (Map.Entry<Impuesto, BigDecimal> e : ivaPorTarifa.entrySet()) {
                filaDeTotal(e.getKey().rotulo(), pesos(e.getValue()), false, TAMANO, fila);
            }
            raya(X_TOTALES, X_DERECHA, 0.5f);
            arriba += 5f;
            filaDeTotal("Total", pesos(c.total()), true, 13f, 13f * INTERLINEADO + 2f);
            arriba += 12f;
        }

        /** Un renglón de totales: el rótulo a la izquierda y el importe alineado a la derecha. */
        private void filaDeTotal(String rotulo, String importe, boolean negrita, float tamano, float alto) {
            texto(rotulo, negrita, tamano, X_TOTALES, arriba);
            alineadoALaDerecha(importe, negrita, tamano, X_DERECHA - SANGRIA, arriba);
            arriba += alto;
        }

        /** Las observaciones de la cotización, si las hay. */
        private void observaciones() {
            if (!hayTexto(c.observaciones())) {
                return;
            }
            asegurar(TAMANO * INTERLINEADO * 3, false);
            texto("Observaciones", true, TAMANO, MARGEN, arriba);
            arriba += TAMANO * INTERLINEADO + 2f;
            parrafo(c.observaciones(), false, TAMANO, MARGEN, UTIL);
        }

        // ------------------------------------------------------------ los datos

        /** El nombre comercial de la empresa o, si no tiene, su razón social. */
        private String nombreDeLaEmpresa() {
            return hayTexto(empresa.nombreComercial()) ? empresa.nombreComercial() : empresa.razonSocial();
        }

        /** El tipo y número de documento de la empresa (por ejemplo, «NIT 900123456»). */
        private String identificacionDeLaEmpresa() {
            String tipo = empresa.tipoDocumento() == null ? "NIT" : empresa.tipoDocumento().name();
            return tipo + " " + empresa.nit();
        }

        /** La dirección y la ciudad de la empresa, unidas con coma; cualquiera de las dos puede faltar. */
        private String direccionDeLaEmpresa() {
            String direccion = hayTexto(empresa.direccion()) ? empresa.direccion().strip() : "";
            String ciudad = hayTexto(empresa.ciudad()) ? empresa.ciudad().strip() : "";
            if (direccion.isEmpty() || ciudad.isEmpty()) {
                return direccion + ciudad;
            }
            return direccion + ", " + ciudad;
        }

        /** Vigente no lleva marca; vencida, convertida o anulada la dicen en el encabezado. */
        private String marcaDelEstado() {
            return c.estado() == null || "VIGENTE".equals(c.estado()) ? null : c.estado();
        }

        /** La fecha en forma larga, por ejemplo «3 de diciembre de 2026». */
        private static String largo(LocalDate fecha) {
            return FECHA_LARGA.format(fecha);
        }

        /**
         * Lo que se muestra en la columna de impuesto de una línea: la tarifa si está gravada (con «INC» delante si es
         * de consumo) o el nombre de su tratamiento.
         */
        private static String textoDelIva(LineaDeCotizacion linea) {
            if ("GRAVADO".equals(linea.tratamientoIva())) {
                String tarifa = porcentaje(linea.tarifaIva() == null ? BigDecimal.ZERO : linea.tarifaIva()) + " %";
                return esInc(linea) ? "INC " + tarifa : tarifa;
            }
            if (linea.tratamientoIva() == null) {
                return "";
            }
            String texto = linea.tratamientoIva().replace('_', ' ').toLowerCase(Locale.ROOT);
            return texto.substring(0, 1).toUpperCase(Locale.ROOT) + texto.substring(1);
        }

        /** Si hay un texto con algo más que espacios. */
        private static boolean hayTexto(String texto) {
            return texto != null && !texto.isBlank();
        }

        // ------------------------------------------------------------ las piezas

        /** La página en la que se está componiendo (la última). */
        private List<Object> actual() {
            return paginas.get(paginas.size() - 1);
        }

        /** Deja el texto solo con caracteres que la fuente sabe dibujar. */
        private String l(String texto) {
            return limpiar(texto, fuente);
        }

        /** Coloca un texto en la página actual; uno vacío no se coloca. */
        private void texto(String texto, boolean negrita, float tamano, float x, float desdeArriba) {
            String limpio = l(texto);
            if (!limpio.isEmpty()) {
                actual().add(new Texto(limpio, negrita, tamano, x, desdeArriba));
            }
        }

        /** Coloca un texto de modo que termine en {@code xDerecha}. */
        private void alineadoALaDerecha(String texto, boolean negrita, float tamano, float xDerecha, float desdeArriba) {
            String limpio = l(texto);
            texto(limpio, negrita, tamano, xDerecha - ancho(limpio, fuente, tamano), desdeArriba);
        }

        /** Un renglón del encabezado a la derecha; devuelve dónde sigue. */
        private float alaDerecha(String texto, boolean negrita, float tamano, float desdeArriba) {
            alineadoALaDerecha(texto, negrita, tamano, X_DERECHA, desdeArriba);
            return desdeArriba + tamano * INTERLINEADO;
        }

        /** Un renglón de {@link #TAMANO} que empieza en el margen; devuelve dónde sigue. Un texto vacío no ocupa. */
        private float lineaSuelta(String texto, float desdeArriba) {
            if (!hayTexto(texto)) {
                return desdeArriba;
            }
            texto(texto, false, TAMANO, MARGEN, desdeArriba);
            return desdeArriba + TAMANO * INTERLINEADO;
        }

        /**
         * Una fecha o dato de la columna derecha de los datos. Si cabe, va entero en una sola pieza; si no (el
         * nombre de quien la elaboró puede ser largo), se parte en renglones que no pasan del margen derecho.
         */
        private float fecha(String texto, boolean negrita, float desdeArriba) {
            float y = desdeArriba;
            for (String renglon : renglones(l(texto), fuente, TAMANO, X_DERECHA - X_FECHAS)) {
                texto(renglon, negrita, TAMANO, X_FECHAS, y);
                y += TAMANO * INTERLINEADO;
            }
            return y;
        }

        /** Coloca una raya en la altura actual. */
        private void raya(float x1, float x2, float grosor) {
            actual().add(new Raya(x1, x2, arriba, grosor));
        }

        /** Un texto largo partido en renglones, que sigue en otra página si hace falta. */
        private void parrafo(String texto, boolean negrita, float tamano, float x, float anchoMaximo) {
            for (String renglon : renglones(l(texto), fuente, tamano, anchoMaximo)) {
                asegurar(tamano * INTERLINEADO, false);
                texto(renglon, negrita, tamano, x, arriba);
                arriba += tamano * INTERLINEADO;
            }
        }

        /** Si lo que sigue no cabe, abre otra página; si va dentro de la tabla, repite su encabezado. */
        private void asegurar(float altura, boolean enLaTabla) {
            if (arriba + altura <= LIMITE) {
                return;
            }
            paginas.add(new ArrayList<>());
            arriba = MARGEN;
            texto("Cotización " + c.numero(), true, TAMANO, MARGEN, arriba);
            if (marcaDelEstado() != null) {
                alineadoALaDerecha(marcaDelEstado(), true, TAMANO, X_DERECHA, arriba);
            }
            arriba += TAMANO * INTERLINEADO + 4f;
            raya(MARGEN, X_DERECHA, 0.5f);
            arriba += 10f;
            if (enLaTabla) {
                encabezadoDeTabla();
            }
        }

        // ------------------------------------------------------------ el dibujo

        /** Dibuja todas las páginas compuestas en el documento, con el pie «Página n de N». */
        void dibujar(PDDocument documento) throws IOException {
            int total = paginas.size();
            for (int i = 0; i < total; i++) {
                String pie = l("Página " + (i + 1) + " de " + total);
                float x = (ANCHO_PAGINA - ancho(pie, fuente, TAMANO_PEQUENO)) / 2;
                paginas.get(i).add(new Texto(pie, false, TAMANO_PEQUENO, x, ALTO_PAGINA - 36f));
            }
            // Una página PDF por cada página compuesta; cada pieza se dibuja según su tipo.
            for (List<Object> piezas : paginas) {
                PDPage pagina = new PDPage(PDRectangle.LETTER);
                documento.addPage(pagina);
                try (PDPageContentStream contenido = new PDPageContentStream(documento, pagina)) {
                    for (Object pieza : piezas) {
                        switch (pieza) {
                            case Relleno r -> {
                                contenido.setNonStrokingColor(r.gris());
                                contenido.addRect(r.x(), ALTO_PAGINA - r.arriba() - r.alto(), r.ancho(), r.alto());
                                contenido.fill();
                                contenido.setNonStrokingColor(0f);
                            }
                            case Raya r -> {
                                contenido.setStrokingColor(GRIS_DE_LA_RAYA);
                                contenido.setLineWidth(r.grosor());
                                contenido.moveTo(r.x1(), ALTO_PAGINA - r.arriba());
                                contenido.lineTo(r.x2(), ALTO_PAGINA - r.arriba());
                                contenido.stroke();
                                contenido.setStrokingColor(0f);
                            }
                            case Logo l -> contenido.drawImage(l.imagen(), l.x(), ALTO_PAGINA - l.arriba() - l.alto(),
                                    l.ancho(), l.alto());
                            case Texto t -> dibujarTexto(contenido, t);
                            default -> throw new IllegalStateException("Pieza desconocida: " + pieza);
                        }
                    }
                }
            }
        }

        /** La negrita es la misma fuente con trazo, como en el recibo: conserva el ancho de las letras. */
        private void dibujarTexto(PDPageContentStream contenido, Texto t) throws IOException {
            if (t.negrita()) {
                contenido.setRenderingMode(RenderingMode.FILL_STROKE);
                contenido.setLineWidth(t.tamano() * TRAZO_DE_NEGRITA);
            }
            contenido.beginText();
            contenido.setFont(fuente, t.tamano());
            contenido.newLineAtOffset(t.x(), ALTO_PAGINA - t.arriba() - t.tamano());
            contenido.showText(t.texto());
            contenido.endText();
            if (t.negrita()) {
                contenido.setRenderingMode(RenderingMode.FILL);
            }
        }
    }
}

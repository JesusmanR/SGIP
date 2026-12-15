package co.com.bspstore.sgip.logica.informes;

import co.com.bspstore.sgip.api.dto.InformeVentas.Fila;
import co.com.bspstore.sgip.api.dto.InformeVentas.Totales;
import co.com.bspstore.sgip.config.UsuarioAutenticado;
import co.com.bspstore.sgip.datos.RepositorioInformeVentas;
import co.com.bspstore.sgip.datos.RepositorioInformeVentas.Resumen;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * La forma del Excel de ventas netas según haya o no impuesto al consumo en el período: un negocio sin INC
 * recibe las columnas de siempre; con INC aparecen el total y la columna «Impuesto al consumo». No toca la
 * base: las cifras de verdad las prueba {@code InformeVentasConBaseTest}.
 */
class ServicioInformeVentasExcelTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-26T17:00:00Z"), ZoneOffset.UTC);
    private static final Periodo PERIODO = new Periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 26));

    private final RepositorioInformeVentas repositorio = mock(RepositorioInformeVentas.class);
    private final ServicioInformeVentas servicio = new ServicioInformeVentas(repositorio, RELOJ);

    private static BigDecimal p(long valor) {
        return BigDecimal.valueOf(valor);
    }

    @BeforeEach
    void entrarComoAdministradorDeLaEmpresa4() {
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(
                new UsuarioAutenticado(7, "ana@tienda.co", "ADMINISTRADOR", 4), null, List.of()));
        SecurityContextHolder.setContext(contexto);
    }

    @AfterEach
    void salir() {
        SecurityContextHolder.clearContext();
    }

    /** Un período con una sola fila, cuyos totales son los de esa fila. */
    @SuppressWarnings("unchecked")
    private void conUnaFila(long iva, long inc) {
        long vendido = 20_000 - 2_000 + iva + inc;
        Totales t = new Totales(2, 0, p(20_000), p(2_000), p(iva), p(inc), p(vendido), p(0), p(vendido));
        Fila f = new Fila(11, "Tornillo M6", 2, 0, p(20_000), p(2_000), p(iva), p(inc), p(vendido), p(0), p(vendido));
        when(repositorio.resumen(eq(4), eq(PERIODO), eq(Agrupacion.PRODUCTO))).thenReturn(new Resumen(t, 1));
        doAnswer(llamada -> {
            ((Consumer<Fila>) llamada.getArgument(3)).accept(f);
            return null;
        }).when(repositorio).recorrer(eq(4), eq(PERIODO), eq(Agrupacion.PRODUCTO), any());
    }

    private record Hoja(Map<String, Row> porEtiqueta, List<String> encabezados, List<Row> filas) {
    }

    private Hoja escribir() throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        servicio.escribirExcel(PERIODO, Agrupacion.PRODUCTO, salida);
        DataFormatter texto = new DataFormatter();
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(salida.toByteArray()))) {
            Map<String, Row> porEtiqueta = new HashMap<>();
            List<String> encabezados = new ArrayList<>();
            List<Row> filas = new ArrayList<>();
            boolean enTabla = false;
            for (Row fila : libro.getSheetAt(0)) {
                String primera = fila.getCell(0) == null ? null : texto.formatCellValue(fila.getCell(0));
                if (enTabla) {
                    filas.add(fila);
                } else if ("Producto".equals(primera) && "Vendidas".equals(texto.formatCellValue(fila.getCell(1)))) {
                    enTabla = true;
                    fila.forEach(c -> encabezados.add(texto.formatCellValue(c)));
                } else if (primera != null && !primera.isBlank()) {
                    porEtiqueta.put(primera, fila);
                }
            }
            return new Hoja(porEtiqueta, encabezados, filas);
        }
    }

    @Test
    void sinImpuestoAlConsumoElExcelTieneLasColumnasDeSiempre() throws IOException {
        conUnaFila(3_420, 0);

        Hoja hoja = escribir();

        assertFalse(hoja.porEtiqueta().containsKey("Impuesto al consumo"), hoja.porEtiqueta().keySet().toString());
        assertEquals(3_420, hoja.porEtiqueta().get("IVA").getCell(1).getNumericCellValue(), 0.001);
        assertEquals(List.of("Producto", "Vendidas", "Devueltas", "Subtotal", "Descuentos", "IVA",
                "Vendido", "Devoluciones", "Neto"), hoja.encabezados());
        Row fila = hoja.filas().get(0);
        assertEquals(3_420, fila.getCell(5).getNumericCellValue(), 0.001);
        assertEquals(21_420, fila.getCell(6).getNumericCellValue(), 0.001);
        assertEquals(21_420, fila.getCell(8).getNumericCellValue(), 0.001, "el neto vuelve a la columna 8");
    }

    @Test
    void conImpuestoAlConsumoApareceElTotalYLaColumnaDespuesDelIva() throws IOException {
        conUnaFila(1_710, 720);

        Hoja hoja = escribir();

        assertEquals(720, hoja.porEtiqueta().get("Impuesto al consumo").getCell(1).getNumericCellValue(), 0.001);
        assertEquals(20_430, hoja.porEtiqueta().get("Vendido (con impuestos)").getCell(1).getNumericCellValue(), 0.001);
        assertEquals(List.of("Producto", "Vendidas", "Devueltas", "Subtotal", "Descuentos", "IVA",
                "Impuesto al consumo", "Vendido", "Devoluciones", "Neto"), hoja.encabezados());
        Row fila = hoja.filas().get(0);
        assertEquals(720, fila.getCell(6).getNumericCellValue(), 0.001);
        assertEquals(20_430, fila.getCell(9).getNumericCellValue(), 0.001);
    }
}

package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.InformeSinMovimiento;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.logica.informes.Periodo;
import co.com.bspstore.sgip.logica.informes.PeriodoInvalidoException;
import co.com.bspstore.sgip.logica.informes.ServicioInformeSinMovimiento;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.modelo.Categoria;
import co.com.bspstore.sgip.util.Hoy;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Los productos sin movimiento (RF-58) contra el esquema real: quién entra (activo, con existencia, sin
 * egreso en el período), la última venta, el orden, el tope de la página, el aislamiento por empresa, cuántas
 * consultas cuesta y que el Excel trae las mismas cifras.
 *
 * Los productos se insertan directo y sus egresos con la fecha que cada prueba necesita: lo que se prueba es
 * la lectura, no la venta. Que de verdad solo la venta escribe egresos lo protege
 * {@link #soloLaVentaEscribeEgreso}. Crea sus empresas y las borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class InformeSinMovimientoConBaseTest {

    @Autowired ServicioInformeSinMovimiento informe;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired ServicioVentas ventas;
    @Autowired RepositorioClientes clientes;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired Clock reloj;
    @MockitoSpyBean JdbcClient jdbc;

    private final List<EmpresaDePrueba> empresasCreadas = new ArrayList<>();
    private final List<CajaDePrueba> cajasCreadas = new ArrayList<>();
    private EmpresaDePrueba empresa;
    private LocalDate hoy;
    private int siguiente;

    @BeforeEach
    void prepararDatosPropios() {
        empresa = nuevaEmpresa("Sin movimiento");
        empresa.entrar();
        hoy = Hoy.de(reloj);
    }

    @AfterEach
    void borrarLoQueCreo() {
        // Cada borrado va aparte: si uno falla, los demás se intentan igual y el primer error sale al final.
        RuntimeException primero = null;
        for (EmpresaDePrueba creada : empresasCreadas) {
            try {
                creada.borrar(jdbc);
            } catch (RuntimeException e) {
                primero = primero == null ? e : primero;
            }
        }
        for (CajaDePrueba creada : cajasCreadas) {
            try {
                creada.borrar();
            } catch (RuntimeException e) {
                primero = primero == null ? e : primero;
            }
        }
        if (primero != null) {
            throw primero;
        }
    }

    private EmpresaDePrueba nuevaEmpresa(String nombre) {
        EmpresaDePrueba creada = EmpresaDePrueba.crear(nombre, plataforma, jdbc, categorias, proveedores);
        empresasCreadas.add(creada);
        return creada;
    }

    private Integer producto(EmpresaDePrueba de, Integer categoriaId, String nombre, int costo, int existencia) {
        String codigo = "S%03d-%s".formatted(siguiente++, de.marca);
        jdbc.sql("""
                INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku, nombre, costo, existencia)
                VALUES (:e, :c, :p, :codigo, :codigo, :nombre, :costo, :existencia)
                """)
                .param("e", de.empresaId).param("c", categoriaId).param("p", de.proveedorId)
                .param("codigo", codigo).param("nombre", nombre)
                .param("costo", costo).param("existencia", existencia).update();
        return jdbc.sql("SELECT producto_id FROM productos WHERE empresa_id = :e AND codigo = :codigo")
                .param("e", de.empresaId).param("codigo", codigo).query(Integer.class).single();
    }

    private Integer producto(String nombre, int costo, int existencia) {
        return producto(empresa, empresa.categoriaId, nombre, costo, existencia);
    }

    /** Un movimiento de inventario con su fecha; el documento es ficticio y no es el de ninguna venta. */
    private void movimiento(EmpresaDePrueba de, Integer productoId, String tipo, LocalDateTime fecha) {
        boolean sale = "EGRESO".equals(tipo);
        jdbc.sql("""
                INSERT INTO movimientos_inventario (empresa_id, producto_id, usuario_id, tipo, cantidad,
                                                    existencia_anterior, existencia_posterior, documento, fecha)
                VALUES (:e, :p, :u, :tipo, 1, :anterior, :posterior, 'SIN-VENTA', :fecha)
                """)
                .param("e", de.empresaId).param("p", productoId).param("u", de.usuarioId).param("tipo", tipo)
                .param("anterior", sale ? 6 : 5).param("posterior", sale ? 5 : 6).param("fecha", fecha).update();
    }

    private void egreso(Integer productoId, LocalDateTime fecha) {
        movimiento(empresa, productoId, "EGRESO", fecha);
    }

    private LocalDateTime haceDias(int dias) {
        return hoy.minusDays(dias).atTime(10, 0);
    }

    private void desactivar(Integer productoId) {
        jdbc.sql("UPDATE productos SET activo = 0 WHERE empresa_id = :e AND producto_id = :id")
                .param("e", empresa.empresaId).param("id", productoId).update();
    }

    private InformeSinMovimiento todo() {
        return informe.pagina(informe.periodo(null, null), null, 0, 200);
    }

    private static void igual(String esperado, BigDecimal real, String que) {
        assertTrue(new BigDecimal(esperado).compareTo(real) == 0, que + ": esperaba " + esperado + " y fue " + real);
    }

    private static List<Integer> ids(InformeSinMovimiento resultado) {
        return resultado.filas().stream().map(InformeSinMovimiento.Fila::productoId).toList();
    }

    // ------------------------------------------------------------------------------ quién entra

    @Test
    void vendidoHace100DiasApareceConUltimaVenta() {
        Integer arroz = producto("Arroz", 1000, 10);
        egreso(arroz, haceDias(100));

        InformeSinMovimiento resultado = todo();

        assertEquals(List.of(arroz), ids(resultado));
        assertEquals(haceDias(100), resultado.filas().get(0).ultimaVenta(), "la última venta del producto");
    }

    @Test
    void vendidoHace10DiasNoAparece() {
        Integer vendido = producto("Vendido hace poco", 1000, 10);
        egreso(vendido, haceDias(10));
        Integer quieto = producto("Quieto", 1000, 10);

        InformeSinMovimiento resultado = todo();

        assertEquals(List.of(quieto), ids(resultado));
        assertEquals(1, resultado.referencias(), "los totales tampoco lo cuentan");
    }

    @Test
    void existenciaCeroNoAparece() {
        producto("En cero", 1000, 0);
        producto("Vendido sin existencia", 1000, -3);
        Integer conExistencia = producto("Con existencia", 1000, 1);

        assertEquals(List.of(conExistencia), ids(todo()));
    }

    @Test
    void inactivoNoAparece() {
        producto("Activo", 1000, 5);
        Integer retirado = producto("Retirado", 1000, 5);
        desactivar(retirado);

        InformeSinMovimiento resultado = todo();

        assertEquals(1, resultado.filas().size());
        assertFalse(ids(resultado).contains(retirado));
        assertEquals(1, resultado.referencias());
    }

    @Test
    void nuncaVendido() {
        Integer nuevo = producto("Nunca vendido", 1000, 5);

        InformeSinMovimiento resultado = todo();

        assertEquals(List.of(nuevo), ids(resultado));
        assertNull(resultado.filas().get(0).ultimaVenta(), "la pantalla muestra «Nunca»");
    }

    @Test
    void soloElEgresoCuentaComoVenta() {
        Integer producto = producto("Con otros movimientos", 1000, 5);
        movimiento(empresa, producto, "INGRESO", haceDias(5));
        movimiento(empresa, producto, "DEVOLUCION", haceDias(4));

        InformeSinMovimiento resultado = todo();

        assertEquals(List.of(producto), ids(resultado), "un ingreso o una devolución no es una venta");
        assertNull(resultado.filas().get(0).ultimaVenta(), "y no son «última venta»");
    }

    // --------------------------------------------------------------------------- el período

    @Test
    void porOmision90Dias() {
        Periodo periodo = informe.periodo(null, null);

        assertEquals(new Periodo(hoy.minusDays(90), hoy), periodo);
        assertEquals(periodo, todo().periodo(), "la respuesta dice qué período usó");
    }

    @Test
    void losExtremosDelPeriodoSeCuentanComoSemiabierto() {
        Periodo periodo = new Periodo(hoy.minusDays(90), hoy);
        Integer alInicio = producto("Vendido a medianoche del primer día", 1000, 1);
        egreso(alInicio, periodo.inicio());
        Integer antesDelInicio = producto("Vendido un segundo antes", 1000, 1);
        egreso(antesDelInicio, periodo.inicio().minusSeconds(1));
        Integer alFinal = producto("Vendido a las 23:59:59 del último día", 1000, 1);
        egreso(alFinal, periodo.fin().minusSeconds(1));
        Integer despuesDelFinal = producto("Vendido a medianoche siguiente", 1000, 1);
        egreso(despuesDelFinal, periodo.fin());

        List<Integer> sinMovimiento = ids(informe.pagina(periodo, null, 0, 200));

        assertTrue(sinMovimiento.contains(antesDelInicio), "un segundo antes del primer día no cuenta");
        assertTrue(sinMovimiento.contains(despuesDelFinal), "la medianoche siguiente al último día no cuenta");
        assertFalse(sinMovimiento.contains(alInicio), "las 00:00 del primer día cuentan");
        assertFalse(sinMovimiento.contains(alFinal), "hasta las 23:59:59 del último día cuentan");
    }

    @Test
    void unPeriodoDeUnDiaIncluyeLasVentasDeHoyHastaLasUltimasHoras() {
        Integer vendidoTarde = producto("Vendido hoy por la noche", 1000, 1);
        egreso(vendidoTarde, hoy.atTime(23, 59, 59));
        Integer quieto = producto("Quieto", 1000, 1);

        Periodo hoyNomas = informe.periodo(hoy.toString(), hoy.toString());
        InformeSinMovimiento resultado = informe.pagina(hoyNomas, null, 0, 50);

        assertEquals(List.of(quieto), ids(resultado));
    }

    @Test
    void laUltimaVentaNoTieneLimiteDeFecha() {
        Integer producto = producto("Vendido dos veces", 1000, 5);
        egreso(producto, haceDias(300));
        egreso(producto, haceDias(100));
        // Un período pasado: la última venta (hace 100 días) es posterior a él, y aun así es la que se muestra.
        Periodo pasado = new Periodo(hoy.minusDays(250), hoy.minusDays(200));

        InformeSinMovimiento resultado = informe.pagina(pasado, null, 0, 50);

        assertEquals(List.of(producto), ids(resultado));
        assertEquals(haceDias(100), resultado.filas().get(0).ultimaVenta());
    }

    @Test
    void elPeriodoDelServicioRechazaLoQueNoSirve() {
        assertThrows(PeriodoInvalidoException.class, () -> informe.periodo("2026-11-20", "2026-11-10"));
        assertThrows(PeriodoInvalidoException.class, () -> informe.periodo("ayer", null));
        assertThrows(PeriodoInvalidoException.class, () -> informe.periodo("2025-01-01", "2026-11-10"));
    }

    // -------------------------------------------------------------------- los totales y la tabla

    @Test
    void totalesDeTodoLoQuePasaElFiltroYNoSoloDeLaPagina() {
        producto("Uno", 1000, 10);   // 10000
        producto("Dos", 500, 4);     //  2000
        producto("Tres", 250, 8);    //  2000

        InformeSinMovimiento pagina = informe.pagina(informe.periodo(null, null), null, 0, 1);

        assertEquals(1, pagina.filas().size());
        assertEquals(3, pagina.referencias());
        igual("14000", pagina.capital(), "capital inmovilizado de las tres");
        assertEquals(3, pagina.totalFilas());
    }

    @Test
    void sinNingunProductoDaCeros() {
        InformeSinMovimiento resultado = todo();

        assertEquals(0, resultado.referencias());
        igual("0", resultado.capital(), "capital");
        assertTrue(resultado.filas().isEmpty());
        assertEquals(0, resultado.totalFilas());
    }

    @Test
    void ordenPorCapital() {
        Integer pequeno = producto("Pequeño", 1000, 1);                   //  1000
        Integer primeroDelEmpate = producto("Empate uno", 1000, 5);        //  5000
        Integer segundoDelEmpate = producto("Empate dos", 500, 10);        //  5000
        Integer grande = producto("Grande", 1000, 20);                     // 20000

        InformeSinMovimiento resultado = todo();

        assertEquals(List.of(grande, primeroDelEmpate, segundoDelEmpate, pequeno), ids(resultado),
                "de mayor a menor capital; a igual capital, el de menor id primero");
        igual("20000", resultado.filas().get(0).capital(), "existencia por costo");
        igual("1000", resultado.filas().get(0).costo(), "costo");
        assertEquals(20, resultado.filas().get(0).existencia());
    }

    @Test
    void laPaginaTrae200ComoMaximo() {
        for (int i = 0; i < 205; i++) {
            producto("Masivo " + i, 1000, 1);
        }
        Periodo periodo = informe.periodo(null, null);

        InformeSinMovimiento primera = informe.pagina(periodo, null, 0, 500);

        assertEquals(200, primera.filas().size(), "con tamano=500 se usan 200");
        assertEquals(205, primera.totalFilas());
        assertEquals(5, informe.pagina(periodo, null, 1, 500).filas().size(), "la segunda página trae el resto");
        assertEquals(50, informe.pagina(periodo, null, 0, 0).filas().size(), "sin tamaño válido, 50");
    }

    @Test
    void filtraPorCategoria() {
        Integer otraCategoria = categorias.save(new Categoria(empresa.empresaId, "Otra", null)).getId();
        Integer deLaPrueba = producto("De la categoría de la prueba", 1000, 2);
        Integer deLaOtra = producto(empresa, otraCategoria, "De la otra categoría", 1000, 3);

        InformeSinMovimiento filtrado = informe.pagina(informe.periodo(null, null), otraCategoria, 0, 50);

        assertEquals(List.of(deLaOtra), ids(filtrado));
        assertEquals(1, filtrado.referencias(), "los totales respetan la categoría");
        igual("3000", filtrado.capital(), "capital de la categoría");
        assertEquals(2, todo().referencias(), "sin filtro entran las dos");
        assertTrue(ids(todo()).contains(deLaPrueba));
    }

    @Test
    void otraEmpresaNoAparece() {
        EmpresaDePrueba otra = nuevaEmpresa("Sin movimiento ajeno");
        producto(otra, otra.categoriaId, "Producto ajeno", 1000, 50);
        Integer vendidoAjeno = producto(otra, otra.categoriaId, "Vendido ajeno", 1000, 50);
        movimiento(otra, vendidoAjeno, "EGRESO", haceDias(100));
        Integer propio = producto("Producto propio", 1000, 2);

        InformeSinMovimiento resultado = todo();

        assertEquals(List.of(propio), ids(resultado));
        assertEquals(1, resultado.referencias());
        igual("2000", resultado.capital(), "capital propio");
    }

    // ---------------------------------------------------------------------------- las consultas

    @Test
    void consultasConstantes() {
        for (int i = 0; i < 5; i++) {
            Integer p = producto("Pocos " + i, 1000, 1 + i);
            egreso(p, haceDias(120 + i));
        }
        long conCinco = consultasDeLaPagina();

        for (int i = 0; i < 55; i++) {
            Integer p = producto("Muchos " + i, 1000, 1);
            egreso(p, haceDias(130));
        }
        long conSesenta = consultasDeLaPagina();

        assertEquals(conCinco, conSesenta, "el número de consultas no puede depender de cuántos productos haya");
        assertTrue(conSesenta <= 3, "totales, página y última venta de la página: fueron " + conSesenta);
    }

    private long consultasDeLaPagina() {
        Periodo periodo = informe.periodo(null, null);
        Mockito.clearInvocations(jdbc);
        InformeSinMovimiento resultado = informe.pagina(periodo, null, 0, 50);
        assertFalse(resultado.filas().isEmpty());
        return Mockito.mockingDetails(jdbc).getInvocations().stream()
                .filter(llamada -> llamada.getMethod().getName().equals("sql"))
                .count();
    }

    // ----------------------------------------------------------------- la regla del §5.2 (egreso)

    /**
     * El informe lee «se vendió» como «tiene un EGRESO», porque hoy el kárdex solo recibe un egreso de una
     * venta (§5.2 del diseño). Si mañana otra cosa escribe egresos (un ajuste, una merma), la regla deja de
     * ser cierta y esta prueba falla: todo egreso de la empresa de la prueba tiene que llevar como
     * {@code documento} el consecutivo de una venta de su misma empresa. Se acota a esa empresa, que la prueba crea y
     * borra: una base reutilizada con un egreso suelto de una corrida anterior no la deja en rojo para siempre.
     * Que ninguna otra parte del código escriba egresos lo vigila {@code EgresoSoloDeLaVentaTest}, sin base.
     *
     * Hace una venta de verdad por el camino de la caja, para que la prueba mire un egreso real y no una base
     * vacía, y confirma que el informe la ve como vendida. Después planta un egreso suelto para comprobar que
     * la consulta que vigila la regla sí lo detecta. Nació verde: es una guarda, no un rojo.
     */
    @Test
    void soloLaVentaEscribeEgreso() {
        CajaDePrueba caja = CajaDePrueba.crear("Egreso", jdbc, plataforma, categorias, proveedores, clientes);
        cajasCreadas.add(caja);
        caja.abrirTurno(caja.administradorId);
        caja.entrarComoAdministrador();
        Integer producto = caja.producto("A", 10, "10000");

        ventas.registrar(new SolicitudVenta(UUID.randomUUID(), null,
                List.of(new LineaSolicitada(producto, null, 2, null, null)), null,
                List.of(new PagoSolicitado(caja.efectivoId, new BigDecimal("20000"), null, null)),
                null, null, null));

        assertEquals(1, caja.movimientosDe(producto, "EGRESO"), "la venta dejó su egreso");
        assertEquals(0, egresosQueNoSonDeUnaVenta(caja.empresa.empresaId), "hay un EGRESO que no es de una venta: revisar el §5.2");
        assertFalse(ids(informe.pagina(informe.periodo(null, null), null, 0, 50)).contains(producto),
                "el producto que acaba de venderse no está sin movimiento");

        // La guarda no es vacua: un egreso suelto sí se detecta.
        movimiento(caja.empresa, producto, "EGRESO", haceDias(1));
        assertEquals(1, egresosQueNoSonDeUnaVenta(caja.empresa.empresaId), "la consulta no detecta un egreso sin venta");
    }

    /** Los egresos de la empresa cuyo documento no es el consecutivo de una venta de la misma empresa. */
    private long egresosQueNoSonDeUnaVenta(Integer empresaId) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM movimientos_inventario m
                         WHERE m.empresa_id = :e AND m.tipo = 'EGRESO'
                           AND NOT EXISTS (SELECT 1 FROM ventas v
                                            WHERE v.empresa_id = m.empresa_id AND v.consecutivo = m.documento)
                        """)
                .param("e", empresaId)
                .query(Long.class).single();
    }

    // -------------------------------------------------------------------------------- el Excel

    @Test
    void excel() throws IOException {
        Integer arroz = producto("Arroz", 1000, 10);
        egreso(arroz, haceDias(100));
        producto("=SUMA(1+1)", 500, 4);
        egreso(producto("Vendido hace poco", 1000, 3), haceDias(5));
        InformeSinMovimiento pantalla = todo();
        Periodo periodo = pantalla.periodo();

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(periodo, null, salida);

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(salida.toByteArray()))) {
            Map<String, Row> porEtiqueta = new HashMap<>();
            List<Row> filasDeLaTabla = new ArrayList<>();
            List<String> encabezados = new ArrayList<>();
            boolean enTabla = false;
            for (Row fila : libro.getSheetAt(0)) {
                String primera = texto(fila.getCell(0));
                if (enTabla) {
                    filasDeLaTabla.add(fila);
                } else if ("Código".equals(primera)) {
                    enTabla = true;
                    fila.forEach(c -> encabezados.add(texto(c)));
                } else if (primera != null) {
                    porEtiqueta.put(primera, fila);
                }
            }
            assertEquals(periodo.desde().toString(), texto(porEtiqueta.get("Desde").getCell(1)));
            assertEquals(periodo.hasta().toString(), texto(porEtiqueta.get("Hasta").getCell(1)));
            assertEquals("Todas", texto(porEtiqueta.get("Categoría").getCell(1)));
            assertEquals(pantalla.referencias(), numero(porEtiqueta, "Referencias sin movimiento"));
            assertEquals(pantalla.capital().doubleValue(), numero(porEtiqueta, "Capital inmovilizado"), 0.001);
            assertEquals("\"$\"#,##0", porEtiqueta.get("Capital inmovilizado").getCell(1).getCellStyle()
                    .getDataFormatString(), "el capital va en pesos");
            assertEquals(List.of("Código", "Producto", "Existencia", "Costo", "Capital", "Última venta"),
                    encabezados);
            assertEquals(pantalla.totalFilas(), filasDeLaTabla.size(), "la tabla completa, sin paginar");

            Row deLaFormula = filasDeLaTabla.stream()
                    .filter(f -> "=SUMA(1+1)".equals(texto(f.getCell(1)))).findFirst()
                    .orElseThrow(() -> new AssertionError("el nombre que empieza por = debe quedar como texto"));
            assertEquals(CellType.STRING, deLaFormula.getCell(1).getCellType());
            assertTrue(deLaFormula.getCell(1).getCellStyle().getQuotePrefixed());
            assertEquals("Nunca", texto(deLaFormula.getCell(5)), "sin venta, la celda dice «Nunca»");
            assertEquals("#,##0", deLaFormula.getCell(2).getCellStyle().getDataFormatString(), "unidades");
            assertEquals("\"$\"#,##0", deLaFormula.getCell(3).getCellStyle().getDataFormatString(), "costo en pesos");
            assertEquals("\"$\"#,##0", deLaFormula.getCell(4).getCellStyle().getDataFormatString(), "capital en pesos");

            Row deArroz = filasDeLaTabla.stream()
                    .filter(f -> "Arroz".equals(texto(f.getCell(1)))).findFirst().orElseThrow();
            assertEquals(CellType.NUMERIC, deArroz.getCell(5).getCellType(), "la última venta es una fecha");
            assertEquals(haceDias(100), deArroz.getCell(5).getLocalDateTimeCellValue());
            assertEquals(10000, deArroz.getCell(4).getNumericCellValue(), 0.001);
        }
    }

    /**
     * Con más de una pantalla de SXSSF (100 filas en memoria) y datos de otra empresa de por medio, las filas
     * son exactamente las propias, en el orden de la pantalla: ninguna se pierde al vaciar a disco y ninguna
     * ajena se cuela.
     */
    @Test
    void elExcelTraeSoloLasReferenciasPropiasConMasDeCienFilas() throws IOException {
        for (int i = 0; i < 205; i++) {
            producto("Propio " + i, 1000, 1 + i % 7);
        }
        EmpresaDePrueba otra = nuevaEmpresa("Sin movimiento ajeno del Excel");
        for (int i = 0; i < 10; i++) {
            producto(otra, otra.categoriaId, "Ajeno " + i, 1000, 5);
        }
        InformeSinMovimiento pantalla = informe.pagina(informe.periodo(null, null), null, 0, 200);
        List<String> delOrdenDeLaPantalla = new ArrayList<>(pantalla.filas().stream()
                .map(InformeSinMovimiento.Fila::codigo).toList());
        delOrdenDeLaPantalla.addAll(informe.pagina(pantalla.periodo(), null, 1, 200).filas().stream()
                .map(InformeSinMovimiento.Fila::codigo).toList());

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(pantalla.periodo(), null, salida);

        List<String> delExcel = new ArrayList<>();
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(salida.toByteArray()))) {
            boolean enTabla = false;
            for (Row fila : libro.getSheetAt(0)) {
                if (enTabla) {
                    delExcel.add(texto(fila.getCell(0)));
                } else if ("Código".equals(texto(fila.getCell(0)))) {
                    enTabla = true;
                }
            }
        }
        assertEquals(205, delExcel.size(), "ni una menos ni una más");
        assertEquals(delOrdenDeLaPantalla, delExcel, "las mismas, en el mismo orden");
        assertTrue(delExcel.stream().noneMatch(c -> c.endsWith(otra.marca)), "ningún código ajeno");
    }

    @Test
    void elExcelDiceLaCategoriaYRespetaElFiltro() throws IOException {
        Integer otraCategoria = categorias.save(new Categoria(empresa.empresaId, "Bebidas", null)).getId();
        producto("De la categoría de la prueba", 1000, 2);
        producto(empresa, otraCategoria, "Gaseosa", 1000, 3);

        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        informe.escribirExcel(informe.periodo(null, null), otraCategoria, salida);

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(salida.toByteArray()))) {
            List<String> productos = new ArrayList<>();
            String categoria = null;
            boolean enTabla = false;
            for (Row fila : libro.getSheetAt(0)) {
                if (enTabla) {
                    productos.add(texto(fila.getCell(1)));
                } else if ("Código".equals(texto(fila.getCell(0)))) {
                    enTabla = true;
                } else if ("Categoría".equals(texto(fila.getCell(0)))) {
                    categoria = texto(fila.getCell(1));
                }
            }
            assertEquals("Bebidas", categoria);
            assertEquals(List.of("Gaseosa"), productos);
        }
    }

    @Test
    void elExcelSeLlamaComoElInformeYElPeriodo() {
        Periodo periodo = new Periodo(LocalDate.of(2026, 8, 28), LocalDate.of(2026, 11, 26));

        assertEquals("informe-sin-movimiento-2026-08-28-2026-11-26.xlsx", informe.nombreDeArchivo(periodo));
    }

    private static String texto(Cell celda) {
        return celda != null && celda.getCellType() == CellType.STRING ? celda.getStringCellValue() : null;
    }

    private static double numero(Map<String, Row> filas, String etiqueta) {
        Row fila = filas.get(etiqueta);
        assertTrue(fila != null, "falta la fila «" + etiqueta + "» en el Excel");
        return fila.getCell(1).getNumericCellValue();
    }
}

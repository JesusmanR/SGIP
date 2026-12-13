package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.Domicilio;
import co.com.bspstore.sgip.api.dto.LineaSolicitada;
import co.com.bspstore.sgip.api.dto.PagoSolicitado;
import co.com.bspstore.sgip.api.dto.SolicitudVenta;
import co.com.bspstore.sgip.logica.ExistenciaInsuficienteException;
import co.com.bspstore.sgip.logica.PlanNoIncluyeException;
import co.com.bspstore.sgip.logica.ResultadoDeVenta;
import co.com.bspstore.sgip.logica.ServicioVentas;
import co.com.bspstore.sgip.modelo.Funcion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lo que la venta no deja crear según el plan (spec de planes y límites, §4.3) contra la base real: los
 * domicilios y, sin la función de encargos, que un encargo se trate como una venta común y falle con el error
 * de existencia de siempre. La lógica de la fachada está en {@code ServicioVentasTest}; aquí se prueba lo que
 * solo el registrador sabe (la existencia) y el reenvío idempotente de una venta que ya existe.
 *
 * Crea su empresa y la borra al terminar.
 */
@Tag("conBase")
@SpringBootTest
class PlanesDeVentaConBaseTest {

    private static final Domicilio ENTREGA = new Domicilio("Calle 1 # 2-3", "Cali", "3001112233", "Ana Pérez", false);

    @Autowired ServicioVentas ventas;
    @Autowired RepositorioPlataforma plataforma;
    @Autowired CategoriaRepositorio categorias;
    @Autowired ProveedorRepositorio proveedores;
    @Autowired RepositorioClientes clientes;
    @Autowired JdbcClient jdbc;

    private CajaDePrueba caja;

    @BeforeEach
    void prepararDatosPropios() {
        caja = CajaDePrueba.crear("Planes de venta", jdbc, plataforma, categorias, proveedores, clientes);
        caja.abrirTurno(caja.administradorId);
        caja.entrarComoAdministrador();
    }

    @AfterEach
    void borrarLoQueCreo() {
        if (caja != null) {
            caja.borrar();
        }
    }

    private PagoSolicitado efectivo(String monto) {
        return new PagoSolicitado(caja.efectivoId, new BigDecimal(monto), null, null);
    }

    private SolicitudVenta conDomicilio(UUID clave, Integer producto) {
        return new SolicitudVenta(clave, caja.clienteId,
                List.of(new LineaSolicitada(producto, null, 1, null, null)), null,
                List.of(efectivo("10000")), null, null, ENTREGA);
    }

    private SolicitudVenta conEncargo(Integer producto, int cantidad) {
        return new SolicitudVenta(UUID.randomUUID(), caja.clienteId,
                List.of(new LineaSolicitada(producto, null, cantidad, null, LocalDate.now().plusDays(7))), null,
                List.of(efectivo(String.valueOf(10000 * cantidad))), "No había existencia", null, null);
    }

    @Test
    void conEmprendeUnDomicilioEs403YNoSeGuardaNada() {
        Integer producto = caja.producto("A", 5, "10000");
        caja.empresa.conPlan(jdbc, "EMPRENDE");

        PlanNoIncluyeException e = assertThrows(PlanNoIncluyeException.class,
                () -> ventas.procesar(conDomicilio(UUID.randomUUID(), producto)));

        assertEquals(Funcion.DOMICILIOS, e.funcion());
        assertEquals(0, caja.cuantas("ventas"));
        assertEquals(5, caja.existencia(producto));
    }

    @Test
    void conEmprendeUnEncargoFallaConElErrorDeExistenciaDeSiempreYNoDescuentaNada() {
        Integer producto = caja.producto("A", 1, "10000");
        caja.empresa.conPlan(jdbc, "EMPRENDE");

        ExistenciaInsuficienteException e = assertThrows(ExistenciaInsuficienteException.class,
                () -> ventas.procesar(conEncargo(producto, 3)));

        assertEquals("No hay existencia suficiente de Producto A.", e.getMessage());
        assertEquals(1, caja.existencia(producto));
        assertEquals(0, caja.cuantas("ventas"));
    }

    @Test
    void conEmprendeUnaFechaDeEntregaConExistenciaSuficienteNoEsUnEncargoYSePasa() {
        Integer producto = caja.producto("A", 5, "10000");
        caja.empresa.conPlan(jdbc, "EMPRENDE");

        ResultadoDeVenta r = ventas.procesar(conEncargo(producto, 2));

        assertEquals(false, r.yaExistia());
        assertEquals(3, caja.existencia(producto));
    }

    @Test
    void conCreceElMismoEncargoSiSeAdmiteYLaExistenciaQuedaEnNegativo() {
        Integer producto = caja.producto("A", 1, "10000");
        caja.empresa.conPlan(jdbc, "CRECE");

        ResultadoDeVenta r = ventas.procesar(conEncargo(producto, 3));

        assertEquals(false, r.yaExistia());
        assertEquals(-2, caja.existencia(producto), "se vende lo que había y 2 quedan debiéndose");
    }

    /** Review Focus 2: la venta con domicilio que ya existe se devuelve aunque el plan haya bajado después. */
    @Test
    void elReenvioDeUnDomicilioYaRegistradoDevuelveLaVentaAunqueElPlanHayaBajado() {
        Integer producto = caja.producto("A", 5, "10000");
        UUID clave = UUID.randomUUID();
        caja.empresa.conPlan(jdbc, "CRECE");
        ResultadoDeVenta primera = ventas.procesar(conDomicilio(clave, producto));
        caja.empresa.conPlan(jdbc, "EMPRENDE");

        ResultadoDeVenta reenvio = ventas.procesar(conDomicilio(clave, producto));

        assertTrue(reenvio.yaExistia());
        assertEquals(primera.venta().id(), reenvio.venta().id());
        assertEquals(4, caja.existencia(producto), "no se descontó otra vez");
        // Una venta nueva con domicilio, en cambio, ya no se puede.
        assertThrows(PlanNoIncluyeException.class, () -> ventas.procesar(conDomicilio(UUID.randomUUID(), producto)));
    }
}

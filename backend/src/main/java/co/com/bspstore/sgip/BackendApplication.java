package co.com.bspstore.sgip;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Punto de arranque del backend de SGIP (Sistema de Gestión de Inventario de Productos, que Black Steel Parts
 * opera como servicio para pequeños comercios).
 *
 * {@code @SpringBootApplication} hace que Spring escanee este paquete y los de abajo, cree los componentes
 * ({@code @Component}, {@code @Service}, {@code @RestController}...) y configure Tomcat, la conexión a MySQL y Flyway.
 * El código se reparte en capas, cada una en su subpaquete, y una petición del navegador las recorre en este orden:
 * <ol>
 *   <li>{@code config}: filtros de seguridad y configuración. Identifican al usuario y su empresa antes de llegar a
 *       cualquier controlador.</li>
 *   <li>{@code api}: controladores REST y DTO. Reciben el JSON, lo validan y delegan; traducen los errores con
 *       {@code ManejadorErrores}.</li>
 *   <li>{@code logica}: servicios con las reglas de negocio y las transacciones.</li>
 *   <li>{@code datos}: repositorios (Spring Data y SQL con {@code JdbcClient}) que hablan con MySQL.</li>
 *   <li>{@code modelo}: entidades JPA y enums que representan las tablas.</li>
 *   <li>{@code util}: utilidades sin estado (hash de claves, fecha de hoy en Bogotá, comodines de búsqueda).</li>
 * </ol>
 */
@SpringBootApplication
public class BackendApplication {

	/** Arranca la aplicación: crea el contexto de Spring y levanta el servidor web. */
	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

}

package co.com.bspstore.sgip.api;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Cuenta cada {@code prepareStatement} que la aplicación pide a la base (JdbcClient y Hibernate pasan por el
 * mismo {@code DataSource}), para las pruebas de presupuesto de consultas. No agrega dependencias: es un proxy del
 * {@code DataSource} y de su conexión, y va al final del orden para envolver el pool ya configurado.
 *
 * La prueba lo activa con {@code @Import(ContadorDeSentencias.class)}; una configuración de prueba que no esté
 * anidada en la clase de la prueba no la descubre {@code @SpringBootTest} por sí sola. Las sentencias se guardan
 * en una lista estática, compartida por todas las pruebas que usan el mismo contexto: se vacía justo antes de la
 * petición que se mide y se lee justo después.
 */
@TestConfiguration(proxyBeanMethods = false)
public class ContadorDeSentencias {

    /** Las sentencias que la aplicación preparó contra la base desde la última vez que se vació. */
    private static final List<String> SENTENCIAS = new CopyOnWriteArrayList<>();

    /** Olvida lo contado hasta ahora. */
    public static void vaciar() {
        SENTENCIAS.clear();
    }

    /** Una copia de lo contado desde la última vez que se vació, con los espacios normalizados. */
    public static List<String> leer() {
        return List.copyOf(SENTENCIAS);
    }

    @Bean
    static BeanPostProcessor contarSentencias() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String nombre) throws BeansException {
                return bean instanceof DataSource real ? contado(real) : bean;
            }
        };
    }

    private static DataSource contado(DataSource real) {
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, metodo, args) -> {
                    Object resultado = invocar(real, metodo, args);
                    if ("getConnection".equals(metodo.getName())) {
                        java.sql.Connection conexion = (java.sql.Connection) resultado;
                        return Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                                new Class<?>[] {java.sql.Connection.class}, (p, m, a) -> {
                                    if ("prepareStatement".equals(m.getName()) && a != null
                                            && a.length > 0 && a[0] instanceof String sql) {
                                        SENTENCIAS.add(sql.strip().replaceAll("\\s+", " "));
                                    }
                                    return invocar(conexion, m, a);
                                });
                    }
                    return resultado;
                });
    }

    private static Object invocar(Object destino, java.lang.reflect.Method metodo, Object[] args)
            throws Throwable {
        try {
            return metodo.invoke(destino, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}

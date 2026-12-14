package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.modelo.EstadoCatalogo;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Las dos columnas del catálogo público en {@code empresas} (V56): el interruptor y la clave del enlace.
 *
 * Es el único camino a ellas, para leer y para escribir: ninguna está en la entidad {@code Empresa}, de modo
 * que {@code EmpresaResumen}, que {@code GET /empresa} entrega también al vendedor, no puede llevar la clave.
 * Toda sentencia lleva el {@code empresa_id} de la sesión (ADR-0011).
 */
@Repository
public class RepositorioCatalogoPublico {

    private final JdbcClient jdbc;

    public RepositorioCatalogoPublico(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** El estado de la empresa; {@code clave} es nula si nunca se encendió. */
    public EstadoCatalogo estadoDe(Integer empresaId) {
        return jdbc.sql("""
                        SELECT catalogo_activo AS activo, catalogo_clave AS clave
                          FROM empresas
                         WHERE empresa_id = :empresa
                        """)
                .param("empresa", empresaId)
                .query(EstadoCatalogo.class)
                .single();
    }

    /** Enciende o apaga la publicación; no toca la clave. */
    public void guardarActivo(Integer empresaId, boolean activo) {
        jdbc.sql("UPDATE empresas SET catalogo_activo = :activo WHERE empresa_id = :empresa")
                .param("activo", activo)
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Guarda la clave del enlace. Devuelve {@code false} si ya la tiene otra empresa (el {@code UNIQUE}), para
     * que quien la generó pruebe con otra; cualquier otro error sigue su camino.
     */
    public boolean guardarClave(Integer empresaId, String clave) {
        try {
            jdbc.sql("UPDATE empresas SET catalogo_clave = :clave WHERE empresa_id = :empresa")
                    .param("clave", clave)
                    .param("empresa", empresaId)
                    .update();
            return true;
        } catch (DuplicateKeyException e) {
            return false;
        }
    }
}

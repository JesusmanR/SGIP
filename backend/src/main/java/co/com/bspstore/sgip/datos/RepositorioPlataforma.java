package co.com.bspstore.sgip.datos;

import co.com.bspstore.sgip.api.dto.EmpresaEnPlataforma;
import co.com.bspstore.sgip.api.dto.MedioDePago;
import co.com.bspstore.sgip.modelo.AccionPlataforma;
import co.com.bspstore.sgip.modelo.EstadoEmpresa;
import co.com.bspstore.sgip.modelo.IdentidadDeEmpresa;
import co.com.bspstore.sgip.modelo.Plan;
import co.com.bspstore.sgip.modelo.SolicitudDePlan;
import co.com.bspstore.sgip.modelo.SuscripcionDePlan;
import co.com.bspstore.sgip.modelo.TipoDocumentoEmpresa;
import co.com.bspstore.sgip.modelo.TipoDocumento;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Las tablas que gobierna la plataforma: empresas, suscripciones,
 * empresa_config, parametros_plataforma y la bitácora de la V21.
 *
 * No es JPA, y por un motivo distinto al de {@link ConsultaCatalogo}.
 * Allí era que una vista no es un agregado; aquí es que ya existe una
 * entidad {@code modelo.Empresa} mapeada a esta misma tabla, y lo dice
 * con claridad en su comentario: trae lo que el comercio consulta o
 * cambia de sí mismo (el logo y los datos de contacto), lee la
 * identidad sin poder escribirla, y deja fuera el estado y la
 * suscripción para que ninguna pantalla de empresa los toque.
 *
 * Mapear una segunda entidad sobre {@code empresas} para añadirle esas
 * columnas desharía esa decisión: a partir de ahí habría dos caminos
 * para escribir la misma fila, y el que ninguna pantalla debía tener lo
 * tendría cualquiera que inyectara el repositorio equivocado. Con
 * sentencias explícitas, la única forma de cambiar el estado o la
 * identidad (NIT o CC, número y razón social) de una empresa es llamar al
 * método que lo cambia, que vive en esta clase y exige pasar por el
 * servicio de plataforma.
 *
 * Ninguna consulta de aquí filtra por empresa, al contrario que todas
 * las demás del proyecto. Es correcto y conviene decirlo en voz alta: la
 * RN-17 pone al super administrador por encima de las empresas para
 * administrar su ciclo de vida. Lo que ninguna consulta de aquí hace es
 * tocar datos operativos —catálogo, inventario, ventas—, que es la otra
 * mitad de esa misma regla.
 */
@Repository
public class RepositorioPlataforma {

    /**
     * El proveedor y la categoría genéricos que la V45 siembra en cada empresa. La caja ya no crea
     * productos (los crea el administrador en el catálogo), pero la siembra se conserva: el alta de
     * la empresa y las pruebas del esquema la esperan.
     */
    public static final String NOMBRE_SIN_PROVEEDOR = "Sin proveedor";
    public static final String NIT_SIN_PROVEEDOR = "SIN-PROVEEDOR";
    public static final String NOMBRE_SIN_CATEGORIA = "Sin categoría";

    /**
     * El valor por omisión si el parámetro no está cargado.
     *
     * Coincide con el que la V39 inserta. Está duplicado a propósito: sin
     * él, una base a la que le falte la fila daría un periodo de prueba
     * nulo y la suscripción no se podría crear, de modo que el alta
     * fallaría por una razón que no tiene nada que ver con el alta.
     */
    private static final int DIAS_PRUEBA_POR_OMISION = 30;

    /** El mismo tope que la V26 pone en la base: más de un año no es una prueba. */
    private static final int DIAS_PRUEBA_MAXIMO = 365;

    /**
     * Los nombres de columna van en snake_case y no en camelCase porque
     * es el mapeo que el proyecto ya tiene rodado: {@link ConsultaCatalogo}
     * selecciona {@code producto_id} contra un componente
     * {@code productoId} y funciona. Las dos columnas {@code estado} —la
     * de la empresa y la de su suscripción— sí necesitan alias, o la
     * segunda taparía a la primera.
     */
    private static final String SELECCION = """
            SELECT e.empresa_id,
                   e.tipo_documento,
                   e.nit,
                   e.razon_social,
                   e.correo_contacto,
                   e.telefono,
                   e.ciudad,
                   e.estado,
                   e.creada_en,
                   s.plan,
                   s.plan_solicitado,
                   s.inicio_prueba,
                   s.fin_prueba,
                   s.estado AS estado_suscripcion,
                   (SELECT COUNT(*) FROM usuarios u
                     WHERE u.empresa_id = e.empresa_id) AS usuarios
              FROM empresas e
              LEFT JOIN suscripciones s ON s.empresa_id = e.empresa_id
            """;

    private final JdbcClient jdbc;

    public RepositorioPlataforma(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- lectura

    /** Todas las empresas con su estado y su suscripción, ordenadas por razón social. */
    public List<EmpresaEnPlataforma> listar() {
        return jdbc.sql(SELECCION + " ORDER BY e.razon_social")
                .query(EmpresaEnPlataforma.class)
                .list();
    }

    /** Una empresa con su estado y su suscripción; vacía si no existe. */
    public Optional<EmpresaEnPlataforma> buscar(Integer empresaId) {
        return jdbc.sql(SELECCION + " WHERE e.empresa_id = :empresa")
                .param("empresa", empresaId)
                .query(EmpresaEnPlataforma.class)
                .optional();
    }

    /** Si alguna empresa ya tiene ese número (normalizado). Para el alta: no excluye a nadie. */
    public boolean existeNit(String numero) {
        return existeNit(numero, null);
    }

    /**
     * Si alguna empresa, distinta de {@code excluirEmpresaId}, ya tiene ese número.
     *
     * Compara el número normalizado con el de la columna normalizado también: las semillas anteriores
     * a la V48 guardan el NIT con su dígito de verificación ({@code NNNNNNNNN-D}, como
     * {@code 900000000-0}), y ese número es {@code 900000000}. Se descarta el sufijo desde el primer guion
     * y se quitan los puntos y los espacios, que es lo que hace {@code DocumentoEmpresa}. Compararlo como
     * texto dejaría pasar un duplicado que la gente lee como el mismo. La empresa que se edita se excluye
     * para que cambiar solo la razón social no choque consigo misma.
     * {@code empresas} tiene una fila por comercio, de modo que no hay índice que cuidar.
     */
    public boolean existeNit(String numero, Integer excluirEmpresaId) {
        return jdbc.sql("""
                        SELECT COUNT(*) FROM empresas
                         WHERE REPLACE(REPLACE(SUBSTRING_INDEX(nit, '-', 1), '.', ''), ' ', '') = :nit
                           AND (:excluir IS NULL OR empresa_id <> :excluir)
                        """)
                .param("nit", numero)
                .param("excluir", excluirEmpresaId, Types.INTEGER)
                .query(Integer.class)
                .single() > 0;
    }

    /**
     * La identidad actual de la empresa, con la fila bloqueada hasta que acabe la transacción: dos cambios
     * de identidad a la vez no pueden anotar el mismo «valor anterior». Vacío si la empresa no existe.
     * Tiene que llamarse dentro de una transacción.
     */
    public Optional<IdentidadDeEmpresa> identidadDe(Integer empresaId) {
        return jdbc.sql("""
                        SELECT tipo_documento, nit, razon_social
                          FROM empresas
                         WHERE empresa_id = :empresa
                           FOR UPDATE
                        """)
                .param("empresa", empresaId)
                .query((rs, fila) -> new IdentidadDeEmpresa(
                        TipoDocumentoEmpresa.valueOf(rs.getString("tipo_documento")),
                        rs.getString("nit"),
                        rs.getString("razon_social")))
                .optional();
    }

    /**
     * El estado actual, que es lo que hay que anotar como valor anterior
     * antes de cambiarlo. Vacío si la empresa no existe.
     */
    public Optional<EstadoEmpresa> estadoDe(Integer empresaId) {
        return jdbc.sql("SELECT estado FROM empresas WHERE empresa_id = :empresa")
                .param("empresa", empresaId)
                .query(String.class)
                .optional()
                .map(EstadoEmpresa::valueOf);
    }

    /**
     * El estado actual con la fila de la empresa tomada ({@code SELECT ... FOR UPDATE}) hasta el final de la
     * transacción de quien llama, que debe tener una abierta. Vacío si la empresa no existe.
     *
     * Es para quien va a anotar en la bitácora y después cambiar la empresa: {@code auditoria_plataforma} apunta a
     * {@code empresas}, de modo que cada fila anotada bloquea la empresa en modo compartido. Dos que llegaran así
     * al {@code UPDATE} se esperarían la una a la otra. Va después de {@link #bloquearSuscripcion}, nunca antes.
     */
    public Optional<EstadoEmpresa> estadoDeConBloqueo(Integer empresaId) {
        return jdbc.sql("SELECT estado FROM empresas WHERE empresa_id = :empresa FOR UPDATE")
                .param("empresa", empresaId)
                .query(String.class)
                .optional()
                .map(EstadoEmpresa::valueOf);
    }

    /**
     * Los días de prueba vigentes hoy (RN-14, RF-04 de la v4, ADR-0031).
     *
     * En días y no en meses: la v4 de los requisitos fija treinta días
     * calendario contados desde el día siguiente al alta. El parámetro de
     * meses de la V27 sigue en la tabla con su vigencia cerrada, y una
     * suscripción creada bajo él se explica con él.
     *
     * La vigencia se filtra en la consulta, no en Java: la tabla guarda el
     * histórico y lo que importa es el valor que rige en la fecha de la
     * operación, que es la {@code hoy} que pasa quien llama (ADR-0030). Si
     * hubiera varias filas vigentes —la clave única lo impide para la misma
     * fecha de inicio— gana la más reciente.
     */
    public int diasDePrueba(LocalDate hoy) {
        return jdbc.sql("""
                        SELECT valor FROM parametros_plataforma
                         WHERE clave = 'sgip.plataforma.prueba.dias'
                           AND vigente_desde <= :hoy
                           AND (vigente_hasta IS NULL OR vigente_hasta >= :hoy)
                         ORDER BY vigente_desde DESC
                         LIMIT 1
                        """)
                .param("hoy", hoy)
                .query(String.class)
                .optional()
                .map(RepositorioPlataforma::diasOPorOmision)
                .orElse(DIAS_PRUEBA_POR_OMISION);
    }

    /**
     * El valor leído como número de días, o el de omisión si no lo es.
     *
     * La V26 impide guardar aquí algo que no sea un entero entre 1 y 365, de
     * modo que esto no debería hacer falta. Está igualmente: esta consulta
     * decide el periodo de prueba de cada empresa que se da de alta, y un
     * {@code parseInt} suelto convierte una fila rara en un alta fallida por
     * una razón que no tiene nada que ver con el alta.
     */
    private static int diasOPorOmision(String valor) {
        try {
            int dias = Integer.parseInt(valor.trim());
            return dias >= 1 && dias <= DIAS_PRUEBA_MAXIMO ? dias : DIAS_PRUEBA_POR_OMISION;
        } catch (NumberFormatException e) {
            return DIAS_PRUEBA_POR_OMISION;
        }
    }

    /**
     * El último día de prueba de la empresa ({@code suscripciones.fin_prueba}).
     * Vacío si no tiene suscripción. Es un DATE: se lee como {@code LocalDate},
     * sin pasar por ninguna zona horaria.
     */
    public Optional<LocalDate> finDePruebaDe(Integer empresaId) {
        return jdbc.sql("SELECT fin_prueba FROM suscripciones WHERE empresa_id = :empresa")
                .param("empresa", empresaId)
                .query(LocalDate.class)
                .optional();
    }

    /**
     * El plan contratado de la empresa ({@code suscripciones.plan}), solo lectura.
     * Vacío si no tiene suscripción. Es el mismo valor que {@link EmpresaEnPlataforma#plan()} saca con el
     * {@code LEFT JOIN} de {@link #SELECCION}: {@code empresa_id} es UNIQUE en {@code suscripciones} (a lo
     * sumo una fila por empresa) y {@code plan} es NOT NULL, de modo que «sin fila» es el único caso sin plan.
     */
    public Optional<String> planDe(Integer empresaId) {
        return jdbc.sql("SELECT plan FROM suscripciones WHERE empresa_id = :empresa")
                .param("empresa", empresaId)
                .query(String.class)
                .optional();
    }

    /**
     * Toma la fila de la suscripción de la empresa ({@code SELECT ... FOR UPDATE}) hasta el final de la
     * transacción de quien llama, que debe tener una abierta.
     *
     * Es el turno de quien comprueba un tope del plan antes de crear: dos altas a la vez sobre una empresa con
     * un solo cupo se ordenan aquí, y la segunda cuenta ya con lo que dejó la primera. La fila es la de la
     * suscripción y no la de la empresa para no frenar con ella lo que no es un alta. Si la empresa no tiene
     * suscripción no bloquea nada (y rige el plan más restrictivo, como en {@code ServicioPlan}).
     *
     * Orden de bloqueo: la suscripción va SIEMPRE antes que la empresa. Quien crea un usuario o un producto
     * sostiene la suscripción y después lee la empresa; quien activa una empresa toma la suscripción primero y
     * después la empresa ({@link #estadoDeConBloqueo}); quien cambia o solicita un plan toma la suscripción primero
     * y nunca pide la fila de la empresa (p. ej. {@link #identidadDe}) en la misma transacción.
     */
    public void bloquearSuscripcion(Integer empresaId) {
        jdbc.sql("SELECT empresa_id FROM suscripciones WHERE empresa_id = :empresa FOR UPDATE")
                .param("empresa", empresaId)
                .query(Integer.class)
                .list();
    }

    /**
     * Todo lo que hace falta para saber qué plan rige hoy, en una sola consulta: el plan guardado, el estado de la
     * empresa, el último día de la prueba y la solicitud pendiente. Vacía si la empresa no tiene suscripción.
     * Es lectura simple: no bloquea nada (a diferencia de {@link #bloquearSuscripcion}).
     */
    public Optional<SuscripcionDePlan> suscripcionDe(Integer empresaId) {
        return jdbc.sql("""
                        SELECT s.plan, e.estado, s.fin_prueba, s.plan_solicitado, s.plan_solicitado_en
                          FROM suscripciones s
                          JOIN empresas e ON e.empresa_id = s.empresa_id
                         WHERE s.empresa_id = :empresa
                        """)
                .param("empresa", empresaId)
                .query((rs, fila) -> {
                    LocalDateTime pedidoEn = rs.getObject("plan_solicitado_en", LocalDateTime.class);
                    SolicitudDePlan solicitud = Plan.de(rs.getString("plan_solicitado"))
                            .map(pedido -> new SolicitudDePlan(pedido, pedidoEn))
                            .orElse(null);
                    return new SuscripcionDePlan(rs.getString("plan"),
                            EstadoEmpresa.valueOf(rs.getString("estado")),
                            rs.getObject("fin_prueba", LocalDate.class), solicitud);
                })
                .optional();
    }

    // ---------------------------------------------------------------- escritura

    /** Una empresa NIT, que es lo que la columna asume por omisión. */
    public Integer insertarEmpresa(String nit, String razonSocial, String correoContacto,
                                   String telefono, String ciudad) {
        return insertarEmpresa(TipoDocumentoEmpresa.NIT, nit, razonSocial, correoContacto, telefono, ciudad);
    }

    /** Devuelve el identificador que el motor asignó. */
    public Integer insertarEmpresa(TipoDocumentoEmpresa tipoDocumento, String nit, String razonSocial,
                                   String correoContacto, String telefono, String ciudad) {
        KeyHolder llaves = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO empresas
                               (tipo_documento, nit, razon_social, correo_contacto, telefono, ciudad, estado)
                        VALUES (:tipo, :nit, :razon, :correo, :telefono, :ciudad, 'PRUEBA')
                        """)
                .param("tipo", tipoDocumento.name())
                .param("nit", nit)
                .param("razon", razonSocial)
                .param("correo", correoContacto)
                .param("telefono", telefono)
                .param("ciudad", ciudad)
                .update(llaves);
        Number clave = llaves.getKey();
        if (clave == null) {
            throw new IllegalStateException(
                    "El motor no devolvió el identificador de la empresa recién creada.");
        }
        return clave.intValue();
    }

    /** Inserta la suscripción de una empresa nueva en estado PRUEBA, con las fechas de inicio y fin de la prueba. */
    public void insertarSuscripcion(Integer empresaId, Plan plan,
                                    LocalDate inicioPrueba, LocalDate finPrueba) {
        jdbc.sql("""
                        INSERT INTO suscripciones
                               (empresa_id, plan, inicio_prueba, fin_prueba, estado)
                        VALUES (:empresa, :plan, :inicio, :fin, 'PRUEBA')
                        """)
                .param("empresa", empresaId)
                .param("plan", plan.name())
                .param("inicio", inicioPrueba)
                .param("fin", finPrueba)
                .update();
    }

    /**
     * La configuración tributaria arranca en sus valores por omisión, que
     * la V12 eligió conservadores: sin responsabilidad de impuesto sobre
     * las ventas, sin exclusión por umbral y sin retenciones.
     *
     * La fila se crea vacía en lugar de dejarla sin crear porque las
     * vistas de precios la enlazan (con {@code JOIN}), y una empresa sin
     * ella no tendría ninguna regla de IVA que resolver para sus
     * productos. Con la fila presente y {@code configuracion_completa} en
     * falso, la pantalla puede decir «falta configurar» en lugar de no
     * encontrar nada.
     *
     * Nacer con {@code responsable_iva} en falso no impide vender: sin
     * reglas de IVA los productos salen {@code NO_GRAVADO}, al precio
     * (ADR-0024).
     */
    public void insertarConfiguracion(Integer empresaId) {
        jdbc.sql("INSERT INTO empresa_config (empresa_id) VALUES (:empresa)")
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Siembra los medios de pago con los que nace toda empresa (RF-43, M17).
     *
     * Es lo único que se siembra al dar de alta, aparte de la fila de
     * configuración. Una venta exige un medio de pago, de modo que sin
     * estas filas el comercio no podría cobrar nada el primer día; los
     * márgenes y los impuestos, en cambio, los decide el comercio y no
     * se siembran (ADR-0024).
     *
     * Qué medios son lo decide {@code ServicioMediosPago.MEDIOS_DEL_ALTA}
     * y llega como argumento: este repositorio solo escribe. No hay
     * {@code INSERT IGNORE} a propósito: la clave única
     * {@code (empresa_id, nombre)} existe para que una siembra repetida
     * falle a la vista y deshaga el alta, no para que se calle.
     */
    public void sembrarMediosDePago(Integer empresaId, List<MedioDePago> medios) {
        for (MedioDePago medio : medios) {
            jdbc.sql("""
                            INSERT INTO medios_pago (empresa_id, nombre, tipo, activo)
                            VALUES (:empresa, :nombre, :tipo, :activo)
                            """)
                    .param("empresa", empresaId)
                    .param("nombre", medio.nombre())
                    .param("tipo", medio.tipo().name())
                    .param("activo", medio.activo())
                    .update();
        }
    }

    /**
     * Siembra el «Consumidor final» de una empresa recién creada (RF-66).
     *
     * Es el cliente genérico con que se vende sin pedir datos al comprador. Sin él
     * la primera venta del mostrador no tendría cliente al cual atribuirse. Los
     * datos (nombre y documento de la DIAN) llegan como argumento, igual que los
     * medios de pago: este repositorio solo escribe. La ciudad es la de la empresa,
     * o ninguna si el alta no la trajo. No hay {@code INSERT IGNORE}: una siembra
     * repetida debe fallar a la vista y deshacer el alta.
     */
    public void sembrarConsumidorFinal(Integer empresaId, String nombre, TipoDocumento tipo,
                                       String identificacion, String ciudad) {
        jdbc.sql("""
                        INSERT INTO clientes (empresa_id, razon_social, tipo_documento, nit, ciudad,
                                              activo, consumidor_final)
                        VALUES (:empresa, :nombre, :tipo, :identificacion, :ciudad, 1, 1)
                        """)
                .param("empresa", empresaId)
                .param("nombre", nombre)
                .param("tipo", tipo.name())
                .param("identificacion", identificacion)
                .param("ciudad", ciudad)
                .update();
    }

    /**
     * Siembra el proveedor «Sin proveedor» y la categoría «Sin categoría» de una empresa.
     *
     * Hacen falta porque el producto que se crea dentro de la venta no tiene proveedor ni categoría
     * y las dos columnas son obligatorias (y la vista de precios hace JOIN interno con ambas). La
     * venta solo los busca, y no por su nombre, que el administrador puede cambiar: el proveedor, por
     * su NIT reservado {@code SIN-PROVEEDOR}, y la categoría, por su marca {@code generica}. Es
     * idempotente y la misma de la V45: la empresa que ya tiene un proveedor con ese NIT conserva el
     * suyo, la que ya tenía una categoría con ese nombre (la comparación es la de la columna, sin
     * distinguir mayúsculas ni tildes) la ve marcada, y solo la que no tiene ninguna categoría genérica
     * recibe una nueva.
     */
    public void sembrarSinProveedorYSinCategoria(Integer empresaId) {
        // 1. Crear el proveedor «Sin proveedor» solo si la empresa aún no tiene uno con ese NIT reservado.
        jdbc.sql("""
                        INSERT INTO proveedores (empresa_id, razon_social, nit)
                        SELECT :empresa, :nombre, :nit
                          FROM DUAL
                         WHERE NOT EXISTS (SELECT 1 FROM proveedores p
                                            WHERE p.empresa_id = :empresa AND p.nit = :nit)
                        """)
                .param("empresa", empresaId)
                .param("nombre", NOMBRE_SIN_PROVEEDOR)
                .param("nit", NIT_SIN_PROVEEDOR)
                .update();
        // 2. Si ya había una categoría con el nombre «Sin categoría», marcarla como genérica.
        jdbc.sql("""
                        UPDATE categorias SET generica = TRUE
                         WHERE empresa_id = :empresa AND nombre = :nombre
                        """)
                .param("empresa", empresaId)
                .param("nombre", NOMBRE_SIN_CATEGORIA)
                .update();
        // 3. Si la empresa sigue sin ninguna categoría genérica, crearla.
        jdbc.sql("""
                        INSERT INTO categorias (empresa_id, nombre, generica)
                        SELECT :empresa, :nombre, TRUE
                          FROM DUAL
                         WHERE NOT EXISTS (SELECT 1 FROM categorias c
                                            WHERE c.empresa_id = :empresa AND c.generica = TRUE)
                        """)
                .param("empresa", empresaId)
                .param("nombre", NOMBRE_SIN_CATEGORIA)
                .update();
    }

    /** Devuelve las filas afectadas: cero si la empresa no existe. */
    public int cambiarEstado(Integer empresaId, EstadoEmpresa nuevo) {
        return jdbc.sql("UPDATE empresas SET estado = :estado WHERE empresa_id = :empresa")
                .param("estado", nuevo.name())
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Deja la solicitud de plan de la empresa, reemplazando la que hubiera. Devuelve las filas afectadas: cero
     * si la empresa no tiene suscripción. Quien llama ya tomó la suscripción ({@link #bloquearSuscripcion}) y
     * anota la bitácora en la misma transacción.
     */
    public int guardarSolicitudDePlan(Integer empresaId, Plan plan, LocalDateTime en) {
        return jdbc.sql("""
                        UPDATE suscripciones
                           SET plan_solicitado = :plan, plan_solicitado_en = :en
                         WHERE empresa_id = :empresa
                        """)
                .param("plan", plan.name())
                .param("en", en)
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Cambia el plan guardado y limpia la solicitud pendiente, que con este cambio queda atendida. Devuelve las
     * filas afectadas: cero si la empresa no tiene suscripción. Quien llama ya tomó la suscripción.
     */
    public int cambiarPlan(Integer empresaId, Plan plan) {
        return jdbc.sql("""
                        UPDATE suscripciones
                           SET plan = :plan, plan_solicitado = NULL, plan_solicitado_en = NULL
                         WHERE empresa_id = :empresa
                        """)
                .param("plan", plan.name())
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Cambia el plan guardado y deja como está la solicitud pendiente, para quien decide aparte si ya quedó
     * atendida. Devuelve las filas afectadas: cero si la empresa no tiene suscripción. Quien llama ya tomó la
     * suscripción.
     */
    public int cambiarPlanConservandoSolicitud(Integer empresaId, Plan plan) {
        return jdbc.sql("UPDATE suscripciones SET plan = :plan WHERE empresa_id = :empresa")
                .param("plan", plan.name())
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Limpia la solicitud pendiente solo si pide ese plan. La condición va en la sentencia: si el administrador
     * cambió su elección a última hora, lo que pidió sigue a la vista. Devuelve las filas afectadas. Quien llama ya
     * tomó la suscripción.
     */
    public int limpiarSolicitudDePlanSiEs(Integer empresaId, Plan plan) {
        return jdbc.sql("""
                        UPDATE suscripciones
                           SET plan_solicitado = NULL, plan_solicitado_en = NULL
                         WHERE empresa_id = :empresa AND plan_solicitado = :plan
                        """)
                .param("plan", plan.name())
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Escribe la identidad de la empresa: el tipo y el número de su documento y su razón social. Devuelve
     * las filas afectadas: cero si la empresa no existe. Quien llama decide qué número escribir (el
     * normalizado si cambió, el que ya estaba si no) y anota cada campo cambiado en la bitácora, en la
     * misma transacción.
     */
    public int cambiarIdentidad(Integer empresaId, TipoDocumentoEmpresa tipoDocumento, String nit,
                                String razonSocial) {
        return jdbc.sql("""
                        UPDATE empresas
                           SET tipo_documento = :tipo, nit = :nit, razon_social = :razon
                         WHERE empresa_id = :empresa
                        """)
                .param("tipo", tipoDocumento.name())
                .param("nit", nit)
                .param("razon", razonSocial)
                .param("empresa", empresaId)
                .update();
    }

    /**
     * Anota una decisión en la bitácora de la plataforma (V21).
     *
     * Las dos comprobaciones de arriba repiten en Java lo que la tabla ya
     * exige con restricciones. No es desconfianza del motor: es que un
     * CHECK rechazado llega como una excepción de integridad genérica,
     * sin decir qué faltaba, mientras que fallar aquí nombra el problema.
     * El CHECK sigue siendo la red de seguridad para cualquier otro
     * camino hacia la tabla.
     */
    public void registrar(Integer usuarioId, Integer empresaId, AccionPlataforma accion,
                          String entidad, String referencia,
                          String valorAnterior, String valorNuevo, String motivo) {
        registrar(usuarioId, empresaId, accion, entidad, null, referencia, valorAnterior, valorNuevo, motivo);
    }

    /**
     * Lo mismo, diciendo qué campo de la fila cambió ({@code auditoria_plataforma.campo}, V48). El
     * cambio de identidad deja una fila por cada campo, y sin el campo serían indistinguibles.
     */
    public void registrar(Integer usuarioId, Integer empresaId, AccionPlataforma accion,
                          String entidad, String campo, String referencia,
                          String valorAnterior, String valorNuevo, String motivo) {
        if (accion.esDeEmpresa() != (empresaId != null)) {
            throw new IllegalArgumentException(
                    "La acción " + accion + (accion.esDeEmpresa()
                            ? " recae sobre una empresa y llegó sin empresa."
                            : " es de alcance nacional y llegó atribuida a una empresa."));
        }
        if (accion.esCambio() && valorAnterior == null) {
            throw new IllegalArgumentException(
                    "La acción " + accion + " modifica algo que ya existía y llegó "
                            + "sin valor anterior, de modo que la bitácora no diría de qué se cambió.");
        }
        jdbc.sql("""
                        INSERT INTO auditoria_plataforma
                               (usuario_id, empresa_id, accion, entidad, campo, referencia,
                                valor_anterior, valor_nuevo, motivo)
                        VALUES (:usuario, :empresa, :accion, :entidad, :campo, :referencia,
                                :anterior, :nuevo, :motivo)
                        """)
                .param("usuario", usuarioId)
                .param("empresa", empresaId)
                .param("accion", accion.name())
                .param("entidad", entidad)
                .param("campo", campo)
                .param("referencia", referencia)
                .param("anterior", valorAnterior)
                .param("nuevo", valorNuevo)
                .param("motivo", motivo)
                .update();
    }
}

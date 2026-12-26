# Diccionario de datos

Esquema **final** de la base `sgip` (MySQL 9.7, motor InnoDB, `utf8mb4`): el resultado de aplicar en orden todas las migraciones, las V1 a V31 de `database/migrations/` (las aplica `database/aplicar.sh`, con la V8 de datos de demostración) y las V32 a V59 de `backend/src/main/resources/db/migration/` (las aplica Flyway; ver ADR-0023). Son **50 tablas, 6 vistas y 4 funciones**.

Este documento se generó leyendo el `information_schema` de una base construida con esas migraciones (lo que ve aquí es lo que hay, no lo que se planeó); el propósito de cada tabla sale de los comentarios de las migraciones y del código del back. Las tablas que el back construido todavía no usa se marcan **esquema previsto, sin uso en el back**.

> **La V51 no existe.** La numeración salta de la V50 a la V52: la V51 se reservó para otra rama de trabajo que no la necesitó (el diseño de recuperación de clave lo deja escrito: «V50 y V51 son de otras ramas»). Flyway no exige números consecutivos, así que el salto no es un fallo.

## Convenciones del esquema

- **Multiempresa por columna** (ADR-0011): toda tabla que pertenece a un negocio lleva `empresa_id`. Las tablas sin él son ley o configuración de la plataforma: `roles`, `tipos_impuesto`, `tipos_retencion`, `uvt_anual`, `calendario_habil`, `parametros_plataforma`, `auditoria_plataforma` (que lo lleva como dato, no como filtro) y `sesiones`/`codigos_recuperacion`, que cuelgan del usuario.
- **Claves foráneas compuestas** (V11, V24, V28, V31): un hijo se une a su padre por `(empresa_id, id)`, de modo que una fila de una empresa no puede apuntar a una fila de otra ni por error. Para eso cada padre lleva un índice único `(empresa_id, id)` (`uq_<tabla>_empresa`). Estas claves terminan en `_emp`.
- **Dinero** en `DECIMAL(14,2)`; los precios de venta, en pesos enteros (`DECIMAL(12,0)` o `(17,0)`). **Cantidades** enteras (ADR-0013). **Tarifas** en fracción (`0.1900` = 19 %).
- **Booleanos** son `TINYINT(1)` (se muestran como `BOOL`). Nada se borra: lo que sale de uso se desactiva (`activo`, `activa`).
- **Fechas y horas**: la aplicación escribe la hora de Bogotá con su reloj y se la pasa a cada consulta (ADR-0030). Las columnas de las primeras migraciones conservan un `DEFAULT CURRENT_TIMESTAMP` de respaldo; las tablas nuevas (V43 en adelante) no lo llevan.
- **Columnas generadas** (`generada` en la columna «Por defecto»): `productos.estado_stock`, `cotizaciones.total`, `ventas.total`, `ventas.neto_a_recibir`, `cierres_caja.diferencia`, `cierres_caja.abierto_de`, `producto_imagenes.principal_unica`. Solo existen donde dependen de la misma fila.
- **Restricciones `CHECK`** guardan en el motor lo que la aplicación no debería poder romper (importes no negativos, pares «quién y cuándo» completos, etc.). Se listan por tabla.
- **Idempotencia**: `ventas` y `devoluciones` llevan `clave_idempotencia` (único por empresa) y `huella_carga`: reenviar la misma operación devuelve el mismo resultado y no la duplica.

### La tabla `flyway_schema_history`

No aparece en las listas de abajo porque la crea Flyway, no una migración. Registra qué migraciones posteriores a la línea base ya se aplicaron. Flyway no parte de cero: sobre una base que ya tiene esquema y ningún historial registra la V31 como línea base (`baselineOnMigrate`, `baselineVersion=31`) y aplica solo la V32 en adelante. Una base armada con el volcado del paquete de entrega ya la trae, con las migraciones marcadas como aplicadas, de modo que el back arranca sin migraciones pendientes.

## Índice por módulo

- **Seguridad y acceso**: [`roles`](#roles), [`usuarios`](#usuarios), [`sesiones`](#sesiones), [`auditoria_accesos`](#auditoria_accesos), [`codigos_recuperacion`](#codigos_recuperacion)
- **Plataforma y multiempresa**: [`empresas`](#empresas), [`suscripciones`](#suscripciones), [`empresa_config`](#empresa_config), [`parametros`](#parametros), [`parametros_plataforma`](#parametros_plataforma), [`auditoria_plataforma`](#auditoria_plataforma)
- **Catálogo**: [`categorias`](#categorias), [`productos`](#productos), [`producto_imagenes`](#producto_imagenes), [`proveedores`](#proveedores), [`producto_proveedor`](#producto_proveedor), [`historico_costos`](#historico_costos)
- **Importación de listas de precios**: [`mapeos_proveedor`](#mapeos_proveedor), [`cargas_precios`](#cargas_precios), [`detalle_carga_precios`](#detalle_carga_precios)
- **Inventario y compras**: [`movimientos_inventario`](#movimientos_inventario), [`ordenes_compra`](#ordenes_compra), [`orden_compra_items`](#orden_compra_items), [`recepciones`](#recepciones)
- **Precios, impuestos y calendario**: [`reglas_margen`](#reglas_margen), [`tipos_impuesto`](#tipos_impuesto), [`reglas_iva`](#reglas_iva), [`tipos_retencion`](#tipos_retencion), [`uvt_anual`](#uvt_anual), [`reglas_envio`](#reglas_envio), [`calendario_habil`](#calendario_habil)
- **Clientes y cotizaciones**: [`clientes`](#clientes), [`cotizaciones`](#cotizaciones), [`cotizacion_items`](#cotizacion_items)
- **Ventas y caja**: [`ventas`](#ventas), [`venta_items`](#venta_items), [`venta_retenciones`](#venta_retenciones), [`pagos_venta`](#pagos_venta), [`medios_pago`](#medios_pago), [`cierres_caja`](#cierres_caja), [`consecutivos`](#consecutivos), [`domicilios_venta`](#domicilios_venta), [`facturas_electronicas`](#facturas_electronicas)
- **Devoluciones y saldo a favor**: [`devoluciones`](#devoluciones), [`devolucion_items`](#devolucion_items), [`reembolsos`](#reembolsos), [`saldos_cliente`](#saldos_cliente), [`movimientos_saldo`](#movimientos_saldo)
- **Sincronización sin conexión**: [`cola_sincronizacion`](#cola_sincronizacion), [`descuadres_existencia`](#descuadres_existencia)
- **Vistas y funciones**: [`v_existencias_criticas`](#v_existencias_criticas), [`v_inventario_valorizado`](#v_inventario_valorizado), [`v_precios_producto`](#v_precios_producto), [`v_regla_iva`](#v_regla_iva), [`v_regla_margen`](#v_regla_margen), [`v_rotacion_inventario`](#v_rotacion_inventario), [funciones](#funciones)

El diagrama entidad-relación del esquema completo es `docs/diagramas/png/08_entidad_relacion.png` (fuente PlantUML en `docs/diagramas/fuente/`); ver el [índice de diagramas](diagramas/README.md).

## Seguridad y acceso

### roles

Catálogo de perfiles. Es tabla y no enumeración para poder añadir perfiles sin recompilar. Los cuatro vigentes: ADMINISTRADOR, VENDEDOR, CLIENTE (ámbito EMPRESA) y SUPER_ADMIN (ámbito PLATAFORMA). No lleva `empresa_id`: los roles son de la plataforma.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `rol_id` | `int` (auto-incremento) | no | — | PK |  |
| `nombre` | `varchar(30)` | no | — | UQ |  |
| `ambito` | `enum('PLATAFORMA','EMPRESA')` | no | `EMPRESA` |  |  |
| `descripcion` | `varchar(120)` | sí | — |  |  |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |

**Clave primaria:** `(rol_id)`

**Índices únicos:**
- `uq_roles_nombre` `(nombre)`

**Tablas que dependen de ella:** `usuarios`.

### usuarios

Quien entra al sistema. `empresa_id` es nulo solo en el super administrador, que no pertenece a ninguna empresa (ADR-0020). La contraseña y el PIN se guardan derivados con PBKDF2, nunca en claro (ADR-0002, ADR-0032). Lleva el contador de intentos fallidos y el bloqueo, que caduca (ADR-0028).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `usuario_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | sí | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `rol_id` | `int` | no | — | FK→roles |  |
| `nombre` | `varchar(120)` | no | — |  |  |
| `correo` | `varchar(120)` | no | — | UQ |  |
| `clave_hash` | `varchar(255)` | no | — |  | PBKDF2WithHmacSHA256, formato `pbkdf2$iteraciones$sal$hash` (120 000 iteraciones). Nunca en claro. |
| `activo` | `BOOL` | no | `1` |  | Una cuenta desactivada deja de valer de inmediato, aun con sesión abierta. |
| `bloqueado` | `BOOL` | no | `0` |  | Se activa tras los intentos fallidos máximos (5 por omisión). |
| `bloqueado_en` | `datetime` | sí | — |  | Desde cuándo está bloqueada; el bloqueo caduca (15 minutos por omisión, ADR-0028). |
| `intentos_fallidos` | `tinyint unsigned` | no | `0` |  | Contador de claves erradas seguidas; vuelve a cero al entrar bien. |
| `cambio_clave_req` | `BOOL` | no | `1` |  | Cierto al crear: obliga a cambiar la contraseña inicial antes de cualquier otra operación. |
| `creado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |
| `actualizado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de la última modificación. |
| `pin_hash` | `varchar(255)` | sí | — |  | PIN del administrador (de 4 a 6 dígitos), derivado como la clave; nulo hasta que lo fije. Autoriza descuentos, ventas sin existencia, productos nuevos y devoluciones en la caja (ADR-0032). |
| `pin_intentos` | `tinyint unsigned` | no | `0` |  | Fallos seguidos contra el PIN de este administrador. |
| `pin_bloqueado_en` | `datetime` | sí | — |  | Desde cuándo el PIN está bloqueado para autorizar. |
| `pin_errados_emitidos` | `tinyint unsigned` | no | `0` |  | Fallos seguidos que este usuario comete al apuntar a un administrador que no vale (de otra empresa, inactivo o sin PIN): el fallo se le cuenta a él y no al objetivo. |
| `pin_emision_bloqueada_en` | `datetime` | sí | — |  | Desde cuándo está bloqueado para pedir autorizaciones. |
| `terminos_version` | `varchar(20)` | sí | — |  | Versión de los términos que aceptó al registrar su negocio: la fecha del texto (`2026-12-21`). Nula en los usuarios que creó otra persona (V58). |
| `terminos_aceptados_en` | `datetime` | sí | — |  | Cuándo los aceptó (hora de Bogotá, la pone la aplicación, ADR-0030). Nula junto con la versión (V58). |
| `google_sub` | `varchar(255)` (`utf8mb4_bin`) | sí | — | UQ | El `sub` de la cuenta de Google con que se creó este usuario (V59, ADR-0041). Solo lo llena el registro con Google; nulo en los demás, que no entran con Google. La colación binaria distingue mayúsculas. No se guarda ningún token. |

**Clave primaria:** `(usuario_id)`

**Índices únicos:**
- `uq_usuarios_correo` `(correo)`
- `uq_usuarios_empresa` `(empresa_id, usuario_id)`
- `uq_usuarios_google_sub` `(google_sub)`

**Otros índices:** `ix_usuarios_activo` `(activo, bloqueado)`; `ix_usuarios_rol` `(rol_id)`.

**Claves foráneas:**
- `fk_usuarios_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_usuarios_rol`: `(rol_id)` → `roles(rol_id)`

**Restricciones `CHECK`:**
- `ck_usuarios_correo`: `(correo like '%_@_%.__%')`
- `ck_usuarios_intentos`: `(intentos_fallidos between 0 and 50)`
- `ck_usuarios_pin_bloqueo`: `((pin_bloqueado_en is null) or (pin_hash is not null))`
- `ck_usuarios_pin_intentos`: `((pin_intentos between 0 and 50) and (pin_errados_emitidos between 0 and 50))`
- `ck_usuarios_terminos`: `((terminos_version is null) = (terminos_aceptados_en is null))`

**Tablas que dependen de ella:** `auditoria_accesos`, `auditoria_plataforma`, `cargas_precios`, `cierres_caja`, `codigos_recuperacion`, `cola_sincronizacion`, `cotizaciones`, `devoluciones`, `domicilios_venta`, `movimientos_inventario`, `ordenes_compra`, `pagos_venta`, `recepciones`, `sesiones`, `venta_items`, `venta_retenciones`, `ventas`.

### sesiones

Una fila por ingreso. Guarda el hash SHA-256 del token, no el token: si la base se filtra, los tokens vigentes no quedan expuestos. La sesión caduca por inactividad (30 minutos por omisión).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `sesion_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `token_hash` | `char(64)` | no | — | UQ | SHA-256 en hexadecimal (64 caracteres) del token opaco. El token en claro solo lo tiene el cliente. |
| `inicio` | `datetime` | no | `CURRENT_TIMESTAMP` |  |  |
| `ultima_actividad` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Se corre en cada petición, salvo el contador de prueba. |
| `expira` | `datetime` | no | — |  | Instante de caducidad por inactividad. |
| `dispositivo` | `varchar(120)` | sí | — |  |  |
| `origen` | `varchar(60)` | sí | — |  |  |
| `cerrada` | `BOOL` | no | `0` |  | Cierto tras salir o cambiar la clave. |

**Clave primaria:** `(sesion_id)`

**Índices únicos:**
- `uq_sesiones_token` `(token_hash)`

**Otros índices:** `ix_sesiones_expira` `(expira)`; `ix_sesiones_usuario` `(usuario_id, cerrada)`.

**Claves foráneas:**
- `fk_sesiones_usuario`: `(usuario_id)` → `usuarios(usuario_id)`, al borrar: CASCADE

**Restricciones `CHECK`:**
- `ck_sesiones_vigencia`: `(expira > inicio)`

### auditoria_accesos

Bitácora de intentos de ingreso, exitosos o no, y de los eventos de PIN, de recuperación de clave y de registro de negocios. Conserva el correo usado aunque no corresponda a un usuario: ese es el caso que interesa auditar.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `acceso_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | sí | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `usuario_id` | `int` | sí | — | FK→usuarios |  |
| `correo` | `varchar(120)` | no | — |  |  |
| `exitoso` | `BOOL` | no | — |  | Si el intento fue válido. |
| `motivo` | `varchar(60)` | sí | — |  | Causa del fallo o del evento (por ejemplo, cuenta bloqueada). `REGISTRO_INTENTO` es cada intento de registrar un negocio, salga bien o mal (siempre con `exitoso` en 0): con él se cuenta el tope por hora y origen, y no es un ingreso. |
| `origen` | `varchar(60)` | sí | — |  |  |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |

**Clave primaria:** `(acceso_id)`

**Otros índices:** `ix_auditoria_correo_fecha` `(correo, fecha)`; `ix_auditoria_fecha` `(fecha)`.

**Claves foráneas:**
- `fk_auditoria_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_auditoria_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

### codigos_recuperacion

Códigos de un solo uso para recuperar la contraseña (RF-65). Se guarda el hash del código, con expiración, contador de intentos y marca de uso. Máximo de solicitudes por ventana de 15 minutos.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `codigo_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `codigo_hash` | `varchar(255)` | no | — |  | Hash del código de 6 dígitos; el código en claro solo viaja por correo (ADR-0036). |
| `creado_en` | `datetime` | no | — |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |
| `expira` | `datetime` | no | — |  |  |
| `usado_en` | `datetime` | sí | — |  | Nulo mientras el código no se haya usado. |
| `intentos` | `tinyint unsigned` | no | `0` |  |  |
| `origen` | `varchar(60)` | sí | — |  |  |

**Clave primaria:** `(codigo_id)`

**Otros índices:** `ix_codigos_recuperacion_fk` `(usuario_id)`; `ix_codigos_recuperacion_usuario` `(usuario_id, usado_en, expira)`.

**Claves foráneas:**
- `fk_codigos_recuperacion_usuario`: `(usuario_id)` → `usuarios(usuario_id)`, al borrar: CASCADE

## Plataforma y multiempresa

### empresas

El inquilino de la plataforma: cada comercio es una fila (ADR-0011). Estado PRUEBA, ACTIVA o DESACTIVADA (ADR-0015). El NIT y la razón social solo los cambia la plataforma; el nombre comercial, la dirección y los datos de contacto los edita el administrador de la empresa. `logo_ruta` apunta al logo normalizado.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `empresa_id` | `int` (auto-incremento) | no | — | PK | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `nit` | `varchar(20)` | no | — | UQ | Número con que se identifica la empresa, sin puntos ni dígito de verificación. Único. |
| `razon_social` | `varchar(160)` | no | — |  |  |
| `logo_ruta` | `varchar(255)` | sí | — |  | Ruta del logo normalizado (cabe en 400 px). Se imprime arriba en el recibo y en el PDF de la cotización (RF-64). |
| `correo_contacto` | `varchar(120)` | sí | — |  |  |
| `telefono` | `varchar(20)` | sí | — |  |  |
| `ciudad` | `varchar(80)` | sí | — |  |  |
| `estado` | `enum('PRUEBA','ACTIVA','DESACTIVADA')` | no | `PRUEBA` |  | PRUEBA, ACTIVA o DESACTIVADA. La desactivada y la de prueba vencida solo consultan (ADR-0015). |
| `creada_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  |  |
| `nombre_comercial` | `varchar(150)` | sí | — |  |  |
| `direccion` | `varchar(200)` | sí | — |  |  |
| `tipo_documento` | `enum('NIT','CC')` | no | `NIT` |  | NIT o CC (una persona natural puede identificarse con su cédula). |
| `catalogo_clave` | `char(32)` (`ascii_bin`) | sí | — | UQ | Clave del enlace del catálogo público con código QR (V56): 32 caracteres base64url al azar, creados la primera vez que se enciende. Es un enlace de capacidad, no una contraseña, y se guarda en claro para volver a mostrar el QR. La colación binaria distingue mayúsculas. Nula hasta que se enciende. No está en la entidad `Empresa`: la lee y escribe `RepositorioCatalogoPublico`. |
| `catalogo_activo` | `tinyint(1)` | no | `0` |  | Si el catálogo público está publicado (V56). Nace apagado; la migración no publica ninguno. Apagar conserva la clave. |

**Clave primaria:** `(empresa_id)`

**Índices únicos:**
- `uq_empresas_nit` `(nit)`
- `uq_empresas_catalogo_clave` `(catalogo_clave)`

**Tablas que dependen de ella:** `auditoria_accesos`, `auditoria_plataforma`, `categorias`, `cierres_caja`, `clientes`, `cola_sincronizacion`, `consecutivos`, `cotizaciones`, `empresa_config`, `medios_pago`, `movimientos_inventario`, `ordenes_compra`, `parametros`, `productos`, `proveedores`, `reglas_envio`, `reglas_iva`, `reglas_margen`, `suscripciones`, `usuarios`, `ventas`.

### suscripciones

Plan y vigencia de cada empresa: inicio y fin de la prueba gratuita (30 días, ADR-0031) y vigencia pagada. La prueba vence sin tarea programada: el reloj y `fin_prueba` deciden si todavía se puede escribir.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `suscripcion_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas, UQ | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `plan` | `varchar(10)` | no | `EMPRENDE` |  | Plan que rige al terminar la prueba: EMPRENDE, CRECE o PRO (V55; antes era texto libre). |
| `plan_solicitado` | `varchar(10)` | sí | — |  | Plan que el administrador pidió y la plataforma aún no atiende (V55); nulo si no hay solicitud. |
| `plan_solicitado_en` | `datetime` | sí | — |  | Cuándo se hizo la solicitud, hora de Bogotá (V55). |
| `inicio_prueba` | `date` | no | — |  |  |
| `fin_prueba` | `date` | no | — |  | Último día de la prueba (inicio + 30 días). |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |
| `estado` | `enum('PRUEBA','AL_DIA','VENCIDA')` | no | `PRUEBA` |  | PRUEBA, AL_DIA o VENCIDA. |

**Clave primaria:** `(suscripcion_id)`

**Índices únicos:**
- `uq_suscripciones_empresa` `(empresa_id)`

**Claves foráneas:**
- `fk_suscripciones_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_suscripciones_plan`: `(plan in ('EMPRENDE','CRECE','PRO'))`
- `ck_suscripciones_plan_solicitado`: `((plan_solicitado is null) or (plan_solicitado in ('EMPRENDE','CRECE','PRO')))`
- `ck_suscripciones_prueba`: `(fin_prueba >= inicio_prueba)`

### empresa_config

Una fila por empresa (la clave primaria es `empresa_id`): interruptores tributarios (responsable de IVA, responsable del impuesto al consumo, exclusión por umbral, retenciones, ICA), si maneja envíos, vigencia de cotización y la marca `configuracion_completa`. Todo arranca en falso: nadie ha elegido todavía (ADR-0024 hace opcionales los impuestos).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `empresa_id` | `int` | no | — | PK, FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `responsable_iva` | `BOOL` | no | `0` |  |  |
| `aplica_exclusion_umbral` | `BOOL` | no | `0` |  |  |
| `practica_retenciones` | `BOOL` | no | `0` |  |  |
| `tarifa_ica` | `decimal(8,6)` | sí | — |  |  |
| `maneja_envios` | `BOOL` | no | `0` |  |  |
| `cotizacion_vigencia_dias` | `int` | no | `5` |  | Días hábiles de vigencia de una cotización (5 por omisión). |
| `configuracion_completa` | `BOOL` | no | `0` |  | Cierto cuando alguien ya eligió la configuración tributaria (ADR-0024: vender sin configurarla también es válido). |
| `actualizado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de la última modificación. |
| `responsable_inc` | `BOOL` | no | `0` |  | La empresa cobra el impuesto nacional al consumo (INC 8 %). Con él activo, todo producto sin regla propia de producto o de categoría lleva INC (fila virtual de `v_regla_iva`, ADR-0038). Apagado, ninguna regla de INC se aplica: se ignoran y rige la regla que sigue. V57. |

**Clave primaria:** `(empresa_id)`

**Claves foráneas:**
- `fk_empresa_config_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_empresa_config_ica`: `((tarifa_ica is null) or ((tarifa_ica >= 0) and (tarifa_ica <= 1)))`
- `ck_empresa_config_ica_coherente`: `((tarifa_ica is null) or (practica_retenciones = true))`
- `ck_empresa_config_vigencia`: `((cotizacion_vigencia_dias > 0) and (cotizacion_vigencia_dias <= 365))`

### parametros

Configuración general clave-valor por empresa, con vigencia. La siembra la V7/V8; **el back construido no la lee**: los valores que hoy aplica salen de propiedades y constantes del código.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `parametro_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `clave` | `varchar(80)` | no | — |  |  |
| `valor` | `varchar(200)` | no | — |  |  |
| `tipo_dato` | `enum('ENTERO','DECIMAL','TEXTO','BOOLEANO','FECHA')` | no | `TEXTO` |  | ENTERO, DECIMAL, TEXTO, BOOLEANO o FECHA; el motor valida que el valor concuerde (V26). |
| `descripcion` | `varchar(200)` | sí | — |  |  |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |

**Clave primaria:** `(parametro_id)`

**Índices únicos:**
- `uq_parametros_clave` `(empresa_id, clave, vigente_desde)`

**Otros índices:** `ix_parametros_clave` `(clave, vigente_desde)`.

**Claves foráneas:**
- `fk_parametros_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_parametros_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`
- `ck_parametros_valor_segun_tipo`: `(((tipo_dato <> 'ENTERO') or regexp_like(valor,'^-?[0-9]+$')) and ((tipo_dato <> 'DECIMAL') or regexp_like(valor,'^-?[0-9]+(\\\\.[0-9]+)?$')) and ((tipo_dato <> 'BOOLEANO') or (valor in ('true','false','1','0'))) and ((tipo_dato <> 'FECHA') or regexp_like(valor,'^[0-9]{4}-[0-9]{2}-[0-9]{2}$')))`

### parametros_plataforma

Configuración clave-valor de la plataforma (sin empresa), con vigencia. Hoy el back lee `sgip.plataforma.prueba.dias` (30). Existe además `sgip.plataforma.prueba.meses`, que ADR-0031 dejó sin efecto.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `parametro_id` | `int` (auto-incremento) | no | — | PK |  |
| `clave` | `varchar(80)` | no | — |  |  |
| `valor` | `varchar(200)` | no | — |  |  |
| `tipo_dato` | `enum('ENTERO','DECIMAL','TEXTO','BOOLEANO','FECHA')` | no | `TEXTO` |  |  |
| `descripcion` | `varchar(200)` | sí | — |  |  |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |

**Clave primaria:** `(parametro_id)`

**Índices únicos:**
- `uq_parametros_plataforma_clave` `(clave, vigente_desde)`

**Otros índices:** `ix_parametros_plataforma_clave` `(clave, vigente_desde)`.

**Restricciones `CHECK`:**
- `ck_parametros_plataforma_dias_prueba`: `((clave <> 'sgip.plataforma.prueba.dias') or (regexp_like(valor,'^[0-9]{1,3}$') and (cast(valor as unsigned) between 1 and 365)))`
- `ck_parametros_plataforma_meses_prueba`: `((clave <> 'sgip.plataforma.prueba.meses') or (regexp_like(valor,'^[0-9]{1,2}$') and (cast(valor as unsigned) between 1 and 24)))`
- `ck_parametros_plataforma_prefijo`: `(clave like 'sgip.plataforma.%')`
- `ck_parametros_plataforma_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`
- `ck_parametros_plataforma_valor_segun_tipo`: `(((tipo_dato <> 'ENTERO') or regexp_like(valor,'^-?[0-9]+$')) and ((tipo_dato <> 'DECIMAL') or regexp_like(valor,'^-?[0-9]+(\\\\.[0-9]+)?$')) and ((tipo_dato <> 'BOOLEANO') or (valor in ('true','false','1','0'))) and ((tipo_dato <> 'FECHA') or regexp_like(valor,'^[0-9]{4}-[0-9]{2}-[0-9]{2}$')))`

### auditoria_plataforma

Bitácora de lo que hace el super administrador: altas, activaciones y desactivaciones de empresas, cambios de UVT y de impuestos, desbloqueos de usuarios, cambios de identidad de una empresa (una fila por campo cambiado) y cambios y solicitudes de plan. Cuando un negocio se registra solo, el responsable de su `EMPRESA_ALTA` es el propio administrador que acaba de nacer, con el motivo `registro propio`.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `auditoria_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `empresa_id` | `int` | sí | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `accion` | `enum('EMPRESA_ALTA','EMPRESA_ACTIVACION','EMPRESA_DESACTIVACION','UVT_ALTA','UVT_CAMBIO','IMPUESTO_ALTA','IMPUESTO_CAMBIO','USUARIO_DESBLOQUEO','CAMBIO_IDENTIDAD_EMPRESA','CAMBIO_PLAN','SOLICITUD_PLAN')` | no | — |  | Acción registrada (once valores; CAMBIO_PLAN y SOLICITUD_PLAN desde V55). |
| `entidad` | `varchar(40)` | no | — |  |  |
| `campo` | `varchar(40)` | sí | — |  |  |
| `referencia` | `varchar(60)` | no | — |  |  |
| `valor_anterior` | `varchar(200)` | sí | — |  |  |
| `valor_nuevo` | `varchar(200)` | sí | — |  |  |
| `motivo` | `varchar(200)` | sí | — |  |  |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |

**Clave primaria:** `(auditoria_id)`

**Otros índices:** `ix_auditoria_plataforma_empresa` `(empresa_id, fecha)`; `ix_auditoria_plataforma_entidad` `(entidad, referencia, fecha)`; `ix_auditoria_plataforma_fecha` `(fecha)`.

**Claves foráneas:**
- `fk_auditoria_plataforma_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_auditoria_plataforma_usuario`: `(usuario_id)` → `usuarios(usuario_id)`

**Restricciones `CHECK`:**
- `ck_auditoria_plataforma_ambito`: `(((accion in ('EMPRESA_ALTA','EMPRESA_ACTIVACION','EMPRESA_DESACTIVACION','USUARIO_DESBLOQUEO','CAMBIO_IDENTIDAD_EMPRESA','CAMBIO_PLAN','SOLICITUD_PLAN')) and (empresa_id is not null)) or ((accion in ('UVT_ALTA','UVT_CAMBIO','IMPUESTO_ALTA','IMPUESTO_CAMBIO')) and (empresa_id is null)))`
- `ck_auditoria_plataforma_cambio`: `((accion not in ('EMPRESA_ACTIVACION','EMPRESA_DESACTIVACION','UVT_CAMBIO','IMPUESTO_CAMBIO','USUARIO_DESBLOQUEO','CAMBIO_IDENTIDAD_EMPRESA','CAMBIO_PLAN')) or (valor_anterior is not null))`

## Catálogo

### categorias

Categorías del catálogo de cada empresa. Es tabla para poder colgarle reglas de margen e impuesto. La marca `generica` señala la categoría «Sin categoría» que usa el producto creado dentro de la venta.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `categoria_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `nombre` | `varchar(80)` | no | — |  |  |
| `descripcion` | `varchar(200)` | sí | — |  |  |
| `activa` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |
| `generica` | `BOOL` | no | `0` |  | Marca la categoría «Sin categoría» que usa el producto creado dentro de la venta. |

**Clave primaria:** `(categoria_id)`

**Índices únicos:**
- `uq_categorias_empresa` `(empresa_id, categoria_id)`
- `uq_categorias_nombre` `(empresa_id, nombre)`

**Claves foráneas:**
- `fk_categorias_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Tablas que dependen de ella:** `productos`, `reglas_iva`, `reglas_margen`.

### productos

El catálogo: un producto por fila y por empresa. La existencia puede ser negativa (la deuda de reposición, ADR-0014/0019). `estado_stock` es columna generada (ACTIVO, CRITICO, AGOTADO). Los precios de venta no viven aquí: dependen de otras tablas y se calculan en la vista `v_precios_producto` (ADR-0003). `version` da bloqueo optimista a la edición.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `producto_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `categoria_id` | `int` | no | — | FK→categorias |  |
| `proveedor_id` | `int` | no | — | FK→proveedores |  |
| `codigo` | `varchar(60)` | no | — |  | Código interno. Único por empresa. |
| `sku` | `varchar(40)` | no | — |  | SKU. Único por empresa. |
| `codigo_barras` | `varchar(60)` | sí | — |  | Opcional; único por empresa cuando existe (V33). Lo lee el lector de barras de la caja. |
| `nombre` | `varchar(160)` | no | — |  |  |
| `presentacion` | `varchar(60)` | sí | — |  |  |
| `descripcion` | `varchar(400)` | sí | — |  |  |
| `costo` | `decimal(14,2)` | no | — |  | Último costo (>0). Su historia está en `historico_costos`. |
| `existencia` | `int` | no | `0` |  | Puede ser negativa hasta -9 999: es la deuda de reposición (ADR-0014). |
| `existencia_minima` | `int` | no | `5` |  | Umbral para el estado CRITICO. |
| `estado_stock` | `enum('ACTIVO','CRITICO','AGOTADO')` | sí | generada |  | Generada: AGOTADO si la existencia es 0 o menos; CRITICO si no supera `existencia_minima`; ACTIVO en otro caso. |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |
| `creado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |
| `actualizado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de la última modificación. |
| `version` | `int` | no | `0` |  | Bloqueo optimista: una edición con una versión vieja se rechaza con 409. |
| `costo_provisional` | `BOOL` | no | `0` |  | Cierto en el producto creado dentro de la venta: nace con costo 1,00 hasta que el administrador ponga el real. |

**Clave primaria:** `(producto_id)`

**Índices únicos:**
- `uq_productos_barras` `(empresa_id, codigo_barras)`
- `uq_productos_codigo` `(empresa_id, codigo)`
- `uq_productos_empresa` `(empresa_id, producto_id)`
- `uq_productos_sku` `(empresa_id, sku)`

**Otros índices:** `ix_productos_categoria` `(categoria_id)`; `ix_productos_empresa_nombre` `(empresa_id, nombre, producto_id)` (V54: la página del catálogo, RF-16); `ix_productos_estado` `(estado_stock, activo)`; `ix_productos_nombre` `(nombre)`; `ix_productos_proveedor` `(proveedor_id)`.

**Claves foráneas:**
- `fk_productos_categoria_emp`: `(empresa_id, categoria_id)` → `categorias(empresa_id, categoria_id)`
- `fk_productos_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_productos_proveedor_emp`: `(empresa_id, proveedor_id)` → `proveedores(empresa_id, proveedor_id)`

**Restricciones `CHECK`:**
- `ck_productos_costo`: `(costo > 0)`
- `ck_productos_existencia`: `(existencia >= -(9999))`
- `ck_productos_minima`: `(existencia_minima >= 0)`

**Tablas que dependen de ella:** `cotizacion_items`, `descuadres_existencia`, `detalle_carga_precios`, `devolucion_items`, `historico_costos`, `movimientos_inventario`, `orden_compra_items`, `producto_imagenes`, `producto_proveedor`, `reglas_iva`, `reglas_margen`, `venta_items`.

### producto_imagenes

Las imágenes de un producto: ruta del archivo normalizado y de su miniatura, orden y cuál es la principal (ADR-0017). Se guarda la ruta, no el binario.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `imagen_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `ruta` | `varchar(255)` | no | — |  |  |
| `miniatura_ruta` | `varchar(255)` | sí | — |  |  |
| `orden` | `tinyint` | no | `1` |  |  |
| `principal` | `BOOL` | no | `0` |  | Cierto en una sola imagen por producto. |
| `bytes` | `int` | sí | — |  |  |
| `creado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |
| `principal_unica` | `int` | sí | generada | UQ | Generada: vale `producto_id` solo si es la principal; su índice único impide dos principales. |

**Clave primaria:** `(imagen_id)`

**Índices únicos:**
- `uq_producto_imagenes_orden` `(producto_id, orden)`
- `uq_producto_imagenes_principal` `(principal_unica)`

**Claves foráneas:**
- `fk_producto_imagenes_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`

**Restricciones `CHECK`:**
- `ck_producto_imagenes_bytes`: `((bytes is null) or ((bytes > 0) and (bytes <= 5242880)))`
- `ck_producto_imagenes_orden`: `((orden >= 1) and (orden <= 5))`

### proveedores

Proveedores de cada empresa y de dónde salen sus listas de precios (archivo o servicio web). `credencial_servicio` es binario cifrado por la aplicación. El proveedor «Sin proveedor» (NIT reservado `SIN-PROVEEDOR`) lo usan los productos nuevos de la caja.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `proveedor_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `razon_social` | `varchar(160)` | no | — |  |  |
| `nit` | `varchar(20)` | no | — |  |  |
| `contacto` | `varchar(120)` | sí | — |  |  |
| `correo` | `varchar(120)` | sí | — |  |  |
| `telefono` | `varchar(20)` | sí | — |  |  |
| `plazo_dias` | `int` | no | `0` |  |  |
| `origen_lista` | `enum('NINGUNO','ARCHIVO','SERVICIO_WEB')` | no | `NINGUNO` |  | NINGUNO, ARCHIVO o SERVICIO_WEB. Hoy el back construido lee archivos. |
| `url_servicio` | `varchar(255)` | sí | — |  |  |
| `credencial_servicio` | `varbinary(512)` | sí | — |  | Secreto del servicio web, cifrado por la aplicación. |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |
| `creado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |

**Clave primaria:** `(proveedor_id)`

**Índices únicos:**
- `uq_proveedores_empresa` `(empresa_id, proveedor_id)`
- `uq_proveedores_nit` `(empresa_id, nit)`

**Otros índices:** `ix_proveedores_activo` `(activo)`.

**Claves foráneas:**
- `fk_proveedores_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_proveedores_plazo`: `(plazo_dias >= 0)`
- `ck_proveedores_url`: `((origen_lista <> 'SERVICIO_WEB') or (url_servicio is not null))`

**Tablas que dependen de ella:** `cargas_precios`, `mapeos_proveedor`, `ordenes_compra`, `producto_proveedor`, `productos`, `reglas_margen`.

### producto_proveedor

Varias referencias de proveedor por producto (RF-21): la referencia del proveedor, su costo, plazo y cuál es el preferente. Se carga en la demostración; **el back construido no la lee ni la escribe**.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `producto_proveedor_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `proveedor_id` | `int` | no | — | FK→proveedores |  |
| `referencia` | `varchar(60)` | no | — |  |  |
| `costo` | `decimal(14,2)` | no | — |  |  |
| `plazo_dias` | `int` | no | `0` |  |  |
| `preferente` | `BOOL` | no | `0` |  |  |

**Clave primaria:** `(producto_proveedor_id)`

**Índices únicos:**
- `uq_producto_proveedor` `(producto_id, proveedor_id)`

**Claves foráneas:**
- `fk_pp_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`, al borrar: CASCADE
- `fk_pp_proveedor_emp`: `(empresa_id, proveedor_id)` → `proveedores(empresa_id, proveedor_id)`

**Restricciones `CHECK`:**
- `ck_pp_costo`: `(costo > 0)`
- `ck_pp_plazo`: `(plazo_dias >= 0)`

### historico_costos

El costo no se sobrescribe: se cierra el periodo vigente y se abre otro. Permite reconstruir el costo de cualquier fecha. Lo alimentan el alta de producto, el cambio de costo y la importación.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `historico_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `costo` | `decimal(14,2)` | no | — |  |  |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Nulo en el costo vigente. |
| `carga_id` | `bigint` | sí | — | FK→cargas_precios | La importación que lo originó, si fue una. |

**Clave primaria:** `(historico_id)`

**Índices únicos:**
- `uq_historico_vigencia` `(producto_id, vigente_desde)`

**Otros índices:** `ix_historico_producto` `(producto_id, vigente_desde)`.

**Claves foráneas:**
- `fk_historico_carga_emp`: `(empresa_id, carga_id)` → `cargas_precios(empresa_id, carga_id)`
- `fk_historico_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`, al borrar: CASCADE

**Restricciones `CHECK`:**
- `ck_historico_costo`: `(costo > 0)`
- `ck_historico_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`

## Importación de listas de precios

### mapeos_proveedor

Correspondencia entre las columnas del archivo del proveedor y los campos del sistema (hoja, fila de encabezado, obligatoriedad). Es lo que permite absorber formatos heterogéneos sin código por proveedor.

*Uso en el back construido:* esquema previsto, sin uso en el back (ningún código la lee; solo la escribe `database/verificar_importacion.sh`). El lector actual toma las columnas por su nombre, sin mapeo por proveedor.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `mapeo_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `proveedor_id` | `int` | no | — | FK→proveedores |  |
| `campo_sistema` | `varchar(60)` | no | — |  | Campo del sistema al que se asigna la columna (referencia, descripción, costo…). |
| `columna_origen` | `varchar(60)` | no | — |  | Nombre de la columna en el archivo del proveedor. |
| `obligatorio` | `BOOL` | no | `0` |  |  |
| `fila_encabezado` | `int` | no | `1` |  |  |
| `hoja` | `varchar(60)` | sí | — |  |  |

**Clave primaria:** `(mapeo_id)`

**Índices únicos:**
- `uq_mapeos_campo` `(proveedor_id, campo_sistema)`

**Claves foráneas:**
- `fk_mapeos_proveedor_emp`: `(empresa_id, proveedor_id)` → `proveedores(empresa_id, proveedor_id)`, al borrar: CASCADE

**Restricciones `CHECK`:**
- `ck_mapeos_fila`: `(fila_encabezado >= 1)`

### cargas_precios

Encabezado de cada importación de lista de precios: proveedor, quién la subió, estado (CARGADA, VALIDADA, APLICADA, RECHAZADA) y conteos de filas leídas, aceptadas y rechazadas.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `carga_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `proveedor_id` | `int` | no | — | FK→proveedores |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `origen` | `enum('ARCHIVO','SERVICIO_WEB')` | no | — |  |  |
| `nombre_archivo` | `varchar(200)` | sí | — |  |  |
| `estado` | `enum('CARGADA','VALIDADA','APLICADA','RECHAZADA')` | no | `CARGADA` |  | CARGADA (leída), VALIDADA, APLICADA o RECHAZADA. Aplicar es una transacción. |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |
| `fecha_aplicacion` | `datetime` | sí | — |  |  |
| `registros_leidos` | `int` | no | `0` |  |  |
| `registros_aceptados` | `int` | no | `0` |  |  |
| `registros_rechazados` | `int` | no | `0` |  |  |

**Clave primaria:** `(carga_id)`

**Índices únicos:**
- `uq_cargas_empresa` `(empresa_id, carga_id)`

**Otros índices:** `ix_cargas_estado` `(estado)`; `ix_cargas_proveedor_fecha` `(proveedor_id, fecha)`.

**Claves foráneas:**
- `fk_cargas_proveedor_emp`: `(empresa_id, proveedor_id)` → `proveedores(empresa_id, proveedor_id)`
- `fk_cargas_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Restricciones `CHECK`:**
- `ck_cargas_aplicacion`: `((estado <> 'APLICADA') or (fecha_aplicacion is not null))`
- `ck_cargas_totales`: `(registros_leidos >= (registros_aceptados + registros_rechazados))`

**Tablas que dependen de ella:** `detalle_carga_precios`, `historico_costos`.

### detalle_carga_precios

Una fila por registro del archivo: aceptado o rechazado, con el costo anterior y el nuevo y, si se rechazó, el motivo y su categoría. `producto_id` es nulo cuando la referencia no existe.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `detalle_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `carga_id` | `bigint` | no | — | FK→cargas_precios |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `numero_fila` | `int` | sí | — |  | Fila del archivo, para decir al usuario dónde está el error. |
| `producto_id` | `int` | sí | — | FK→productos |  |
| `referencia_origen` | `varchar(80)` | no | — |  |  |
| `descripcion_origen` | `varchar(200)` | sí | — |  |  |
| `costo` | `decimal(14,2)` | sí | — |  |  |
| `costo_anterior` | `decimal(14,2)` | sí | — |  |  |
| `aceptado` | `BOOL` | no | `0` |  |  |
| `motivo_rechazo` | `varchar(200)` | sí | — |  |  |
| `motivo_codigo` | `enum('REFERENCIA_VACIA','REFERENCIA_REPETIDA','REFERENCIA_INEXISTENTE','COSTO_NO_NUMERICO','COSTO_NO_POSITIVO','PRODUCTO_DE_OTRO_PROVEEDOR')` | sí | — |  | Categoría del rechazo: referencia vacía, repetida o inexistente, costo no numérico o no positivo, producto de otro proveedor. |

**Clave primaria:** `(detalle_id)`

**Otros índices:** `ix_detalle_carga_aceptado` `(carga_id, aceptado)`; `ix_detalle_referencia` `(referencia_origen)`.

**Claves foráneas:**
- `fk_detalle_carga_emp`: `(empresa_id, carga_id)` → `cargas_precios(empresa_id, carga_id)`, al borrar: CASCADE
- `fk_detalle_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`

**Restricciones `CHECK`:**
- `ck_detalle_costo`: `((costo is null) or (costo > 0))`
- `ck_detalle_motivo_completo`: `(((aceptado = 1) and (motivo_rechazo is null) and (motivo_codigo is null)) or ((aceptado = 0) and (motivo_rechazo is not null) and (motivo_codigo is not null)))`
- `ck_detalle_numero_fila`: `((numero_fila is null) or (numero_fila >= 2))`
- `ck_detalle_rechazo`: `((aceptado = 1) or (motivo_rechazo is not null))`

## Inventario y compras

### movimientos_inventario

El kardex. Registro inmutable: cada movimiento guarda la existencia anterior y la posterior, de modo que la existencia actual se reconstruye sumando. Tipos: INGRESO, EGRESO, DEVOLUCION, AJUSTE.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `movimiento_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `recepcion_id` | `bigint` | sí | — | FK→recepciones |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `tipo` | `enum('INGRESO','EGRESO','DEVOLUCION','AJUSTE')` | no | — |  |  |
| `cantidad` | `int` | no | — |  |  |
| `existencia_anterior` | `int` | no | — |  | Existencia antes del movimiento. |
| `existencia_posterior` | `int` | no | — |  | Existencia después del movimiento. |
| `documento` | `varchar(60)` | sí | — |  | Referencia del origen (consecutivo de venta, orden, ajuste…). |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |
| `motivo` | `varchar(200)` | sí | — |  |  |
| `autorizado_por` | `int` | sí | — | FK→usuarios | Quién autorizó un egreso que deja la existencia en negativo. |

**Clave primaria:** `(movimiento_id)`

**Otros índices:** `ix_movimientos_empresa_tipo_producto_fecha` `(empresa_id, tipo, producto_id, fecha)`; `ix_movimientos_producto_fecha` `(producto_id, fecha)`; `ix_movimientos_tipo_fecha` `(tipo, fecha)`.

**Claves foráneas:**
- `fk_mov_recepcion_emp`: `(empresa_id, recepcion_id)` → `recepciones(empresa_id, recepcion_id)`
- `fk_movimientos_autorizado_emp`: `(empresa_id, autorizado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_movimientos_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_movimientos_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`
- `fk_movimientos_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Restricciones `CHECK`:**
- `ck_movimientos_ajuste`: `((tipo <> 'AJUSTE') or (motivo is not null))`
- `ck_movimientos_anterior`: `(existencia_anterior >= -(9999))`
- `ck_movimientos_cantidad`: `(cantidad > 0)`
- `ck_movimientos_coherencia`: `(((tipo not in ('INGRESO','DEVOLUCION')) or (existencia_posterior = (existencia_anterior + cantidad))) and ((tipo <> 'EGRESO') or (existencia_posterior = (existencia_anterior - cantidad))) and ((tipo <> 'AJUSTE') or (abs((existencia_posterior - existencia_anterior)) = cantidad)))`
- `ck_movimientos_posterior`: `(existencia_posterior >= -(9999))`

### ordenes_compra

Órdenes de compra a proveedores (ABIERTA, PARCIAL, RECIBIDA, ANULADA). El estado avanza al registrar recepciones.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `orden_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `proveedor_id` | `int` | no | — | FK→proveedores |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `consecutivo` | `varchar(20)` | no | — |  |  |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |
| `estado` | `enum('ABIERTA','PARCIAL','RECIBIDA','ANULADA')` | no | `ABIERTA` |  |  |
| `observacion` | `varchar(200)` | sí | — |  |  |

**Clave primaria:** `(orden_id)`

**Índices únicos:**
- `uq_ordenes_compra_empresa` `(empresa_id, orden_id)`
- `uq_ordenes_consecutivo` `(empresa_id, consecutivo)`

**Otros índices:** `ix_ordenes_estado` `(empresa_id, estado, fecha)`.

**Claves foráneas:**
- `fk_oc_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_oc_proveedor_emp`: `(empresa_id, proveedor_id)` → `proveedores(empresa_id, proveedor_id)`
- `fk_oc_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Tablas que dependen de ella:** `orden_compra_items`, `recepciones`.

### orden_compra_items

Líneas de la orden: producto, cantidad pedida, costo unitario y cantidad ya recibida.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `item_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `orden_id` | `bigint` | no | — | FK→ordenes_compra |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `cantidad` | `int` | no | — |  |  |
| `costo_unitario` | `decimal(14,2)` | no | — |  |  |
| `cantidad_recibida` | `int` | no | `0` |  |  |

**Clave primaria:** `(item_id)`

**Índices únicos:**
- `uq_oci_empresa` `(empresa_id, item_id)`
- `uq_oci_orden_producto` `(orden_id, producto_id)`

**Claves foráneas:**
- `fk_oci_orden_emp`: `(empresa_id, orden_id)` → `ordenes_compra(empresa_id, orden_id)`, al borrar: CASCADE
- `fk_oci_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`

**Restricciones `CHECK`:**
- `ck_oci_cantidad`: `(cantidad > 0)`
- `ck_oci_costo`: `(costo_unitario > 0)`
- `ck_oci_recibida`: `((cantidad_recibida >= 0) and (cantidad_recibida <= cantidad))`

### recepciones

Cada llegada de mercancía contra una orden. Al registrarla se generan los ingresos al kardex.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `recepcion_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `orden_id` | `bigint` | no | — | FK→ordenes_compra |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |
| `observacion` | `varchar(200)` | sí | — |  |  |

**Clave primaria:** `(recepcion_id)`

**Índices únicos:**
- `uq_recepciones_empresa` `(empresa_id, recepcion_id)`

**Otros índices:** `ix_recepciones_orden` `(orden_id, fecha)`.

**Claves foráneas:**
- `fk_rec_orden_emp`: `(empresa_id, orden_id)` → `ordenes_compra(empresa_id, orden_id)`
- `fk_rec_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Tablas que dependen de ella:** `movimientos_inventario`.

## Precios, impuestos y calendario

### reglas_margen

Reglas de ganancia con vigencia. Ámbito: general, proveedor, categoría, categoría y proveedor, o un producto (`producto_id`, ADR-0025). Fórmula SOBRE_COSTO o SOBRE_PRECIO con `factor`, o un precio fijo por producto. Prevalece la más específica (vista `v_regla_margen`).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `regla_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `categoria_id` | `int` | sí | — | FK→categorias |  |
| `proveedor_id` | `int` | sí | — | FK→proveedores |  |
| `producto_id` | `int` | sí | — | FK→productos |  |
| `forma_pago` | `enum('CONTADO','CREDITO')` | no | — |  |  |
| `forma_calculo` | `enum('SOBRE_COSTO','SOBRE_PRECIO')` | no | `SOBRE_COSTO` |  | SOBRE_COSTO (costo × factor) o SOBRE_PRECIO (el factor es el margen sobre el precio). |
| `factor` | `decimal(6,4)` | sí | — |  | Multiplicador o margen según la forma; nulo si hay precio fijo. |
| `precio_fijo` | `decimal(12,0)` | sí | — |  | Precio de venta en pesos enteros, solo en reglas por producto (ADR-0025). |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |

**Clave primaria:** `(regla_id)`

**Índices únicos:**
- `uq_reglas_margen_producto` `(empresa_id, producto_id, forma_pago, vigente_desde)`

**Otros índices:** `ix_reglas_margen_ambito` `(forma_pago, categoria_id, proveedor_id)`.

**Claves foráneas:**
- `fk_reglas_margen_categoria_emp`: `(empresa_id, categoria_id)` → `categorias(empresa_id, categoria_id)`, al borrar: CASCADE
- `fk_reglas_margen_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_reglas_margen_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`, al borrar: CASCADE
- `fk_reglas_margen_proveedor_emp`: `(empresa_id, proveedor_id)` → `proveedores(empresa_id, proveedor_id)`, al borrar: CASCADE

**Restricciones `CHECK`:**
- `ck_reglas_margen_factor`: `(factor > 1)`
- `ck_reglas_margen_factor_o_precio`: `(((precio_fijo is null) and (factor is not null)) or ((precio_fijo is not null) and (factor is null) and (producto_id is not null)))`
- `ck_reglas_margen_precio_fijo`: `((precio_fijo is null) or (precio_fijo > 0))`
- `ck_reglas_margen_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`
- `ck_reglas_margen_sobre_precio`: `((forma_calculo <> 'SOBRE_PRECIO') or (factor < 2))`

### tipos_impuesto

Catálogo legal de impuestos de la plataforma (IVA general, excluidos, exentos…): tratamiento, tarifa y umbral en UVT. No lleva `empresa_id` a propósito: guarda ley publicada, no configuración (ADR-0016).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `tipo_impuesto_id` | `int` (auto-incremento) | no | — | PK |  |
| `codigo` | `varchar(30)` | no | — | UQ |  |
| `nombre` | `varchar(80)` | no | — |  |  |
| `tratamiento` | `enum('GRAVADO','EXCLUIDO_HASTA_UMBRAL','EXCLUIDO','EXENTO','NO_GRAVADO')` | no | — |  | GRAVADO, EXCLUIDO_HASTA_UMBRAL, EXCLUIDO, EXENTO o NO_GRAVADO. Excluido y exento no son lo mismo. |
| `tarifa` | `decimal(5,4)` | no | `0.0000` |  |  |
| `umbral_uvt` | `decimal(8,2)` | sí | — |  | Tope en UVT bajo el cual el bien está excluido (EXCLUIDO_HASTA_UMBRAL). |
| `fundamento` | `varchar(160)` | sí | — |  | Norma o razón que respalda el valor. |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |
| `clase` | `enum('IVA','INC')` | no | `IVA` |  | Si el tipo es IVA o impuesto al consumo. Un producto lleva un impuesto de una sola clase. Las siete filas anteriores a la V57 son IVA; `INC_8` («Impuesto al consumo 8 %», `GRAVADO`, 0,0800, Arts. 512-1 num. 3 y 512-9 E.T.) es INC (ADR-0038). |

**Clave primaria:** `(tipo_impuesto_id)`

**Índices únicos:**
- `uq_tipos_impuesto_codigo` `(codigo)`

**Otros índices:** `ix_tipos_impuesto_vigencia` `(vigente_desde, vigente_hasta)`.

**Restricciones `CHECK`:**
- `ck_tipos_impuesto_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`
- `ck_tipos_impuesto_tarifa`: `((tarifa >= 0) and (tarifa <= 1))`
- `ck_tipos_impuesto_umbral`: `((tratamiento <> 'EXCLUIDO_HASTA_UMBRAL') or ((umbral_uvt is not null) and (umbral_uvt > 0)))`

**Tablas que dependen de ella:** `reglas_iva`.

### reglas_iva

Qué tipo de impuesto aplica a un producto o categoría de la empresa, con vigencia. Una regla apunta a un producto o a una categoría, no a ambos; sin ninguno es la regla general de la empresa.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `regla_iva_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `categoria_id` | `int` | sí | — | FK→categorias |  |
| `producto_id` | `int` | sí | — | FK→productos |  |
| `tipo_impuesto_id` | `int` | no | — | FK→tipos_impuesto |  |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |
| `fundamento` | `varchar(160)` | sí | — |  | Norma o razón que respalda el valor. |

**Clave primaria:** `(regla_iva_id)`

**Otros índices:** `ix_reglas_iva_categoria` `(categoria_id, vigente_desde)`; `ix_reglas_iva_producto` `(producto_id, vigente_desde)`.

**Claves foráneas:**
- `fk_reglas_iva_categoria_emp`: `(empresa_id, categoria_id)` → `categorias(empresa_id, categoria_id)`, al borrar: CASCADE
- `fk_reglas_iva_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_reglas_iva_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`, al borrar: CASCADE
- `fk_reglas_iva_tipo`: `(tipo_impuesto_id)` → `tipos_impuesto(tipo_impuesto_id)`

**Restricciones `CHECK`:**
- `ck_reglas_iva_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`

### tipos_retencion

Catálogo legal de retenciones (renta, IVA, ICA): tarifa, base mínima en UVT y sobre qué se aplica. Sembrada inactiva y con tarifa 0 («pendiente de cargar»); **el back construido no la lee**.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `tipo_retencion_id` | `int` (auto-incremento) | no | — | PK |  |
| `codigo` | `varchar(30)` | no | — | UQ |  |
| `nombre` | `varchar(100)` | no | — |  |  |
| `clase` | `enum('RENTA','IVA','ICA')` | no | — |  |  |
| `tarifa` | `decimal(8,6)` | no | — |  |  |
| `base_minima_uvt` | `decimal(8,2)` | sí | — |  |  |
| `aplica_sobre` | `enum('SUBTOTAL','IVA')` | no | `SUBTOTAL` |  |  |
| `fundamento` | `varchar(160)` | sí | — |  | Norma o razón que respalda el valor. |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |

**Clave primaria:** `(tipo_retencion_id)`

**Índices únicos:**
- `uq_tipos_retencion_codigo` `(codigo)`

**Restricciones `CHECK`:**
- `ck_tipos_retencion_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`
- `ck_tipos_retencion_tarifa`: `((tarifa >= 0) and (tarifa <= 1))`

**Tablas que dependen de ella:** `venta_retenciones`.

### uvt_anual

La Unidad de Valor Tributario de cada año, por resolución. Los umbrales se guardan en UVT y se convierten a pesos con esta tabla (ADR-0004). Si falta el año, el sistema avisa al arrancar.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `anio` | `smallint` | no | — | PK |  |
| `valor` | `decimal(12,2)` | no | — |  | Pesos por UVT del año. |
| `resolucion` | `varchar(60)` | sí | — |  |  |

**Clave primaria:** `(anio)`

**Restricciones `CHECK`:**
- `ck_uvt_anio`: `(anio between 2006 and 2100)`
- `ck_uvt_valor`: `(valor > 0)`

### reglas_envio

Umbral de envío gratis, base de cálculo (subtotal o total con IVA), costo del envío y permiso de obsequio (ADR-0006). **El back construido no la lee ni la escribe**: el envío (RF-38) quedó para una fase siguiente.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `regla_envio_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `umbral_valor` | `decimal(14,2)` | no | — |  |  |
| `base_calculo` | `enum('SUBTOTAL','TOTAL_CON_IVA')` | no | `SUBTOTAL` |  |  |
| `costo_envio` | `decimal(14,2)` | no | `0.00` |  |  |
| `permite_obsequio` | `BOOL` | no | `1` |  |  |
| `vigente_desde` | `date` | no | — |  | Inicio de la vigencia. |
| `vigente_hasta` | `date` | sí | — |  | Fin de la vigencia; nulo si sigue vigente. |

**Clave primaria:** `(regla_envio_id)`

**Claves foráneas:**
- `fk_reglas_envio_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_reglas_envio_costo`: `(costo_envio >= 0)`
- `ck_reglas_envio_rango`: `((vigente_hasta is null) or (vigente_hasta >= vigente_desde))`
- `ck_reglas_envio_umbral`: `(umbral_valor >= 0)`

### calendario_habil

Festivos y días no laborales de Colombia. La vigencia de las cotizaciones se cuenta en días hábiles y los festivos trasladados por la Ley 51 de 1983 no se pueden derivar con una fórmula.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `fecha` | `date` | no | — | PK | Fecha y hora del hecho. |
| `descripcion` | `varchar(80)` | no | — |  |  |
| `tipo` | `enum('FESTIVO','NO_LABORAL')` | no | `FESTIVO` |  | FESTIVO o NO_LABORAL. |

**Clave primaria:** `(fecha)`

## Clientes y cotizaciones

### clientes

Clientes de cada empresa. Separados de `usuarios`: un cliente no necesariamente entra al sistema. Incluye el «Consumidor final» (marca `consumidor_final`) y el consentimiento de tratamiento de datos (Ley 1581).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `cliente_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `razon_social` | `varchar(160)` | no | — |  |  |
| `tipo_documento` | `enum('NIT','CC','CE','PASAPORTE')` | no | `NIT` |  |  |
| `nit` | `varchar(20)` | no | — |  |  |
| `correo` | `varchar(120)` | sí | — |  |  |
| `telefono` | `varchar(20)` | sí | — |  |  |
| `direccion` | `varchar(200)` | sí | — |  |  |
| `ciudad` | `varchar(80)` | sí | — |  |  |
| `autorizacion_datos` | `datetime` | sí | — |  | Fecha del consentimiento de tratamiento de datos (Ley 1581 de 2012). |
| `medio_autorizacion` | `varchar(60)` | sí | — |  |  |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |
| `consumidor_final` | `BOOL` | no | `0` |  | Cierto en el cliente genérico «Consumidor final», que no se edita. |
| `creado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |

**Clave primaria:** `(cliente_id)`

**Índices únicos:**
- `uq_clientes_documento` `(empresa_id, tipo_documento, nit)`
- `uq_clientes_empresa` `(empresa_id, cliente_id)`

**Otros índices:** `ix_clientes_empresa_razon` `(empresa_id, razon_social, cliente_id)`; `ix_clientes_razon` `(razon_social)`.

**Claves foráneas:**
- `fk_clientes_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_clientes_autorizacion`: `((autorizacion_datos is null) or (medio_autorizacion is not null))`
- `ck_clientes_consumidor_final`: `((0 = consumidor_final) or ((tipo_documento = 'CC') and (nit = '222222222222')))`

**Tablas que dependen de ella:** `cotizaciones`, `movimientos_saldo`, `saldos_cliente`, `ventas`.

### cotizaciones

La oferta emitida: consecutivo `COT-%08d`, cliente, forma de pago, vigencia en días hábiles y estado (BORRADOR, VIGENTE, VENCIDA, CONVERTIDA, ANULADA). `total` es columna generada. Una cotización vigente se carga en la caja y se convierte en una sola venta.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `cotizacion_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `consecutivo` | `varchar(20)` | no | — |  | `COT-00000001`, único por empresa. |
| `cliente_id` | `int` | no | — | FK→clientes |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `forma_pago` | `enum('CONTADO','CREDITO')` | no | `CONTADO` |  |  |
| `fecha_emision` | `date` | sí | — |  |  |
| `vigencia_dias` | `int` | no | `5` |  |  |
| `fecha_vencimiento` | `date` | sí | — |  |  |
| `estado` | `enum('BORRADOR','VIGENTE','VENCIDA','CONVERTIDA','ANULADA')` | no | `BORRADOR` |  | BORRADOR, VIGENTE, VENCIDA, CONVERTIDA o ANULADA. VENCIDA se calcula con la fecha; no hay tarea programada. |
| `subtotal` | `decimal(14,2)` | no | `0.00` |  |  |
| `descuento` | `decimal(14,2)` | no | `0.00` |  |  |
| `iva` | `decimal(14,2)` | no | `0.00` |  | Los impuestos de la cotización: la suma del impuesto de todas las líneas, sea IVA o INC (el nombre es histórico). El IVA que se muestra es `iva - inc`. |
| `envio` | `decimal(14,2)` | no | `0.00` |  |  |
| `origen_envio` | `enum('REGLA','MANUAL')` | no | `REGLA` |  | REGLA o MANUAL (el envío no está construido; queda en cero). |
| `motivo_envio` | `varchar(200)` | sí | — |  |  |
| `envio_autorizado_por` | `int` | sí | — | FK→usuarios |  |
| `total` | `decimal(14,2)` | sí | generada |  | Generada: subtotal - descuento + iva + envio. |
| `observaciones` | `varchar(400)` | sí | — |  |  |
| `creado_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |
| `anulada_por` | `int` | sí | — | FK→usuarios |  |
| `anulada_en` | `datetime` | sí | — |  |  |
| `motivo_anulacion` | `varchar(200)` | sí | — |  |  |
| `inc` | `decimal(14,2)` | no | `0.00` |  | La parte de `iva` que es impuesto al consumo (INC). Nunca pasa de `iva`. Las cotizaciones anteriores a la V57 quedan en 0. |

**Clave primaria:** `(cotizacion_id)`

**Índices únicos:**
- `uq_cotizaciones_consecutivo` `(empresa_id, consecutivo)`
- `uq_cotizaciones_empresa` `(empresa_id, cotizacion_id)`

**Otros índices:** `ix_cotizaciones_cliente` `(cliente_id)`; `ix_cotizaciones_empresa_estado` `(empresa_id, estado, fecha_vencimiento)`; `ix_cotizaciones_estado` `(estado, fecha_vencimiento)`.

**Claves foráneas:**
- `fk_cotizaciones_anulada_emp`: `(empresa_id, anulada_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_cotizaciones_cliente_emp`: `(empresa_id, cliente_id)` → `clientes(empresa_id, cliente_id)`
- `fk_cotizaciones_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_cotizaciones_envio_autoriza_emp`: `(empresa_id, envio_autorizado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_cotizaciones_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Restricciones `CHECK`:**
- `ck_cotizaciones_anulacion`: `(((estado = 'ANULADA') = ((anulada_por is not null) and (anulada_en is not null) and (motivo_anulacion is not null))) and ((estado = 'ANULADA') or ((anulada_por is null) and (anulada_en is null) and (motivo_anulacion is null))))`
- `ck_cotizaciones_descuento`: `(descuento <= subtotal)`
- `ck_cotizaciones_emision`: `((estado = 'BORRADOR') or (fecha_emision is not null))`
- `ck_cotizaciones_envio_manual`: `((origen_envio <> 'MANUAL') or ((motivo_envio is not null) and (envio_autorizado_por is not null)))`
- `ck_cotizaciones_inc`: `((inc >= 0) and (inc <= iva))`
- `ck_cotizaciones_importes`: `((subtotal >= 0) and (descuento >= 0) and (iva >= 0) and (envio >= 0))`
- `ck_cotizaciones_vigencia`: `((fecha_vencimiento is null) or (fecha_emision is null) or (fecha_vencimiento >= fecha_emision))`
- `ck_cotizaciones_vigencia_dias`: `((vigencia_dias > 0) and (vigencia_dias <= 365))`

**Tablas que dependen de ella:** `cotizacion_items`, `ventas`.

### cotizacion_items

Líneas de la cotización. El precio y la tarifa de IVA se guardan aunque podrían derivarse: son dato histórico, no derivado.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `item_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `cotizacion_id` | `bigint` | no | — | FK→cotizaciones |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `cantidad` | `int` | no | — |  |  |
| `precio_unitario` | `decimal(14,2)` | no | — |  |  |
| `tarifa_iva` | `decimal(5,4)` | no | `0.0000` |  | Tarifa del impuesto de la línea, sea de la clase que sea (IVA o INC). |
| `tratamiento_iva` | `enum('GRAVADO','EXCLUIDO','EXENTO','NO_GRAVADO')` | no | `GRAVADO` |  | Copia del tratamiento que tenía el producto al cotizar. Una línea de INC se guarda `GRAVADO`. |
| `subtotal` | `decimal(14,2)` | no | — |  |  |
| `valor_iva` | `decimal(14,2)` | no | — |  | Valor del impuesto de la línea, sea de la clase que sea; `clase_impuesto` dice cuál. |
| `clase_impuesto` | `enum('IVA','INC')` | no | `IVA` |  | De qué clase es el impuesto de la línea (`tarifa_iva` y `valor_iva` guardan ese impuesto). Las líneas anteriores a la V57 son IVA. |

**Clave primaria:** `(item_id)`

**Índices únicos:**
- `uq_cotizacion_items` `(cotizacion_id, producto_id)`

**Otros índices:** `ix_cotitems_producto` `(producto_id)`.

**Claves foráneas:**
- `fk_cotitems_cotizacion_emp`: `(empresa_id, cotizacion_id)` → `cotizaciones(empresa_id, cotizacion_id)`, al borrar: CASCADE
- `fk_cotitems_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`

**Restricciones `CHECK`:**
- `ck_cotitems_cantidad`: `(cantidad > 0)`
- `ck_cotitems_importes`: `((subtotal >= 0) and (valor_iva >= 0))`
- `ck_cotitems_precio`: `(precio_unitario > 0)`
- `ck_cotitems_tarifa`: `((tarifa_iva >= 0) and (tarifa_iva <= 1))`

## Ventas y caja

### ventas

Cada venta registrada en la caja. Guarda los importes, el descuento tal como se pidió, la idempotencia (clave y huella de la carga), el tipo de entrega, la copia de los datos de la empresa al momento de vender, y las marcas de venta sin existencia. `total` y `neto_a_recibir` son columnas generadas.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `venta_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `consecutivo` | `varchar(20)` | no | — |  | `V-00000001`, único por empresa. |
| `cliente_id` | `int` | no | — | FK→clientes |  |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `cotizacion_id` | `bigint` | sí | — | FK→cotizaciones, UQ |  |
| `fecha` | `datetime` | no | `CURRENT_TIMESTAMP` |  | Fecha y hora del hecho. |
| `forma_pago` | `enum('CONTADO','CREDITO')` | no | — |  |  |
| `estado_pago` | `enum('PENDIENTE','PAGADA','ANULADA')` | no | `PAGADA` |  | PAGADA, PENDIENTE (domicilio contra entrega sin cobrar) o ANULADA. |
| `cierre_id` | `bigint` | sí | — | FK→cierres_caja | Turno de caja en que se vendió. |
| `plazo_dias` | `int` | no | `0` |  |  |
| `subtotal` | `decimal(14,2)` | no | `0.00` |  |  |
| `descuento` | `decimal(14,2)` | no | `0.00` |  |  |
| `iva` | `decimal(14,2)` | no | `0.00` |  | Los impuestos de la venta: la suma del impuesto de todas las líneas, sea IVA o INC (el nombre es histórico). El IVA que se muestra es `iva - inc`. `total` y `neto_a_recibir` ya lo incluyen. |
| `envio` | `decimal(14,2)` | no | `0.00` |  | Siempre 0 en el sistema construido (RF-38 no construido). |
| `origen_envio` | `enum('REGLA','MANUAL')` | no | `REGLA` |  |  |
| `motivo_envio` | `varchar(200)` | sí | — |  |  |
| `envio_autorizado_por` | `int` | sí | — | FK→usuarios |  |
| `total` | `decimal(14,2)` | sí | generada |  | Generada: subtotal - descuento + iva + envio. |
| `retencion_total` | `decimal(14,2)` | no | `0.00` |  |  |
| `neto_a_recibir` | `decimal(14,2)` | sí | generada |  | Generada: total - retencion_total. |
| `estado` | `enum('REGISTRADA','ANULADA','DEVUELTA_PARCIAL')` | no | `REGISTRADA` |  | REGISTRADA, ANULADA o DEVUELTA_PARCIAL. |
| `sin_existencia` | `BOOL` | no | `0` |  | Cierto si alguna línea se vendió sin existencia; exige `autorizada_por` y motivo (RF-27). |
| `autorizada_por` | `int` | sí | — | FK→usuarios |  |
| `motivo_sin_existencia` | `varchar(200)` | sí | — |  |  |
| `autorizacion_autoconcedida` | `BOOL` | no | `0` |  | Cierto si el mismo administrador que vendió se autorizó. |
| `reposicion_pendiente` | `BOOL` | no | `0` |  | Cierto mientras la venta dejó una deuda de reposición por reponer. |
| `clave_idempotencia` | `char(36)` | sí | — |  | UUID que genera el cliente: un doble envío de la misma venta no la duplica (único por empresa). |
| `huella_carga` | `char(64)` | sí | — |  | SHA-256 de la carga: la misma clave con otra carga es un error. |
| `descuento_tipo` | `enum('PORCENTAJE','PESOS')` | sí | — |  | PORCENTAJE o PESOS, tal como lo pidió quien vende (descuento de toda la compra). |
| `descuento_valor` | `decimal(14,2)` | sí | — |  | Valor pedido; lo realmente descontado está en `descuento`. |
| `tipo_entrega` | `enum('MOSTRADOR','DOMICILIO')` | no | `MOSTRADOR` |  | MOSTRADOR o DOMICILIO. |
| `pago_contra_entrega` | `BOOL` | no | `0` |  | Cierto si el domicilio se cobra al entregarlo; solo cabe en un domicilio. |
| `empresa_nombre` | `varchar(160)` | sí | — |  | Copia, al momento de la venta, de los datos de la empresa para el recibo (ausente en ventas anteriores a la V48). |
| `empresa_tipo_documento` | `enum('NIT','CC')` | sí | — |  |  |
| `empresa_nit` | `varchar(20)` | sí | — |  |  |
| `empresa_direccion` | `varchar(200)` | sí | — |  |  |
| `empresa_telefono` | `varchar(20)` | sí | — |  |  |
| `inc` | `decimal(14,2)` | no | `0.00` |  | La parte de `iva` que es impuesto al consumo (INC). Nunca pasa de `iva`. Las ventas anteriores a la V57 quedan en 0. |

**Clave primaria:** `(venta_id)`

**Índices únicos:**
- `uq_ventas_consecutivo` `(empresa_id, consecutivo)`
- `uq_ventas_cotizacion` `(cotizacion_id)`
- `uq_ventas_empresa` `(empresa_id, venta_id)`
- `uq_ventas_idempotencia` `(empresa_id, clave_idempotencia)`

**Otros índices:** `ix_ventas_cliente` `(cliente_id)`; `ix_ventas_fecha` `(fecha)`; `ix_ventas_pendientes` `(reposicion_pendiente, fecha)`; `ix_ventas_por_cobrar` `(empresa_id, estado_pago, fecha)`.

**Claves foráneas:**
- `fk_ventas_autoriza_emp`: `(empresa_id, autorizada_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_ventas_cierre_emp`: `(empresa_id, cierre_id)` → `cierres_caja(empresa_id, cierre_id)`
- `fk_ventas_cliente_emp`: `(empresa_id, cliente_id)` → `clientes(empresa_id, cliente_id)`
- `fk_ventas_cotizacion_emp`: `(empresa_id, cotizacion_id)` → `cotizaciones(empresa_id, cotizacion_id)`
- `fk_ventas_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_ventas_envio_autoriza_emp`: `(empresa_id, envio_autorizado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_ventas_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Restricciones `CHECK`:**
- `ck_ventas_contra_entrega`: `((0 = pago_contra_entrega) or (tipo_entrega = 'DOMICILIO'))`
- `ck_ventas_descuento_total`: `(((descuento_tipo is null) and (descuento_valor is null)) or ((descuento_tipo is not null) and (descuento_valor is not null) and (descuento_valor >= 0) and ((descuento_tipo <> 'PORCENTAJE') or (descuento_valor <= 100))))`
- `ck_ventas_envio_manual`: `((origen_envio <> 'MANUAL') or ((motivo_envio is not null) and (envio_autorizado_por is not null)))`
- `ck_ventas_inc`: `((inc >= 0) and (inc <= iva))`
- `ck_ventas_importes`: `((subtotal >= 0) and (descuento >= 0) and (iva >= 0) and (envio >= 0))`
- `ck_ventas_plazo`: `((plazo_dias >= 0) and ((forma_pago = 'CREDITO') or (plazo_dias = 0)))`
- `ck_ventas_retencion`: `(retencion_total >= 0)`
- `ck_ventas_sin_existencia`: `((sin_existencia = 0) or ((autorizada_por is not null) and (motivo_sin_existencia is not null)))`

**Tablas que dependen de ella:** `devoluciones`, `domicilios_venta`, `facturas_electronicas`, `movimientos_saldo`, `pagos_venta`, `venta_items`, `venta_retenciones`.

### venta_items

Líneas de la venta, con el precio, costo, IVA, utilidad y descuento de cada una y los datos del encargo (unidades que quedaron por reponer y su entrega). Una venta tiene una sola línea por producto.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `item_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `venta_id` | `bigint` | no | — | FK→ventas |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `cantidad` | `int` | no | — |  |  |
| `precio_unitario` | `decimal(14,2)` | no | — |  | Precio unitario sin IVA, en pesos enteros. |
| `costo_unitario` | `decimal(14,2)` | no | — |  | Costo al momento de la venta (dato histórico). |
| `tarifa_iva` | `decimal(5,4)` | no | `0.0000` |  | Tarifa del impuesto de la línea, sea de la clase que sea (IVA o INC). |
| `tratamiento_iva` | `enum('GRAVADO','EXCLUIDO','EXENTO','NO_GRAVADO')` | no | `GRAVADO` |  | Una línea de INC se guarda `GRAVADO`. |
| `subtotal` | `decimal(14,2)` | no | — |  |  |
| `valor_iva` | `decimal(14,2)` | no | — |  | Valor del impuesto de la línea, sea de la clase que sea; `clase_impuesto` dice cuál. Las devoluciones devuelven `subtotal - descuento + valor_iva`. |
| `utilidad` | `decimal(14,2)` | no | — |  | Calculada por la aplicación; puede ser negativa con un descuento autorizado. |
| `descuento` | `decimal(14,2)` | no | `0.00` |  |  |
| `cantidad_encargo` | `int` | no | `0` |  | Unidades vendidas sin existencia, que quedan por reponer y entregar. |
| `entrega_estimada` | `date` | sí | — |  | Fecha prometida al cliente para el encargo. |
| `encargo_entregado_en` | `datetime` | sí | — |  | Cuándo se entregó el encargo (su estado PENDIENTE o LLEGO se calcula con la existencia, no se guarda). |
| `encargo_entregado_por` | `int` | sí | — | FK→usuarios |  |
| `clase_impuesto` | `enum('IVA','INC')` | no | `IVA` |  | De qué clase es el impuesto de la línea (`tarifa_iva` y `valor_iva` guardan ese impuesto). Las líneas anteriores a la V57 son IVA. |

**Clave primaria:** `(item_id)`

**Índices únicos:**
- `uq_venta_items` `(venta_id, producto_id)`

**Otros índices:** `ix_venitems_encargos` `(empresa_id, encargo_entregado_en, cantidad_encargo)`; `ix_venitems_producto` `(producto_id)`.

**Claves foráneas:**
- `fk_venitems_entregado_emp`: `(empresa_id, encargo_entregado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_venitems_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`
- `fk_venitems_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`, al borrar: CASCADE

**Restricciones `CHECK`:**
- `ck_venitems_cantidad`: `(cantidad > 0)`
- `ck_venitems_costo`: `(costo_unitario > 0)`
- `ck_venitems_encargo`: `((cantidad_encargo >= 0) and (cantidad_encargo <= cantidad))`
- `ck_venitems_encargo_entregado`: `((((encargo_entregado_en is null) and (encargo_entregado_por is null)) or ((encargo_entregado_en is not null) and (encargo_entregado_por is not null))) and ((encargo_entregado_en is null) or (cantidad_encargo > 0)))`
- `ck_venitems_entrega`: `((cantidad_encargo = 0) or (entrega_estimada is not null))`
- `ck_venitems_importes`: `((subtotal >= 0) and (valor_iva >= 0) and (descuento >= 0) and (descuento <= subtotal))`
- `ck_venitems_precio`: `(precio_unitario > 0)`
- `ck_venitems_tarifa`: `((tarifa_iva >= 0) and (tarifa_iva <= 1))`

### venta_retenciones

Retenciones aplicadas a una venta, con quién las aprobó. **El back construido no la escribe**; `ventas.retencion_total` queda en 0.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `retencion_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `venta_id` | `bigint` | no | — | FK→ventas |  |
| `tipo_retencion_id` | `int` | no | — | FK→tipos_retencion |  |
| `base` | `decimal(14,2)` | no | — |  |  |
| `tarifa` | `decimal(8,6)` | no | — |  |  |
| `valor` | `decimal(14,2)` | no | — |  |  |
| `aprobada_por` | `int` | no | — | FK→usuarios |  |
| `aprobada_en` | `datetime` | no | `CURRENT_TIMESTAMP` |  |  |

**Clave primaria:** `(retencion_id)`

**Índices únicos:**
- `uq_venta_retenciones` `(venta_id, tipo_retencion_id)`

**Otros índices:** `ix_venta_retenciones_venta` `(venta_id)`.

**Claves foráneas:**
- `fk_venta_retenciones_aprueba`: `(empresa_id, aprobada_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_venta_retenciones_tipo`: `(tipo_retencion_id)` → `tipos_retencion(tipo_retencion_id)`
- `fk_venta_retenciones_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`, al borrar: CASCADE

**Restricciones `CHECK`:**
- `ck_venta_retenciones_valores`: `((base >= 0) and (valor >= 0) and (tarifa >= 0) and (tarifa <= 1))`

### pagos_venta

Lo que se cobró de una venta: medio, monto, turno y quién lo recibió. Una venta puede tener varios pagos (cobro mixto). `cierre_id` es nulo solo en el pago con saldo a favor, que no pasa por la caja.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `pago_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `venta_id` | `bigint` | no | — | FK→ventas |  |
| `medio_id` | `int` | no | — | FK→medios_pago |  |
| `monto` | `decimal(14,2)` | no | — |  |  |
| `referencia` | `varchar(60)` | sí | — |  | Número de aprobación o transferencia. |
| `recibido` | `decimal(14,2)` | sí | — |  | Solo en efectivo: lo que entregó el cliente (permite calcular el cambio). |
| `cierre_id` | `bigint` | sí | — | FK→cierres_caja | Turno en que entró el dinero; nulo en el pago con saldo a favor. |
| `registrado_por` | `int` | no | — | FK→usuarios |  |
| `registrado_en` | `datetime` | no | — |  |  |

**Clave primaria:** `(pago_id)`

**Otros índices:** `ix_pagos_cierre` `(empresa_id, cierre_id, medio_id)`.

**Claves foráneas:**
- `fk_pagos_cierre_emp`: `(empresa_id, cierre_id)` → `cierres_caja(empresa_id, cierre_id)`
- `fk_pagos_medio_emp`: `(empresa_id, medio_id)` → `medios_pago(empresa_id, medio_id)`
- `fk_pagos_usuario_emp`: `(empresa_id, registrado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_pagos_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`

**Restricciones `CHECK`:**
- `ck_pagos_monto`: `(monto > 0)`
- `ck_pagos_recibido`: `((recibido is null) or (recibido >= monto))`

### medios_pago

Medios de pago de cada empresa (efectivo, tarjeta, transferencia y el de sistema SALDO_A_FAVOR). El administrador los activa o desactiva y puede crear más (V40).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `medio_id` | `int` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `nombre` | `varchar(60)` | no | — |  |  |
| `tipo` | `enum('EFECTIVO','TARJETA','TRANSFERENCIA','SALDO_A_FAVOR')` | no | — |  | EFECTIVO, TARJETA, TRANSFERENCIA o SALDO_A_FAVOR (este último es de sistema). |
| `activo` | `BOOL` | no | `1` |  | Cierto si está en uso; no se borra, se desactiva. |

**Clave primaria:** `(medio_id)`

**Índices únicos:**
- `uq_medios_empresa` `(empresa_id, medio_id)`
- `uq_medios_pago` `(empresa_id, nombre)`

**Claves foráneas:**
- `fk_medios_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Tablas que dependen de ella:** `pagos_venta`, `reembolsos`.

### cierres_caja

El turno de caja (RF-45): se abre con `apertura` y `base_efectivo` y se cierra al llenar `cierre`, con lo esperado, lo contado y la diferencia. Un cajero no puede tener dos turnos abiertos: lo garantiza el índice único sobre `abierto_de`.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `cierre_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `apertura` | `datetime` | no | — |  |  |
| `cierre` | `datetime` | sí | — |  |  |
| `base_efectivo` | `decimal(14,2)` | no | `0.00` |  | Efectivo con que abre el cajero. |
| `esperado` | `decimal(14,2)` | no | `0.00` |  | Lo que debía haber en el cajón, calculado al cerrar. |
| `contado` | `decimal(14,2)` | sí | — |  | Lo que el cajero contó. |
| `diferencia` | `decimal(14,2)` | sí | generada |  | Generada: contado - esperado. |
| `observacion` | `varchar(200)` | sí | — |  |  |
| `abierto_de` | `int` | sí | generada |  | Generada: el `usuario_id` mientras el turno esté abierto, nulo al cerrarlo. Su índice único impide dos turnos abiertos del mismo cajero. |

**Clave primaria:** `(cierre_id)`

**Índices únicos:**
- `uq_cierres_abierto` `(empresa_id, abierto_de)`
- `uq_cierres_empresa` `(empresa_id, cierre_id)`

**Otros índices:** `ix_cierres_turno` `(empresa_id, usuario_id, apertura)`.

**Claves foráneas:**
- `fk_cierre_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_cierre_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Restricciones `CHECK`:**
- `ck_cierre_base`: `(base_efectivo >= 0)`
- `ck_cierre_fechas`: `((cierre is null) or (cierre >= apertura))`

**Tablas que dependen de ella:** `devoluciones`, `pagos_venta`, `ventas`.

### consecutivos

El siguiente número de cada tipo de documento por empresa (VENTA, DEVOLUCION, PRODUCTO_RAPIDO, COTIZACION). La fila nace con el primer uso y se toma con bloqueo de fila.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `empresa_id` | `int` | no | — | PK, FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `tipo` | `enum('VENTA','DEVOLUCION','PRODUCTO_RAPIDO','COTIZACION')` | no | — | PK |  |
| `siguiente` | `bigint` | no | `1` |  | Próximo número a entregar (>= 1). |

**Clave primaria:** `(empresa_id, tipo)`

**Claves foráneas:**
- `fk_consecutivos_empresa`: `(empresa_id)` → `empresas(empresa_id)`

**Restricciones `CHECK`:**
- `ck_consecutivos_siguiente`: `(siguiente >= 1)`

### domicilios_venta

Los datos de entrega de una venta a domicilio (dirección, ciudad, teléfono, quién recibe) y cuándo y quién la entregó. No hay transportadora ni guía: el domicilio lo hace un tercero.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `venta_id` | `bigint` | no | — | PK, FK→ventas |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `direccion` | `varchar(200)` | no | — |  |  |
| `ciudad` | `varchar(80)` | no | — |  |  |
| `telefono` | `varchar(20)` | no | — |  |  |
| `recibe` | `varchar(120)` | no | — |  |  |
| `entregado_en` | `datetime` | sí | — |  | Nulo hasta que se entrega. |
| `entregado_por` | `int` | sí | — | FK→usuarios |  |

**Clave primaria:** `(venta_id)`

**Otros índices:** `ix_domicilios_pendientes` `(empresa_id, entregado_en)`.

**Claves foráneas:**
- `fk_domicilios_entregado_emp`: `(empresa_id, entregado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_domicilios_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`

**Restricciones `CHECK`:**
- `ck_domicilios_entrega`: `(((entregado_en is null) and (entregado_por is null)) or ((entregado_en is not null) and (entregado_por is not null)))`
- `ck_domicilios_texto`: `((char_length(trim(direccion)) > 0) and (char_length(trim(ciudad)) > 0) and (char_length(trim(telefono)) > 0) and (char_length(trim(recibe)) > 0))`

### facturas_electronicas

Factura electrónica ante la autoridad tributaria (estado, CUFE, intentos, respuesta). **El back construido no la emite**: la factura electrónica no está construida; el recibo dice «Este recibo no es una factura electrónica». ADR-0005 describe el diseño previsto.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `factura_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `venta_id` | `bigint` | no | — | FK→ventas, UQ |  |
| `numero` | `varchar(20)` | sí | — |  |  |
| `cufe` | `varchar(96)` | sí | — | UQ | Código único que devuelve la autoridad tributaria. |
| `estado` | `enum('GENERADA','ENVIADA','VALIDADA','RECHAZADA')` | no | `GENERADA` |  |  |
| `fecha_generacion` | `datetime` | no | `CURRENT_TIMESTAMP` |  |  |
| `fecha_envio` | `datetime` | sí | — |  |  |
| `fecha_validacion` | `datetime` | sí | — |  |  |
| `intentos` | `tinyint unsigned` | no | `0` |  |  |
| `respuesta` | `text` | sí | — |  |  |

**Clave primaria:** `(factura_id)`

**Índices únicos:**
- `uq_facturas_cufe` `(cufe)`
- `uq_facturas_venta` `(venta_id)`

**Otros índices:** `ix_facturas_estado` `(estado)`.

**Claves foráneas:**
- `fk_facturas_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`

**Restricciones `CHECK`:**
- `ck_facturas_rechazada`: `((estado <> 'RECHAZADA') or (respuesta is not null))`
- `ck_facturas_validada`: `((estado <> 'VALIDADA') or ((cufe is not null) and (fecha_validacion is not null)))`

## Devoluciones y saldo a favor

### devoluciones

Una por operación de devolución o anulación (consecutivo `D-00000001`): quién la hizo y quién la autorizó, por qué turno salió el dinero y lo que se respondió al registrarla (para que un reintento reciba la misma respuesta).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `devolucion_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `consecutivo` | `varchar(20)` | no | — |  | `D-00000001`. |
| `venta_id` | `bigint` | no | — | FK→ventas |  |
| `motivo` | `varchar(200)` | no | — |  |  |
| `autorizado_por` | `int` | no | — | FK→usuarios | Administrador que autorizó la devolución (con su PIN, o él mismo si es quien la registra). |
| `registrado_por` | `int` | no | — | FK→usuarios |  |
| `cierre_id` | `bigint` | sí | — | FK→cierres_caja | Turno por el que salió el dinero; nulo si la devolución no movió dinero. |
| `creado_en` | `datetime` | no | — |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |
| `clave_idempotencia` | `char(36)` | no | — |  |  |
| `huella_carga` | `char(64)` | no | — |  | SHA-256 de la solicitud, para detectar la misma clave con otra carga. |
| `estado_resultante` | `varchar(20)` | no | — |  | Estado en que quedó la venta (ANULADA o DEVUELTA_PARCIAL), para repetir la respuesta en un reintento. |
| `saldo_por_cobrar` | `decimal(14,2)` | no | — |  | Lo que quedó por cobrar de la venta tras devolver. |

**Clave primaria:** `(devolucion_id)`

**Índices únicos:**
- `uq_devoluciones_consecutivo` `(empresa_id, consecutivo)`
- `uq_devoluciones_empresa` `(empresa_id, devolucion_id)`
- `uq_devoluciones_idempotencia` `(empresa_id, clave_idempotencia)`

**Otros índices:** `ix_devoluciones_cierre` `(empresa_id, cierre_id)`; `ix_devoluciones_venta` `(empresa_id, venta_id)`.

**Claves foráneas:**
- `fk_devoluciones_autoriza_emp`: `(empresa_id, autorizado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_devoluciones_cierre_emp`: `(empresa_id, cierre_id)` → `cierres_caja(empresa_id, cierre_id)`
- `fk_devoluciones_registra_emp`: `(empresa_id, registrado_por)` → `usuarios(empresa_id, usuario_id)`
- `fk_devoluciones_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`

**Restricciones `CHECK`:**
- `ck_devoluciones_motivo`: `(char_length(trim(motivo)) > 0)`
- `ck_devoluciones_resultado`: `((estado_resultante in ('DEVUELTA_PARCIAL','ANULADA')) and (saldo_por_cobrar >= 0))`

**Tablas que dependen de ella:** `devolucion_items`, `movimientos_saldo`, `reembolsos`.

### devolucion_items

Qué se devolvió: producto, unidades y valor. La suma de lo devuelto de una línea nunca supera el total de la línea.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `devolucion_id` | `bigint` | no | — | PK, FK→devoluciones |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | PK, FK→productos |  |
| `cantidad` | `int` | no | — |  |  |
| `valor` | `decimal(14,2)` | no | — |  |  |

**Clave primaria:** `(devolucion_id, producto_id)`

**Claves foráneas:**
- `fk_devitems_devolucion_emp`: `(empresa_id, devolucion_id)` → `devoluciones(empresa_id, devolucion_id)`
- `fk_devitems_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`

**Restricciones `CHECK`:**
- `ck_devitems_importes`: `((cantidad > 0) and (valor >= 0))`

### reembolsos

Cómo se devolvió el dinero, por medio. Con el medio SALDO_A_FAVOR el dinero no sale de la caja: se abona al saldo del cliente.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `reembolso_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `devolucion_id` | `bigint` | no | — | FK→devoluciones |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `medio_id` | `int` | no | — | FK→medios_pago |  |
| `monto` | `decimal(14,2)` | no | — |  |  |
| `referencia` | `varchar(60)` | sí | — |  |  |

**Clave primaria:** `(reembolso_id)`

**Claves foráneas:**
- `fk_reembolsos_devolucion_emp`: `(empresa_id, devolucion_id)` → `devoluciones(empresa_id, devolucion_id)`
- `fk_reembolsos_medio_emp`: `(empresa_id, medio_id)` → `medios_pago(empresa_id, medio_id)`

**Restricciones `CHECK`:**
- `ck_reembolsos_monto`: `(monto > 0)`

### saldos_cliente

Cuánto tiene a favor cada cliente. Nunca negativo; la fila nace con el primer abono (ADR-0033).

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `empresa_id` | `int` | no | — | PK | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `cliente_id` | `int` | no | — | PK, FK→clientes |  |
| `saldo` | `decimal(14,2)` | no | `0.00` |  | Nunca negativo. |

**Clave primaria:** `(empresa_id, cliente_id)`

**Claves foráneas:**
- `fk_saldos_cliente_emp`: `(empresa_id, cliente_id)` → `clientes(empresa_id, cliente_id)`

**Restricciones `CHECK`:**
- `ck_saldos_cliente_saldo`: `(saldo >= 0)`

### movimientos_saldo

Cada abono (de una devolución) y cada uso (en una venta) del saldo a favor, para poder explicar el saldo.

*Uso en el back construido:* en uso.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `movimiento_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `cliente_id` | `int` | no | — | FK→clientes |  |
| `tipo` | `enum('ABONO','USO')` | no | — |  | ABONO (viene de una devolución) o USO (se gastó en una venta). |
| `monto` | `decimal(14,2)` | no | — |  |  |
| `devolucion_id` | `bigint` | sí | — | FK→devoluciones |  |
| `venta_id` | `bigint` | sí | — | FK→ventas |  |
| `creado_en` | `datetime` | no | — |  | Instante de creación (hora de Bogotá, la pone la aplicación, ADR-0030). |

**Clave primaria:** `(movimiento_id)`

**Otros índices:** `ix_movsaldo_cliente` `(empresa_id, cliente_id, creado_en)`.

**Claves foráneas:**
- `fk_movsaldo_cliente_emp`: `(empresa_id, cliente_id)` → `clientes(empresa_id, cliente_id)`
- `fk_movsaldo_devolucion_emp`: `(empresa_id, devolucion_id)` → `devoluciones(empresa_id, devolucion_id)`
- `fk_movsaldo_venta_emp`: `(empresa_id, venta_id)` → `ventas(empresa_id, venta_id)`

**Restricciones `CHECK`:**
- `ck_movsaldo_monto`: `(monto > 0)`
- `ck_movsaldo_origen`: `(((tipo = 'ABONO') and (devolucion_id is not null) and (venta_id is null)) or ((tipo = 'USO') and (venta_id is not null) and (devolucion_id is null)))`

## Sincronización sin conexión

### cola_sincronizacion

Cola de operaciones hechas sin conexión, con clave de idempotencia (ADR-0012). Parte del diseño de los clientes de escritorio y móvil, que no se construyeron: la app del celular y del computador es la web instalable (ADR-0040), que no vende sin conexión, así que la ADR-0012 sigue sin construir. **El back construido no la usa**.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `operacion_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `empresa_id` | `int` | no | — | FK→empresas | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `usuario_id` | `int` | no | — | FK→usuarios |  |
| `clave_idempotencia` | `char(36)` | no | — | UQ | UUID: reenviar la misma operación no la repite. |
| `tipo` | `enum('VENTA','CIERRE','AJUSTE')` | no | — |  |  |
| `carga` | `json` | no | — |  | JSON con la operación. |
| `registrada_dispositivo` | `datetime` | no | — |  |  |
| `recibida_servidor` | `datetime` | no | `CURRENT_TIMESTAMP` |  |  |
| `estado` | `enum('PENDIENTE','APLICADA','RECHAZADA')` | no | `PENDIENTE` |  |  |
| `detalle_rechazo` | `varchar(200)` | sí | — |  |  |

**Clave primaria:** `(operacion_id)`

**Índices únicos:**
- `uq_cola_empresa` `(empresa_id, operacion_id)`
- `uq_cola_idempotencia` `(clave_idempotencia)`

**Otros índices:** `ix_cola_estado` `(empresa_id, estado, recibida_servidor)`.

**Claves foráneas:**
- `fk_cola_empresa`: `(empresa_id)` → `empresas(empresa_id)`
- `fk_cola_usuario_emp`: `(empresa_id, usuario_id)` → `usuarios(empresa_id, usuario_id)`

**Tablas que dependen de ella:** `descuadres_existencia`.

### descuadres_existencia

Existencias que no alcanzaron al aplicar una operación sincronizada tarde. Va con la cola; **no se usa todavía**.

*Uso en el back construido:* esquema previsto, sin uso en el back.

| Columna | Tipo | Nulo | Por defecto | Clave | Notas |
|---|---|---|---|---|---|
| `descuadre_id` | `bigint` (auto-incremento) | no | — | PK |  |
| `operacion_id` | `bigint` | no | — | FK→cola_sincronizacion |  |
| `empresa_id` | `int` | no | — |  | Empresa dueña de la fila (aislamiento multiempresa, ADR-0011). |
| `producto_id` | `int` | no | — | FK→productos |  |
| `solicitada` | `int` | no | — |  |  |
| `disponible` | `int` | no | — |  |  |
| `resultante` | `int` | no | — |  |  |
| `resuelto` | `BOOL` | no | `0` |  |  |

**Clave primaria:** `(descuadre_id)`

**Otros índices:** `ix_descuadres_pendientes` `(resuelto, descuadre_id)`.

**Claves foráneas:**
- `fk_desc_operacion_emp`: `(empresa_id, operacion_id)` → `cola_sincronizacion(empresa_id, operacion_id)`, al borrar: CASCADE
- `fk_desc_producto_emp`: `(empresa_id, producto_id)` → `productos(empresa_id, producto_id)`

**Restricciones `CHECK`:**
- `ck_desc_cantidad`: `(solicitada > 0)`

## Vistas

### v_existencias_criticas

Productos críticos o agotados, con su proveedor y su último ingreso. Alimenta el panel.

Columnas: `producto_id`, `empresa_id`, `codigo`, `nombre`, `presentacion`, `categoria`, `proveedor`, `contacto_proveedor`, `existencia`, `existencia_minima`, `estado_stock`, `costo`, `ultimo_ingreso`.

### v_inventario_valorizado

Existencias al costo y al precio de contado, utilidad potencial y lo pendiente de reposición (ADR-0019: la deuda de reposición no se resta del inventario). Base del informe de inventario valorizado.

Columnas: `producto_id`, `empresa_id`, `codigo`, `nombre`, `presentacion`, `categoria`, `existencia`, `costo`, `precio_contado`, `valor_al_costo`, `valor_a_precio_venta`, `utilidad_potencial`, `unidades_pendientes`, `valor_pendiente_al_costo`.

### v_precios_producto

**La vista central.** Para cada producto activo: precio de contado y de crédito, tratamiento y tarifa de IVA, umbral de exclusión en pesos (con la UVT del año), banderas `cerca_umbral` y `cruza_umbral_en_credito`, margen, porcentaje, imagen principal y si la tributación está sin configurar. El catálogo, la caja y las cotizaciones leen de aquí (ADR-0003, ADR-0029). Con el INC activo, `tarifa_*` y `total_*` usan la tarifa del INC; el INC no tiene umbral, así que `cerca_umbral` no se dispara con él.

Columnas: `producto_id`, `empresa_id`, `codigo`, `sku`, `nombre`, `presentacion`, `descripcion`, `codigo_barras`, `categoria_id`, `categoria`, `proveedor_id`, `proveedor`, `costo`, `existencia`, `existencia_minima`, `estado_stock`, `precio_contado`, `precio_credito`, `base_contado`, `base_credito`, `factor_contado`, `factor_credito`, `codigo_impuesto`, `tratamiento_iva`, `umbral_uvt`, `umbral_pesos`, `tributacion_sin_configurar`, `tarifa_contado`, `tarifa_credito`, `total_contado`, `total_credito`, `cerca_umbral`, `cerca_umbral_credito`, `cruza_umbral_en_credito`, `imagen_principal`, `margen_contado`, `margen_credito`, `precio_fijo_contado`, `precio_fijo_credito`, `porcentaje_contado`, `porcentaje_credito`, `regla_propia_contado`, `regla_propia_credito`, `clase_impuesto` (`IVA` o `INC`, la del impuesto del producto; con el interruptor del INC apagado la vista no da `INC`).

### v_regla_iva

Resuelve el impuesto aplicable a cada producto, una fila por producto. Orden: la regla del producto, la de categoría, el INC por defecto y la regla general. El INC por defecto es una fila virtual que apunta a `INC_8`, sin `regla_iva_id`, y solo existe si `empresa_config.responsable_inc` es verdadero y `INC_8` está activo (ADR-0038). Cada impuesto se activa con su interruptor: si la empresa no es responsable de IVA, un impuesto de clase IVA sale NO_GRAVADO con tarifa 0; si no es responsable del INC, sus reglas de clase INC no cuentan: se ignoran al elegir la ganadora y el producto lleva la regla que sigue (la de categoría o la general), como si la de INC no existiera. El umbral de exclusión solo cuenta si la empresa activó la exclusión (`empresa_config`).

Columnas: `producto_id`, `empresa_id`, `tipo_impuesto_id`, `codigo_impuesto`, `tratamiento`, `umbral_uvt`, `tarifa`, `regla_iva_id`, `responsable_iva`, `clase_impuesto`, `responsable_inc`.

### v_regla_margen

Resuelve, para cada producto y forma de pago, qué regla de ganancia manda. Precedencia: la del producto, luego categoría y proveedor, categoría, proveedor y general; a igual especificidad, la de vigencia más reciente. Es la base del precio (ADR-0003, ADR-0025).

Columnas: `producto_id`, `empresa_id`, `forma_pago`, `factor`, `forma_calculo`, `regla_id`, `precio_fijo`, `es_propia`.

### v_rotacion_inventario

Capital retenido en productos sin salida: unidades vendidas en 90 días y días sin salida.

Columnas: `producto_id`, `empresa_id`, `codigo`, `nombre`, `presentacion`, `categoria`, `existencia`, `costo`, `capital_retenido`, `unidades_pendientes`, `valor_pendiente_al_costo`, `unidades_vendidas_90d`, `dias_sin_salida`.

## Funciones

| Función | Parámetros | Devuelve | Qué hace | Uso en el back |
|---|---|---|---|---|
| `fn_valor_uvt` | `p_fecha DATE` | `DECIMAL(12,2)` | Valor de la UVT del año de la fecha (`uvt_anual`). | Sí (`ServicioTributario`) |
| `fn_sumar_dias_habiles` | `p_fecha DATE, p_dias INT` | `DATE` | Suma días hábiles a una fecha, saltando fines de semana y `calendario_habil`. | Sí (vigencia de cotizaciones) |
| `fn_es_habil` | `p_fecha DATE` | `TINYINT(1)` | Si la fecha es día hábil. | No |
| `fn_envio_sugerido` | `p_subtotal, p_iva DECIMAL(14,2), p_fecha DATE` | `DECIMAL(14,2)` | Costo de envío sugerido según `reglas_envio`. | No (el envío no está construido) |

No hay disparadores (`TRIGGER`) en el esquema.

## Datos que siembran las migraciones

- `roles`: ADMINISTRADOR, VENDEDOR, CLIENTE y SUPER_ADMIN.
- `tipos_impuesto`, `tipos_retencion`, `uvt_anual`, `calendario_habil`: ley publicada.
- `medios_pago`: efectivo, transferencia, tarjeta y el de sistema saldo a favor (por empresa, V40).
- `parametros_plataforma`: la duración de la prueba (`sgip.plataforma.prueba.dias` = 30).
- Datos de demostración (V8: la empresa 1, Black Steel Parts, con categorías, proveedores, productos y reglas) y los usuarios de la muestra (`muestra/datos/usuarios_muestra.sql`) no forman parte del esquema: se cargan aparte.


#!/usr/bin/env bash
# Comprueba contra una base real lo que la puesta a punto cambió en el
# esquema y que ninguna prueba de unidad puede ver: cada restricción nueva
# tiene que rechazar de verdad lo que dice rechazar.
#
# Se ejecuta sobre una base con la cadena V1 a V31 aplicada, las
# migraciones nuevas (V32 en adelante) aplicadas con el cliente `mysql` y
# los datos de demostración cargados.
#
#   bash verificar_puesta_a_punto.sh -u root -p
#   bash verificar_puesta_a_punto.sh -h 127.0.0.1 -u root -psecreto
#   bash verificar_puesta_a_punto.sh --socket=/tmp/my.sock
#
# Deja la base como la encontró: todo lo que crea lleva el prefijo PAP- y
# se borra al terminar, también cuando una comprobación falla. Cada tarea
# de la puesta a punto añade su sección y, si crea filas, su línea en
# `limpiar`. Úsalo en una base de desarrollo.
set -uo pipefail

CONEXION=("$@")

sin_aviso () { grep -v "Using a password on the command line interface" || true; }
ejecutar () { mysql "${CONEXION[@]}" --default-character-set=utf8mb4 sgip -e "$1" 2>&1 | sin_aviso; }
consulta () { mysql "${CONEXION[@]}" --default-character-set=utf8mb4 -N -B sgip -e "$1" 2>/dev/null; }
solo_error () { grep -m1 "^ERROR" <<<"$1" || echo "${1:-(sin salida)}"; }

fallos=0
primera_falla=""
ok ()    { echo "  ok    · $1"; }
falla () {
  echo "  FALLA · $1"
  fallos=$((fallos + 1))
  [[ -z "$primera_falla" ]] && primera_falla="$1"
}

# Cada `mysql -e` es una sesión propia: no hay una transacción que abarque
# el guion y deshacer con un ROLLBACK no es posible. La limpieza es un
# borrado por prefijo, de hija a madre, y corre al empezar (por si una
# ejecución anterior murió a medias) y al salir por cualquier camino.
limpiar () {
  local salida
  salida=$(
    {
      # Las reglas y la configuración cuelgan de la empresa de prueba y
      # van antes que ella; el tipo de impuesto de prueba, después de las
      # reglas que lo usan (la clave hacia el catálogo es RESTRICT).
      ejecutar "DELETE r FROM reglas_iva r JOIN empresas e ON e.empresa_id = r.empresa_id
                 WHERE e.nit LIKE 'PAP-%';"
      ejecutar "DELETE r FROM reglas_margen r JOIN empresas e ON e.empresa_id = r.empresa_id
                 WHERE e.nit LIKE 'PAP-%';"
      ejecutar "DELETE FROM tipos_impuesto WHERE codigo LIKE 'PAP-%';"
      # La bitácora de la plataforma apunta a la empresa con RESTRICT (V21).
      ejecutar "DELETE FROM auditoria_plataforma WHERE referencia LIKE 'PAP-%';"
      # La UVT de prueba que la sección de la V35 pone solo si falta la del
      # año en curso (ver más abajo).
      ejecutar "DELETE FROM uvt_anual WHERE resolucion LIKE 'PAP-%';"
      ejecutar "DELETE FROM productos   WHERE codigo LIKE 'PAP-%';"
      ejecutar "DELETE FROM proveedores WHERE nit    LIKE 'PAP-%';"
      ejecutar "DELETE FROM categorias  WHERE nombre LIKE 'PAP-%';"
      ejecutar "DELETE c FROM empresa_config c JOIN empresas e ON e.empresa_id = c.empresa_id
                 WHERE e.nit LIKE 'PAP-%';"
      ejecutar "DELETE FROM empresas    WHERE nit    LIKE 'PAP-%';"
    }
  )
  # Un borrado que se negó no puede pasar en silencio: dejaría filas que
  # la próxima ejecución leería como suyas.
  [[ -n "$salida" ]] && echo "  AVISO · la limpieza dejó filas PAP-: $(solo_error "$salida")"
  return 0
}
trap limpiar EXIT
trap 'exit 130' INT TERM
limpiar

# Una sentencia que DEBE ser rechazada por una restricción concreta. Se
# comprueban el código del motor y el nombre de la restricción: si la fila
# se rechaza por otra razón, la prueba no prueba lo que dice probar.
# $1 descripción · $2 código del motor · $3 restricción · $4 SQL
rechaza () {
  local salida; salida=$(ejecutar "$4")
  if [[ -z "$salida" ]]; then
    falla "$1 — la fila entró"
  elif [[ "$salida" != *"ERROR $2"* || "$salida" != *"$3"* ]]; then
    falla "$1 — rechazada, pero no por $3 (ERROR $2): $(solo_error "$salida")"
  else
    ok "$1"
  fi
}

# $1 descripción · $2 esperado · $3 obtenido
igual () {
  [[ "$2" == "$3" ]] && ok "$1" || falla "$1 — esperaba '$2' y obtuve '${3:-(nada)}'"
}

# $1 descripción · $2 SQL
acepta () {
  local salida; salida=$(ejecutar "$2")
  [[ -z "$salida" ]] && ok "$1" || falla "$1 — $(solo_error "$salida")"
}

CAT1=$(consulta "SELECT categoria_id FROM categorias WHERE empresa_id = 1 LIMIT 1;")
PRV1=$(consulta "SELECT proveedor_id FROM proveedores WHERE empresa_id = 1 LIMIT 1;")
if [[ -z "$CAT1" || -z "$PRV1" ]]; then
  echo "No hay categoría y proveedor de la empresa 1. ¿Están los datos de demostración?"
  exit 1
fi

# La empresa ajena se construye aquí y no se hereda de los datos de
# demostración, que pueden tener una sola.
ejecutar "INSERT INTO empresas (nit, razon_social, estado)
          VALUES ('PAP-900-1','Comercio de prueba de la puesta a punto','ACTIVA');" >/dev/null
AJENA=$(consulta "SELECT empresa_id FROM empresas WHERE nit = 'PAP-900-1';")
if [[ -z "$AJENA" ]]; then
  echo "No se pudo crear la empresa de prueba. ¿Está aplicada la V10?"
  exit 1
fi
ejecutar "INSERT INTO categorias (empresa_id, nombre, activa)
          VALUES ($AJENA, 'PAP- categoría', TRUE);" >/dev/null
ejecutar "INSERT INTO proveedores (empresa_id, razon_social, nit, plazo_dias,
                                   origen_lista, activo)
          VALUES ($AJENA, 'PAP- proveedor', 'PAP-800-1', 30, 'NINGUNO', TRUE);" >/dev/null
CAT2=$(consulta "SELECT categoria_id FROM categorias  WHERE empresa_id = $AJENA LIMIT 1;")
PRV2=$(consulta "SELECT proveedor_id FROM proveedores WHERE empresa_id = $AJENA LIMIT 1;")
if [[ -z "$CAT2" || -z "$PRV2" ]]; then
  echo "No se pudo crear la categoría y el proveedor de la empresa de prueba."
  exit 1
fi

# El SQL de un producto de prueba. Código y SKU son iguales y propios de
# cada fila, de modo que ninguna de las claves únicas del código y del SKU
# puede ser la que rechace: lo único que se repite es lo que se prueba.
# $1 empresa · $2 categoría · $3 proveedor · $4 código · $5 código de barras
# (NULL o 'texto' entre comillas)
producto () {
  echo "INSERT INTO productos (empresa_id, categoria_id, proveedor_id, codigo, sku,
                               nombre, presentacion, costo, existencia,
                               existencia_minima, activo, codigo_barras)
        VALUES ($1, $2, $3, '$4', '$4', 'Prueba PAP $4', 'unidad', 1000, 0, 0, TRUE, $5);"
}

# ── Un código de barras por empresa (V33) ──────────────────────────────
# Dos productos de la misma empresa con el mismo código de barras hacían
# que el lector del POS devolviera el que el motor encontrara primero. La
# V33 lo convierte en una clave única por empresa.
echo "── un código de barras por empresa (V33) ──"

salida=$(ejecutar "$(producto 1 "$CAT1" "$PRV1" PAP-B1 "'PAP-BARRAS-1'")")
if [[ -n "$salida" ]]; then
  falla "el primer producto con un código de barras no se pudo crear — $(solo_error "$salida")"
else
  ok "un producto con código de barras"
fi

rechaza "el mismo código de barras en la misma empresa" 1062 uq_productos_barras \
  "$(producto 1 "$CAT1" "$PRV1" PAP-B2 "'PAP-BARRAS-1'")"

acepta "el mismo código de barras en otra empresa" \
  "$(producto "$AJENA" "$CAT2" "$PRV2" PAP-B3 "'PAP-BARRAS-1'")"

acepta "un producto sin código de barras" \
  "$(producto 1 "$CAT1" "$PRV1" PAP-N1 NULL)"
acepta "y otro más sin código de barras en la misma empresa" \
  "$(producto 1 "$CAT1" "$PRV1" PAP-N2 NULL)"

# La clave única sirve también a la búsqueda del POS por empresa y código
# de barras, así que el índice simple de la V10 sobra y sobraría dos veces.
clave=$(consulta "SELECT COALESCE(GROUP_CONCAT(column_name ORDER BY seq_in_index), '(no existe)')
                    FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = 'productos'
                     AND index_name = 'uq_productos_barras' AND non_unique = 0;")
[[ "$clave" == "empresa_id,codigo_barras" ]] \
  && ok "la clave única cubre (empresa_id, codigo_barras)" \
  || falla "la clave uq_productos_barras no es única sobre (empresa_id, codigo_barras): '$clave'"

viejo=$(consulta "SELECT COUNT(*) FROM information_schema.statistics
                   WHERE table_schema = DATABASE() AND table_name = 'productos'
                     AND index_name = 'ix_productos_barras';")
[[ "${viejo:-1}" == "0" ]] \
  && ok "el índice simple ix_productos_barras ya no existe" \
  || falla "el índice simple ix_productos_barras sigue ahí"


# ── Los impuestos son opcionales (V34) ─────────────────────────────────
# Muchos comercios pequeños no están obligados a cobrar impuestos, así que
# una empresa tiene que poder vender sin configurar ninguno. Hasta la V34,
# un producto sin regla de IVA salía de la vista sin tratamiento ni
# tarifa y con el total vacío: la RN-25 lo tomaba por «no se puede vender».
# Ahora, sin regla, el total es el precio. Solo quien se declara
# responsable de IVA y se olvida de una regla recibe el aviso.
#
# Cada caso lee todo lo que la venta mira del producto, y comprueba aparte
# que el precio exista: un total nulo comparado con un precio nulo daría
# «igual» sin haber calculado nada.
echo
echo "── los impuestos son opcionales (V34) ──"

ejecutar "INSERT INTO empresa_config (empresa_id) VALUES ($AJENA);" >/dev/null
igual "una empresa nueva nace sin ser responsable de IVA" "0"   "$(consulta "SELECT responsable_iva FROM empresa_config WHERE empresa_id = $AJENA;")"

ejecutar "INSERT INTO reglas_margen (empresa_id, categoria_id, proveedor_id, forma_pago,
                                     forma_calculo, factor, vigente_desde)
          VALUES ($AJENA, NULL, NULL, 'CONTADO', 'SOBRE_COSTO', 1.5000, '2026-01-01'),
                 ($AJENA, NULL, NULL, 'CREDITO', 'SOBRE_COSTO', 1.6000, '2026-01-01');" >/dev/null
acepta "un producto de la empresa de prueba, a 1 000 de costo"   "$(producto "$AJENA" "$CAT2" "$PRV2" PAP-T1 NULL)"

# $1 = columnas o expresiones sobre la vista
fila () { consulta "SELECT $1 FROM v_precios_producto WHERE codigo = 'PAP-T1';"; }

# Lo que la venta tiene que poder leer en cada caso.
# $1 descripción · $2 tratamiento · $3 aviso · $4 total de contado en pesos,
# o «precio» si ha de ser igual al precio · $5 total a crédito en pesos
cobra () {
  local d="$1" tratamiento="$2" aviso="$3" contado="$4" credito="$5"
  igual "$d · el precio de contado existe" "1" "$(fila "precio_contado IS NOT NULL")"
  igual "$d · tratamiento" "$tratamiento" "$(fila "tratamiento_iva")"
  igual "$d · aviso de tributación sin configurar" "$aviso" "$(fila "tributacion_sin_configurar")"
  if [[ "$contado" == "precio" ]]; then
    igual "$d · el total de contado es el precio" "1" "$(fila "total_contado = precio_contado")"
    igual "$d · el total a crédito es el precio" "1" "$(fila "total_credito = precio_credito")"
  else
    igual "$d · el total de contado" "1" "$(fila "total_contado = $contado")"
    igual "$d · el total a crédito" "1" "$(fila "total_credito = $credito")"
  fi
}

igual "el precio de contado es el costo por 1,5" "1" "$(fila "precio_contado = 1500")"

# 1. No responsable de IVA y sin ninguna regla: vende sin impuesto y sin aviso.
cobra "no responsable y sin reglas" NO_GRAVADO 0 precio precio
igual "no responsable y sin reglas · la tarifa es cero" "1" "$(fila "tarifa_contado = 0")"

# 2. Responsable y sin regla: vende al precio y avisa de que falta la regla.
ejecutar "UPDATE empresa_config SET responsable_iva = TRUE WHERE empresa_id = $AJENA;" >/dev/null
cobra "responsable y sin reglas" NULL 1 precio precio
igual "responsable y sin reglas · la tarifa es cero, no nula" "1" "$(fila "tarifa_contado = 0")"

# 3. Responsable con la regla general del IVA al 19 %.
ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
          SELECT $AJENA, NULL, NULL, tipo_impuesto_id, '2026-01-01'
            FROM tipos_impuesto WHERE codigo = 'IVA_19';" >/dev/null
cobra "responsable con la regla general IVA_19" GRAVADO 0 1785 1904

# 4. La regla de un producto manda sobre la general.
PIDT=$(consulta "SELECT producto_id FROM productos WHERE codigo = 'PAP-T1';")
ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
          SELECT $AJENA, NULL, $PIDT, tipo_impuesto_id, '2026-01-01'
            FROM tipos_impuesto WHERE codigo = 'EXENTO';" >/dev/null
cobra "la regla del producto manda sobre la general" EXENTO 0 precio precio

# 5. Un tipo inactivo no cuenta: la regla del producto que lo usa se ignora
#    y manda la general, en lugar de dejar al producto sin ninguna.
ejecutar "INSERT INTO tipos_impuesto (codigo, nombre, tratamiento, tarifa, vigente_desde, activo)
          VALUES ('PAP-INACTIVO', 'Tipo de prueba inactivo', 'EXCLUIDO', 0.0000, '2026-01-01', FALSE);" >/dev/null
ejecutar "UPDATE reglas_iva SET tipo_impuesto_id =
            (SELECT tipo_impuesto_id FROM tipos_impuesto WHERE codigo = 'PAP-INACTIVO')
          WHERE empresa_id = $AJENA AND producto_id = $PIDT;" >/dev/null
cobra "un tipo inactivo no tapa la regla general" GRAVADO 0 1785 1904

# 6. Una regla vencida es como no tener regla.
ejecutar "UPDATE reglas_iva SET vigente_hasta = CURDATE() - INTERVAL 1 DAY
          WHERE empresa_id = $AJENA;" >/dev/null
cobra "con todas las reglas vencidas" NULL 1 precio precio

# 7. La regla de una categoría manda sobre la general.
ejecutar "DELETE FROM reglas_iva WHERE empresa_id = $AJENA;" >/dev/null
ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
          SELECT $AJENA, NULL, NULL, tipo_impuesto_id, '2026-01-01'
            FROM tipos_impuesto WHERE codigo = 'IVA_19';" >/dev/null
ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
          SELECT $AJENA, $CAT2, NULL, tipo_impuesto_id, '2026-01-01'
            FROM tipos_impuesto WHERE codigo = 'EXENTO';" >/dev/null
cobra "la regla de la categoría manda sobre la general" EXENTO 0 precio precio

# 8. Una regla que empieza mañana todavía no se aplica.
ejecutar "DELETE FROM reglas_iva WHERE empresa_id = $AJENA;" >/dev/null
ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
          SELECT $AJENA, NULL, NULL, tipo_impuesto_id, CURDATE() + INTERVAL 1 DAY
            FROM tipos_impuesto WHERE codigo = 'IVA_19';" >/dev/null
cobra "con una regla que empieza mañana" NULL 1 precio precio

# 9. Quien deja de ser responsable de IVA teniendo reglas no cobra nada y no
#    recibe aviso: la regla sigue ahí, pero no se aplica.
ejecutar "DELETE FROM reglas_iva WHERE empresa_id = $AJENA;" >/dev/null
ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
          SELECT $AJENA, NULL, NULL, tipo_impuesto_id, '2026-01-01'
            FROM tipos_impuesto WHERE codigo = 'IVA_19';" >/dev/null
cobra "responsable con la regla general IVA_19 (otra vez)" GRAVADO 0 1785 1904
ejecutar "UPDATE empresa_config SET responsable_iva = FALSE WHERE empresa_id = $AJENA;" >/dev/null
cobra "deja de ser responsable teniendo reglas" NO_GRAVADO 0 precio precio
igual "deja de ser responsable teniendo reglas · la tarifa es cero" "1" "$(fila "tarifa_contado = 0")"

# 10. Una empresa sin fila en empresa_config tampoco deja a sus productos sin
#     fila ni con el total vacío: se trata como no responsable.
ejecutar "INSERT INTO empresas (nit, razon_social, estado)
          VALUES ('PAP-900-2','Comercio de prueba sin configuración','ACTIVA');" >/dev/null
SINCFG=$(consulta "SELECT empresa_id FROM empresas WHERE nit = 'PAP-900-2';")
ejecutar "INSERT INTO categorias (empresa_id, nombre, activa) VALUES ($SINCFG, 'PAP- sin configuración', TRUE);" >/dev/null
ejecutar "INSERT INTO proveedores (empresa_id, razon_social, nit, plazo_dias, origen_lista, activo)
          VALUES ($SINCFG, 'PAP- proveedor 2', 'PAP-800-2', 30, 'NINGUNO', TRUE);" >/dev/null
CAT3=$(consulta "SELECT categoria_id FROM categorias  WHERE empresa_id = $SINCFG LIMIT 1;")
PRV3=$(consulta "SELECT proveedor_id FROM proveedores WHERE empresa_id = $SINCFG LIMIT 1;")
ejecutar "INSERT INTO reglas_margen (empresa_id, categoria_id, proveedor_id, forma_pago,
                                     forma_calculo, factor, vigente_desde)
          VALUES ($SINCFG, NULL, NULL, 'CONTADO', 'SOBRE_COSTO', 1.5000, '2026-01-01'),
                 ($SINCFG, NULL, NULL, 'CREDITO', 'SOBRE_COSTO', 1.6000, '2026-01-01');" >/dev/null
acepta "un producto en una empresa sin fila de configuración" \
  "$(producto "$SINCFG" "$CAT3" "$PRV3" PAP-S1 NULL)"
sin_fila () { consulta "SELECT $1 FROM v_precios_producto WHERE codigo = 'PAP-S1';"; }
igual "sin fila de configuración · el producto sale en la vista, una sola vez" "1" \
  "$(consulta "SELECT COUNT(*) FROM v_precios_producto WHERE codigo = 'PAP-S1';")"
igual "sin fila de configuración · tratamiento" "NO_GRAVADO" "$(sin_fila "tratamiento_iva")"
igual "sin fila de configuración · aviso" "0" "$(sin_fila "tributacion_sin_configurar")"
igual "sin fila de configuración · el total es el precio" "1" \
  "$(sin_fila "precio_contado IS NOT NULL AND total_contado = precio_contado")"

# ── Las líneas de venta y de cotización guardan NO_GRAVADO ──────────────
# La vista da NO_GRAVADO a quien no es responsable de IVA, y el punto de
# venta copia ese tratamiento a la línea. Hasta la V34 la columna solo
# admitía GRAVADO, EXCLUIDO y EXENTO, y esa venta habría fallado al
# guardarse. Se prueba con filas de verdad dentro de una transacción que se
# deshace, y se mira además el tipo y el valor por omisión.
echo
echo "── las líneas de venta y de cotización admiten NO_GRAVADO (V34) ──"
for tabla in venta_items cotizacion_items; do
  tipo=$(consulta "SELECT column_type FROM information_schema.columns
                    WHERE table_schema = DATABASE() AND table_name = '$tabla'
                      AND column_name = 'tratamiento_iva';")
  [[ "$tipo" == *"'NO_GRAVADO'"* ]] \
    && ok "$tabla.tratamiento_iva admite NO_GRAVADO" \
    || falla "$tabla.tratamiento_iva no admite NO_GRAVADO: $tipo"
  igual "$tabla.tratamiento_iva sigue sin admitir nulos y con GRAVADO por omisión" \
    "NO|GRAVADO" \
    "$(consulta "SELECT CONCAT(is_nullable, '|', column_default) FROM information_schema.columns
                  WHERE table_schema = DATABASE() AND table_name = '$tabla'
                    AND column_name = 'tratamiento_iva';")"
done

PIDB=$(consulta "SELECT producto_id FROM productos WHERE codigo = 'PAP-N1';")
acepta "una línea de venta con NO_GRAVADO se guarda" \
  "START TRANSACTION;
   INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, forma_pago)
   SELECT 1, 'PAP-V1', (SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1),
          (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1), 'CONTADO';
   INSERT INTO venta_items (venta_id, empresa_id, producto_id, cantidad, precio_unitario,
                            costo_unitario, tarifa_iva, tratamiento_iva, subtotal, valor_iva, utilidad)
   VALUES (LAST_INSERT_ID(), 1, $PIDB, 1, 1500, 1000, 0, 'NO_GRAVADO', 1500, 0, 500);
   ROLLBACK;"
acepta "una línea de cotización con NO_GRAVADO se guarda" \
  "START TRANSACTION;
   INSERT INTO cotizaciones (empresa_id, consecutivo, cliente_id, usuario_id)
   SELECT 1, 'PAP-C1', (SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1),
          (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1);
   INSERT INTO cotizacion_items (cotizacion_id, empresa_id, producto_id, cantidad,
                                 precio_unitario, tarifa_iva, tratamiento_iva,
                                 subtotal, valor_iva)
   VALUES (LAST_INSERT_ID(), 1, $PIDB, 1, 1500, 0, 'NO_GRAVADO', 1500, 0);
   ROLLBACK;"
rechaza "y un tratamiento inventado sigue rechazado" 1265 tratamiento_iva \
  "START TRANSACTION;
   INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, forma_pago)
   SELECT 1, 'PAP-V2', (SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1),
          (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1), 'CONTADO';
   INSERT INTO venta_items (venta_id, empresa_id, producto_id, cantidad, precio_unitario,
                            costo_unitario, tarifa_iva, tratamiento_iva, subtotal, valor_iva, utilidad)
   VALUES (LAST_INSERT_ID(), 1, $PIDB, 1, 1500, 1000, 0, 'INVENTADO', 1500, 0, 500);
   ROLLBACK;"

# ── Un año sin UVT avisa y no impide vender (V35) ───────────────────────
# La UVT solo cambia el cálculo de la empresa responsable de IVA que activó
# la exclusión por umbral; sin la cifra no se puede demostrar la exclusión
# y se cobra la tarifa. Que falte no debe impedir vender a nadie: avisa. La
# V35 hace que `tributacion_sin_configurar` valga 1 para esos productos, y
# solo para ellos, mientras `fn_valor_uvt(CURDATE())` sea nulo.
#
# El guion no depende del año en que corre. `fn_valor_uvt(CURDATE())` mira
# la UVT del año en curso, y los datos de demostración traen solo 2025 y
# 2026: el 1 de enero de 2027 la fila no existiría y las comprobaciones
# «con UVT» fallarían por una razón ajena. Por eso, si falta la del año en
# curso, se pone una de prueba (con prefijo PAP- en la resolución, que
# `limpiar` retira). El caso «sin UVT» no depende de lo que haya: borra la
# fila del año en curso dentro de una transacción que se deshace.
echo
echo "── un año sin UVT avisa y no impide vender (V35) ──"

ejecutar "INSERT INTO uvt_anual (anio, valor, resolucion)
          SELECT YEAR(CURDATE()), 52374.00, 'PAP- UVT de prueba'
           WHERE NOT EXISTS (SELECT 1 FROM uvt_anual WHERE anio = YEAR(CURDATE()));" >/dev/null
igual "la UVT del año en curso está cargada" "1" \
  "$(consulta "SELECT COUNT(*) FROM uvt_anual WHERE anio = YEAR(CURDATE());")"

# Crea una empresa de prueba con su configuración, categoría, proveedor y
# las dos reglas de ganancia (costo 1 000 → precio 1 500), y deja sus
# identificadores en E_ID, E_CAT y E_PRV. No se llama en una subcapa
# `$(...)` porque las variables se perderían.
# $1 NIT · $2 responsable de IVA · $3 aplica la exclusión por umbral
nueva_empresa () {
  ejecutar "INSERT INTO empresas (nit, razon_social, estado)
            VALUES ('$1','Comercio de prueba de la UVT','ACTIVA');" >/dev/null
  E_ID=$(consulta "SELECT empresa_id FROM empresas WHERE nit = '$1';")
  ejecutar "INSERT INTO empresa_config (empresa_id, responsable_iva, aplica_exclusion_umbral)
            VALUES ($E_ID, $2, $3);" >/dev/null
  ejecutar "INSERT INTO categorias (empresa_id, nombre, activa)
            VALUES ($E_ID, 'PAP- categoría UVT', TRUE);" >/dev/null
  ejecutar "INSERT INTO proveedores (empresa_id, razon_social, nit, plazo_dias,
                                     origen_lista, activo)
            VALUES ($E_ID, 'PAP- proveedor UVT', 'PAP-800-$E_ID', 30, 'NINGUNO', TRUE);" >/dev/null
  E_CAT=$(consulta "SELECT categoria_id FROM categorias  WHERE empresa_id = $E_ID LIMIT 1;")
  E_PRV=$(consulta "SELECT proveedor_id FROM proveedores WHERE empresa_id = $E_ID LIMIT 1;")
  ejecutar "INSERT INTO reglas_margen (empresa_id, categoria_id, proveedor_id, forma_pago,
                                       forma_calculo, factor, vigente_desde)
            VALUES ($E_ID, NULL, NULL, 'CONTADO', 'SOBRE_COSTO', 1.5000, '2026-01-01'),
                   ($E_ID, NULL, NULL, 'CREDITO', 'SOBRE_COSTO', 1.6000, '2026-01-01');" >/dev/null
}

# Una regla de IVA. $1 empresa · $2 producto (o NULL, para toda la empresa)
# · $3 código del tipo de impuesto
regla_de () {
  ejecutar "INSERT INTO reglas_iva (empresa_id, categoria_id, producto_id, tipo_impuesto_id, vigente_desde)
            SELECT $1, NULL, $2, tipo_impuesto_id, '2026-01-01'
              FROM tipos_impuesto WHERE codigo = '$3';" >/dev/null
}

# Empresa 1: responsable de IVA con la exclusión por umbral activada. Dos
# productos con regla propia: uno excluido hasta el umbral y otro gravado.
nueva_empresa "PAP-901-1" TRUE TRUE
EMP_UVT=$E_ID
acepta "un producto de la responsable con exclusión" "$(producto "$EMP_UVT" "$E_CAT" "$E_PRV" PAP-U1 NULL)"
acepta "un producto gravado de la misma empresa"     "$(producto "$EMP_UVT" "$E_CAT" "$E_PRV" PAP-U2 NULL)"
regla_de "$EMP_UVT" "$(consulta "SELECT producto_id FROM productos WHERE codigo = 'PAP-U1';")" EXCL_UMBRAL_PC
regla_de "$EMP_UVT" "$(consulta "SELECT producto_id FROM productos WHERE codigo = 'PAP-U2';")" IVA_19

# Empresa 2: también con la regla de umbral para toda la empresa, pero sin
# ser responsable de IVA. Más abajo pasa a ser responsable sin la exclusión.
nueva_empresa "PAP-901-2" FALSE FALSE
EMP_OTRA=$E_ID
acepta "un producto de la empresa que no es responsable" \
  "$(producto "$EMP_OTRA" "$E_CAT" "$E_PRV" PAP-U3 NULL)"
regla_de "$EMP_OTRA" NULL EXCL_UMBRAL_PC

# Lo que la venta mira de un producto: tratamiento, aviso, y si cobra la
# tarifa del 19 % y el total correspondiente.
# $1 código · $2 sentencias previas, dentro de la transacción (puede ir vacío)
estado () {
  consulta "START TRANSACTION; $2
            SELECT CONCAT_WS('|', COALESCE(tratamiento_iva, 'nulo'), tributacion_sin_configurar,
                             tarifa_contado = 0.19, total_contado = 1785)
              FROM v_precios_producto WHERE codigo = '$1';
            ROLLBACK;"
}
# La misma lectura con el año en curso sin UVT: la fila se borra dentro de la
# transacción y el ROLLBACK la devuelve.
sin_uvt () { estado "$1" "DELETE FROM uvt_anual WHERE anio = YEAR(CURDATE());"; }

# Con la UVT del año en curso cargada, nada avisa.
igual "con UVT · la excluida hasta el umbral: sin aviso y sin impuesto" \
  "EXCLUIDO_HASTA_UMBRAL|0|0|0" "$(estado PAP-U1 "")"
igual "con UVT · la gravada: sin aviso" "GRAVADO|0|1|1" "$(estado PAP-U2 "")"
igual "con UVT · la que no es responsable: sin aviso" "NO_GRAVADO|0|0|0" "$(estado PAP-U3 "")"

# Sin la UVT del año en curso: solo la excluida hasta el umbral avisa, y se
# cobra la tarifa (el tratamiento conservador de la V5): el aviso no
# cambia el cálculo ni impide vender.
igual "sin UVT · la excluida hasta el umbral avisa y se cobra la tarifa" \
  "EXCLUIDO_HASTA_UMBRAL|1|1|1" "$(sin_uvt PAP-U1)"
igual "sin UVT · la gravada no avisa" "GRAVADO|0|1|1" "$(sin_uvt PAP-U2)"
igual "sin UVT · la de la empresa que no es responsable no avisa" \
  "NO_GRAVADO|0|0|0" "$(sin_uvt PAP-U3)"

# La responsable que no activó la exclusión por umbral: la V12 trata el tipo
# como gravado, la UVT no le sirve y no hay de qué avisar.
ejecutar "UPDATE empresa_config SET responsable_iva = TRUE, aplica_exclusion_umbral = FALSE
           WHERE empresa_id = $EMP_OTRA;" >/dev/null
igual "sin UVT · la responsable sin la exclusión activada no avisa" \
  "GRAVADO|0|1|1" "$(sin_uvt PAP-U3)"

# Tras el ROLLBACK la fila volvió y nadie avisa.
igual "la UVT del año en curso sigue cargada tras deshacer el borrado" "1" \
  "$(consulta "SELECT COUNT(*) FROM uvt_anual WHERE anio = YEAR(CURDATE());")"
igual "tras el ROLLBACK ningún producto de prueba avisa" "0" \
  "$(consulta "SELECT COUNT(*) FROM v_precios_producto
                WHERE codigo LIKE 'PAP-U%' AND tributacion_sin_configurar = 1;")"

# La vista devuelve una fila por producto activo, también donde no hay regla,
# y ninguna de más: un LEFT JOIN mal puesto duplicaría los productos.
for e in 1 "$AJENA"; do
  igual "la empresa $e: una fila por producto activo" "1"     "$(consulta "SELECT (SELECT COUNT(*) FROM v_precios_producto WHERE empresa_id = $e)
                      = (SELECT COUNT(*) FROM productos WHERE empresa_id = $e AND activo = 1);")"
done

# ── El bloqueo de una cuenta caduca (V37) ──────────────────────────────
# La columna guarda el instante que escribe la aplicación (nunca el motor), y
# el super administrador puede desbloquear a un usuario: esa decisión entra en
# la bitácora de la plataforma, cuyas dos restricciones estaban cerradas.
echo "── el bloqueo de una cuenta caduca (V37) ──"

igual "usuarios.bloqueado_en admite nulo y no tiene valor por omisión" "YES|NULL" \
  "$(consulta "SELECT CONCAT(is_nullable, '|', IFNULL(column_default, 'NULL'))
                 FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'usuarios'
                  AND column_name = 'bloqueado_en';")"

USU=$(consulta "SELECT usuario_id FROM usuarios LIMIT 1;")
if [[ -z "$USU" ]]; then
  echo "No hay ningún usuario para firmar la bitácora. ¿Están los datos de demostración?"
  exit 1
fi

bitacora () {
  echo "INSERT INTO auditoria_plataforma
          (usuario_id, empresa_id, accion, entidad, referencia, valor_anterior, valor_nuevo)
        VALUES ($USU, $1, '$2', 'usuarios', '$3', $4, 'DESBLOQUEADO');"
}

acepta "desbloquear a un usuario de una empresa entra en la bitácora" \
  "$(bitacora "$AJENA" USUARIO_DESBLOQUEO PAP-D1 "'BLOQUEADO'")"
rechaza "un desbloqueo sin empresa" 3819 ck_auditoria_plataforma_ambito \
  "$(bitacora NULL USUARIO_DESBLOQUEO PAP-D2 "'BLOQUEADO'")"
rechaza "un desbloqueo sin el estado anterior" 3819 ck_auditoria_plataforma_cambio \
  "$(bitacora "$AJENA" USUARIO_DESBLOQUEO PAP-D3 NULL)"
# Las restricciones se volvieron a escribir: lo anterior tiene que seguir negado.
rechaza "un cambio de UVT atribuido a una empresa sigue rechazado" 3819 ck_auditoria_plataforma_ambito \
  "$(bitacora "$AJENA" UVT_CAMBIO PAP-D4 "'1'")"
rechaza "una activación sin estado anterior sigue rechazada" 3819 ck_auditoria_plataforma_cambio \
  "$(bitacora "$AJENA" EMPRESA_ACTIVACION PAP-D5 NULL)"

# ── El domicilio, el producto nuevo y el encargo entregado (V45) ────────
# La V45 siembra «Sin proveedor» y «Sin categoría» para las empresas que ya
# existían (el producto que se crea dentro de la venta los necesita y la
# venta nunca los crea), y sus restricciones tienen que rechazar de verdad.
# Solo se mira la empresa 1, la de los datos de demostración, que existía antes de la V45: las
# empresas que otros guiones de esta cadena crean después (aislamiento, importación, panel y la PAP-900-1
# de este) no pasan por la V45 ni por el alta, y no llevan siembra.
echo
echo "── el domicilio, el producto nuevo y el encargo entregado (V45) ──"

igual "la empresa 1, anterior a la V45, tiene su proveedor (por su NIT) y su categoría (por su marca) genéricos, una vez" "1|1" \
  "$(consulta "SELECT CONCAT((SELECT COUNT(*) FROM proveedores p
                               WHERE p.empresa_id = 1 AND p.nit = 'SIN-PROVEEDOR'), '|',
                              (SELECT COUNT(*) FROM categorias c
                               WHERE c.empresa_id = 1 AND c.generica = TRUE));")"

VENTA_V45="INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, forma_pago, tipo_entrega)
   SELECT 1, 'PAP-V45', (SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1),
          (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1), 'CONTADO', 'DOMICILIO';"
acepta "un domicilio completo y sin entregar se guarda"   "START TRANSACTION;
   $VENTA_V45
   INSERT INTO domicilios_venta (venta_id, empresa_id, direccion, ciudad, telefono, recibe)
   VALUES (LAST_INSERT_ID(), 1, 'Calle 1 # 2-3', 'Cali', '3001112233', 'Ana');
   ROLLBACK;"
rechaza "un domicilio con la dirección en blanco" 3819 ck_domicilios_texto   "START TRANSACTION;
   $VENTA_V45
   INSERT INTO domicilios_venta (venta_id, empresa_id, direccion, ciudad, telefono, recibe)
   VALUES (LAST_INSERT_ID(), 1, '  ', 'Cali', '3001112233', 'Ana');
   ROLLBACK;"
rechaza "una entrega con el momento y sin quien entregó" 3819 ck_domicilios_entrega   "START TRANSACTION;
   $VENTA_V45
   INSERT INTO domicilios_venta (venta_id, empresa_id, direccion, ciudad, telefono, recibe, entregado_en)
   VALUES (LAST_INSERT_ID(), 1, 'Calle 1 # 2-3', 'Cali', '3001112233', 'Ana', '2026-11-12 10:00:00');
   ROLLBACK;"
rechaza "un pago contra entrega en una venta del mostrador" 3819 ck_ventas_contra_entrega   "START TRANSACTION;
   INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, forma_pago, tipo_entrega,
                       pago_contra_entrega)
   SELECT 1, 'PAP-V46', (SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1),
          (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1), 'CONTADO', 'MOSTRADOR', TRUE;
   ROLLBACK;"
rechaza "la entrega de un encargo en una línea que no lo es" 3819 ck_venitems_encargo_entregado   "START TRANSACTION;
   $VENTA_V45
   INSERT INTO venta_items (venta_id, empresa_id, producto_id, cantidad, precio_unitario, costo_unitario,
                            tarifa_iva, tratamiento_iva, subtotal, valor_iva, utilidad,
                            encargo_entregado_en, encargo_entregado_por)
   VALUES (LAST_INSERT_ID(), 1, $PIDB, 1, 1500, 1000, 0, 'NO_GRAVADO', 1500, 0, 500, '2026-11-12 10:00:00',
           (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1));
   ROLLBACK;"

# ── Devoluciones y saldo a favor (V46) ──────────────────────────────────
# Lo que la V46 impide aunque la aplicación se equivoque: un saldo negativo, un movimiento del saldo sin
# su origen, una devolución sin motivo, un reembolso de cero y un saldo de un cliente de otra empresa. Las
# filas se crean dentro de una transacción que se deshace, como en la sección de la V45; solo se mira la
# empresa 1, que existía antes de la V46.
echo
echo "── devoluciones y saldo a favor (V46) ──"

VENTA_V46="INSERT INTO ventas (empresa_id, consecutivo, cliente_id, usuario_id, forma_pago, tipo_entrega)
   SELECT 1, 'PAP-V46D', (SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1),
          (SELECT usuario_id FROM usuarios WHERE empresa_id = 1 LIMIT 1), 'CONTADO', 'MOSTRADOR';
   SET @venta_v46 = LAST_INSERT_ID();"
DEVOLUCION_V46="INSERT INTO devoluciones (empresa_id, consecutivo, venta_id, motivo, autorizado_por, registrado_por,
                              creado_en, clave_idempotencia, huella_carga, estado_resultante, saldo_por_cobrar)
   SELECT 1, 'PAP-D46', @venta_v46, 'Prueba', u.usuario_id, u.usuario_id, '2026-11-12 09:00:00',
          '00000000-0000-0000-0000-0000000046aa', REPEAT('0', 64), 'ANULADA', 0
     FROM usuarios u WHERE u.empresa_id = 1 LIMIT 1;
   SET @devolucion_v46 = LAST_INSERT_ID();"
CLIENTE1=$(consulta "SELECT cliente_id FROM clientes WHERE empresa_id = 1 LIMIT 1;")

igual "una venta admite el estado DEVUELTA_PARCIAL" "enum('REGISTRADA','ANULADA','DEVUELTA_PARCIAL')"   "$(consulta "SELECT column_type FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'ventas' AND column_name = 'estado';")"
acepta "una devolución con motivo, venta, autorizador y quien la hizo se guarda" "START TRANSACTION;
   $VENTA_V46
   $DEVOLUCION_V46
   ROLLBACK;"
rechaza "una devolución con el motivo en blanco" 3819 ck_devoluciones_motivo "START TRANSACTION;
   $VENTA_V46
   INSERT INTO devoluciones (empresa_id, consecutivo, venta_id, motivo, autorizado_por, registrado_por, creado_en,
                             clave_idempotencia, huella_carga, estado_resultante, saldo_por_cobrar)
   SELECT 1, 'PAP-D46B', @venta_v46, '   ', u.usuario_id, u.usuario_id, '2026-11-12 09:00:00',
          '00000000-0000-0000-0000-0000000046bb', REPEAT('0', 64), 'ANULADA', 0
     FROM usuarios u WHERE u.empresa_id = 1 LIMIT 1;
   ROLLBACK;"
rechaza "la misma clave de idempotencia dos veces en la empresa" 1062 uq_devoluciones_idempotencia "START TRANSACTION;
   $VENTA_V46
   $DEVOLUCION_V46
   INSERT INTO devoluciones (empresa_id, consecutivo, venta_id, motivo, autorizado_por, registrado_por, creado_en,
                             clave_idempotencia, huella_carga, estado_resultante, saldo_por_cobrar)
   SELECT 1, 'PAP-D46C', @venta_v46, 'Prueba', u.usuario_id, u.usuario_id, '2026-11-12 09:00:00',
          '00000000-0000-0000-0000-0000000046aa', REPEAT('0', 64), 'ANULADA', 0
     FROM usuarios u WHERE u.empresa_id = 1 LIMIT 1;
   ROLLBACK;"
rechaza "un reembolso de cero pesos" 3819 ck_reembolsos_monto "START TRANSACTION;
   $VENTA_V46
   $DEVOLUCION_V46
   INSERT INTO reembolsos (devolucion_id, empresa_id, medio_id, monto)
   SELECT @devolucion_v46, 1, m.medio_id, 0 FROM medios_pago m WHERE m.empresa_id = 1 LIMIT 1;
   ROLLBACK;"
rechaza "un ítem de devolución con cero unidades" 3819 ck_devitems_importes "START TRANSACTION;
   $VENTA_V46
   $DEVOLUCION_V46
   INSERT INTO devolucion_items (devolucion_id, empresa_id, producto_id, cantidad, valor)
   SELECT @devolucion_v46, 1, p.producto_id, 0, 100 FROM productos p WHERE p.empresa_id = 1 LIMIT 1;
   ROLLBACK;"
rechaza "un saldo a favor negativo" 3819 ck_saldos_cliente_saldo "START TRANSACTION;
   INSERT INTO saldos_cliente (empresa_id, cliente_id, saldo) VALUES (1, $CLIENTE1, -1);
   ROLLBACK;"
rechaza "el saldo a favor de un cliente de otra empresa" 1452 fk_saldos_cliente_emp "START TRANSACTION;
   INSERT INTO saldos_cliente (empresa_id, cliente_id, saldo) VALUES ($AJENA, $CLIENTE1, 10);
   ROLLBACK;"
rechaza "un abono al saldo que no viene de una devolución" 3819 ck_movsaldo_origen "START TRANSACTION;
   INSERT INTO movimientos_saldo (empresa_id, cliente_id, tipo, monto, creado_en)
   VALUES (1, $CLIENTE1, 'ABONO', 100, '2026-11-12 09:00:00');
   ROLLBACK;"
rechaza "un uso del saldo que no se hizo en una venta" 3819 ck_movsaldo_origen "START TRANSACTION;
   $VENTA_V46
   $DEVOLUCION_V46
   INSERT INTO movimientos_saldo (empresa_id, cliente_id, tipo, monto, devolucion_id, creado_en)
   VALUES (1, $CLIENTE1, 'USO', 100, @devolucion_v46, '2026-11-12 09:00:00');
   ROLLBACK;"

# ── Los datos de la empresa, su identidad con tipo y la copia en la venta (V48) ─
# El tipo del documento (NIT o CC) lo cierra un ENUM; el cambio de identidad de
# una empresa entra en la bitácora de la plataforma con la misma regla de las
# demás acciones de empresa (con empresa y con valor anterior), y la venta
# gana las cinco columnas de la copia, todas nulas.
echo "── los datos de la empresa y la copia en la venta (V48) ──"

igual "empresas.tipo_documento es NIT o CC, no admite nulo y por omisión es NIT" \
  "enum('NIT','CC')|NO|NIT" \
  "$(consulta "SELECT CONCAT(column_type, '|', is_nullable, '|', column_default)
                 FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'empresas'
                  AND column_name = 'tipo_documento';")"
igual "el nombre comercial (150) y la dirección (200) de la empresa admiten nulo" "150|200|2" \
  "$(consulta "SELECT CONCAT(MAX(IF(column_name = 'nombre_comercial', character_maximum_length, 0)), '|',
                            MAX(IF(column_name = 'direccion', character_maximum_length, 0)), '|',
                            COUNT(*))
                 FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'empresas'
                  AND column_name IN ('nombre_comercial', 'direccion') AND is_nullable = 'YES';")"
igual "la venta lleva cinco columnas de la copia de la empresa, todas nulas" "5" \
  "$(consulta "SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'ventas' AND is_nullable = 'YES'
                  AND column_name IN ('empresa_nombre', 'empresa_tipo_documento', 'empresa_nit',
                                      'empresa_direccion', 'empresa_telefono');")"
igual "las columnas de la copia miden lo que miden las de la empresa" "160|20|200|20" \
  "$(consulta "SELECT CONCAT(MAX(IF(column_name = 'empresa_nombre', character_maximum_length, 0)), '|',
                            MAX(IF(column_name = 'empresa_nit', character_maximum_length, 0)), '|',
                            MAX(IF(column_name = 'empresa_direccion', character_maximum_length, 0)), '|',
                            MAX(IF(column_name = 'empresa_telefono', character_maximum_length, 0)))
                 FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'ventas';")"

rechaza "un tipo de documento de empresa que no es NIT ni CC" 1265 tipo_documento \
  "UPDATE empresas SET tipo_documento = 'RUT' WHERE empresa_id = $AJENA;"
acepta "una empresa puede identificarse con CC" \
  "UPDATE empresas SET tipo_documento = 'CC' WHERE empresa_id = $AJENA;
   UPDATE empresas SET tipo_documento = 'NIT' WHERE empresa_id = $AJENA;"

identidad () {
  echo "INSERT INTO auditoria_plataforma
          (usuario_id, empresa_id, accion, entidad, campo, referencia, valor_anterior, valor_nuevo, motivo)
        VALUES ($USU, $1, 'CAMBIO_IDENTIDAD_EMPRESA', 'empresas', 'nit', '$2', $3, '800555111',
                'Corrección pedida por la tienda');"
}

acepta "un cambio de identidad de una empresa entra en la bitácora, con su campo" \
  "$(identidad "$AJENA" PAP-V48-1 "'900123456'")"
rechaza "un cambio de identidad sin empresa" 3819 ck_auditoria_plataforma_ambito \
  "$(identidad NULL PAP-V48-2 "'900123456'")"
rechaza "un cambio de identidad sin el valor anterior" 3819 ck_auditoria_plataforma_cambio \
  "$(identidad "$AJENA" PAP-V48-3 NULL)"
rechaza "una acción que el ENUM no conoce" 1265 accion \
  "INSERT INTO auditoria_plataforma (usuario_id, empresa_id, accion, entidad, referencia, valor_anterior)
   VALUES ($USU, $AJENA, 'CAMBIO_DE_NIT', 'empresas', 'PAP-V48-4', 'x');"
# Las restricciones se volvieron a escribir: lo anterior tiene que seguir negado.
rechaza "un cambio de UVT atribuido a una empresa sigue rechazado tras la V48" 3819 ck_auditoria_plataforma_ambito \
  "$(bitacora "$AJENA" UVT_CAMBIO PAP-V48-5 "'1'")"
rechaza "un desbloqueo sin el estado anterior sigue rechazado tras la V48" 3819 ck_auditoria_plataforma_cambio \
  "$(bitacora "$AJENA" USUARIO_DESBLOQUEO PAP-V48-6 NULL)"

echo
if [[ "$fallos" -eq 0 ]]; then
  echo "TODO EN VERDE"
  exit 0
fi
echo "::error title=Puesta a punto del esquema::$fallos comprobación(es) fallaron · la primera: $primera_falla"
echo "$fallos comprobación(es) fallaron"
exit 1

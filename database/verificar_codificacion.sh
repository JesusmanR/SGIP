#!/usr/bin/env bash
# Comprueba que los textos con tilde llegaron a la base como UTF-8 y no
# como «M├│viles» (H-2 del recorrido e2e).
#
# Se ejecuta sobre una base con la cadena V1 a V31 aplicada con
# `aplicar.sh` (con o sin datos de demostración):
#
#   bash verificar_codificacion.sh -u root -p
#   bash verificar_codificacion.sh --socket=/tmp/my.sock
#
# Es de solo lectura. Todas las comparaciones son por bytes (HEX, CAST AS
# BINARY): un literal con tilde escrito aquí pasaría por el mismo cliente
# que se quiere vigilar y no probaría nada.
#
# Qué mide:
#   1. los bytes exactos de tres textos sembrados en migraciones que no
#      llevaban `SET NAMES` (V9 y V12);
#   2. ninguna columna de texto, comentario, vista o rutina contiene los
#      restos típicos de un UTF-8 leído como cp850 (├ ┬) o como cp1252
#      (Ã Â), ni el carácter de reemplazo;
#   3. toda vista, rutina y disparador se creó con el cliente en utf8mb4:
#      es la huella que deja cada archivo cargado, aunque su texto no
#      tenga tildes a la vista.
set -uo pipefail

CONEXION=("$@")

consulta () { mysql "${CONEXION[@]}" --default-character-set=utf8mb4 -N -B sgip -e "$1" 2>/dev/null | tr -d '\r'; }

fallos=0
ok ()    { echo "  ok    · $1"; }
falla () { echo "  FALLA · $1"; fallos=$((fallos + 1)); }
igual () { # $1 descripción · $2 esperado · $3 obtenido
  if [[ "$2" == "$3" ]]; then ok "$1"; else falla "$1 — esperado $2, obtenido ${3:-(nada)}"; fi
}

if [[ -z "$(consulta "SELECT 1")" ]]; then
  echo "No pude consultar la base 'sgip' con esos argumentos."
  exit 1
fi

echo "1. Bytes exactos de textos sembrados"
# «Móviles» = 4D C3B3 76 69 6C 65 73
igual "tipos_impuesto: «Móviles» (V12)" "4DC3B376696C6573" \
  "$(consulta "SELECT HEX(LEFT(nombre, 7)) FROM tipos_impuesto WHERE codigo = 'EXCL_UMBRAL_MOV'")"
# «Único» = C39A 6E 69 63 6F
igual "parametros: «Único rol…» (V9)" "C39A6E69636F" \
  "$(consulta "SELECT HEX(LEFT(descripcion, 5)) FROM parametros
                WHERE clave = 'sgip.venta.sin.existencia.rol' ORDER BY empresa_id LIMIT 1")"
# «Operación del negocio» = 4F 70 65 72 61 63 69 C3B3 6E 20 64 65 6C 20 6E 65 67 6F 63 69 6F
igual "roles: «Operación del negocio…» (V9)" "1" \
  "$(consulta "SELECT COUNT(*) > 0 FROM roles
                WHERE nombre = 'ADMINISTRADOR'
                  AND HEX(LEFT(descripcion, 21)) = '4F706572616369C3B36E2064656C206E65676F63696F'")"

echo "2. Sin restos de una lectura con otro alfabeto"
# ├ E2949C · ┬ E294AC (UTF-8 leído como cp850: C3 y C2)
# Ã C383 · Â C382 (como cp1252) · � EFBFBD (reemplazo)
MARCAS=(E2949C E294AC C383 C382 EFBFBD)
condicion () { # condicion "expresión binaria" -> OR de INSTR con literales hexadecimales
  local m sal=""
  for m in "${MARCAS[@]}"; do sal+="${sal:+ OR }INSTR($1, 0x$m) > 0"; done
  echo "$sal"
}

consulta_columnas="
  SET SESSION group_concat_max_len = 4000000;
  SELECT GROUP_CONCAT(
           CONCAT('SELECT ''', c.table_name, '.', c.column_name, ''' AS donde, COUNT(*) AS n FROM \`',
                  c.table_name, '\` WHERE ',
                  REPLACE('$(condicion '@X@')', '@X@', CONCAT('CAST(\`', c.column_name, '\` AS BINARY)')))
           SEPARATOR ' UNION ALL ')
    FROM information_schema.columns c
    JOIN information_schema.tables t
      ON t.table_schema = c.table_schema AND t.table_name = c.table_name
   WHERE c.table_schema = 'sgip' AND t.table_type = 'BASE TABLE'
     AND c.data_type IN ('char','varchar','tinytext','text','mediumtext','longtext');"
columnas=$(consulta "$consulta_columnas")
if [[ -z "$columnas" || "$columnas" == "NULL" ]]; then
  falla "no pude armar la lista de columnas de texto"
else
  malas=$(consulta "SELECT GROUP_CONCAT(donde SEPARATOR ', ') FROM ($columnas) x WHERE n > 0")
  [[ -z "$malas" || "$malas" == "NULL" ]] \
    && ok "ninguna columna de texto tiene restos de otra codificación" \
    || falla "columnas con restos de otra codificación: $malas"
fi

dentro_de_codigo=$(consulta "
  SELECT GROUP_CONCAT(donde SEPARATOR ', ') FROM (
    SELECT CONCAT('vista ', table_name) donde, CAST(view_definition AS BINARY) b
      FROM information_schema.views WHERE table_schema = 'sgip'
    UNION ALL
    SELECT CONCAT('rutina ', routine_name), CAST(routine_definition AS BINARY)
      FROM information_schema.routines WHERE routine_schema = 'sgip'
    UNION ALL
    SELECT CONCAT('comentario de ', table_name, '.', column_name), CAST(column_comment AS BINARY)
      FROM information_schema.columns WHERE table_schema = 'sgip'
    UNION ALL
    SELECT CONCAT('comentario de ', table_name), CAST(table_comment AS BINARY)
      FROM information_schema.tables WHERE table_schema = 'sgip'
  ) x WHERE $(condicion 'b')")
[[ -z "$dentro_de_codigo" || "$dentro_de_codigo" == "NULL" ]] \
  && ok "vistas, rutinas y comentarios sin restos de otra codificación" \
  || falla "restos de otra codificación en: $dentro_de_codigo"

echo "3. Todo se creó con el cliente en utf8mb4"
mal_creado=$(consulta "
  SELECT GROUP_CONCAT(donde SEPARATOR ', ') FROM (
    SELECT CONCAT('vista ', table_name, ' (', character_set_client, ')') donde, character_set_client cs
      FROM information_schema.views WHERE table_schema = 'sgip'
    UNION ALL
    SELECT CONCAT('rutina ', routine_name, ' (', character_set_client, ')'), character_set_client
      FROM information_schema.routines WHERE routine_schema = 'sgip'
    UNION ALL
    SELECT CONCAT('disparador ', trigger_name, ' (', character_set_client, ')'), character_set_client
      FROM information_schema.triggers WHERE trigger_schema = 'sgip'
  ) x WHERE cs <> 'utf8mb4'")
[[ -z "$mal_creado" || "$mal_creado" == "NULL" ]] \
  && ok "vistas, rutinas y disparadores creados en utf8mb4" \
  || falla "creados con otro cliente: $mal_creado"

echo
if [[ $fallos -eq 0 ]]; then echo "RESULTADO: todo bien (0 fallos)"; exit 0; fi
echo "RESULTADO: $fallos fallo(s)"; exit 1

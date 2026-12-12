#!/usr/bin/env bash
# Genera el paquete de entrega de SGIP: un zip que, descomprimido en otro computador con Windows (que ya
# tenga MySQL 8.0.16+ y Node 18+), se enciende con doble clic en INICIAR-SGIP.cmd.
#
# Se ejecuta SOLO en esta máquina (la del equipo), con Git Bash. El instructor nunca lo usa.
#
# Uso:  bash empaquetar/empaquetar.sh [--salida <carpeta>] [--informe-desde <carpeta>]
#   --salida         dónde dejar SGIP-entrega-AAAA-MM-DD.zip (por omisión C:/dev/SGIP-entregas)
#   --informe-desde  copia al zip los documentos del informe tal como están en esa carpeta (sin
#                    commitearlos): su docs/informe/ (sin los temporales ~$ de Word) y los SGIP_*.pdf|docx
#                    sueltos de su raíz, todo dentro de docs/informe/ del zip. Sin la opción no se copian.
#
# Pasos (detalle en docs/superpowers/specs/2026-12-09-paquete-entrega-design.md):
#   1. copia limpia del commit actual (git archive HEAD): nada sin commitear entra, ni secretos;
#   2. back: jar construido en la copia limpia (mvnw package) -> entrega/backend/sgip.jar;
#   3. base: una base temporal propia (funciones de la muestra, puerto al azar, nunca el 3306) cargada con
#      la cadena real: aplicar.sh --demo -> back (Flyway V32+) -> usuarios de ejemplo -> se apaga el back
#      -> mysqldump a database/entrega/sgip_entrega.sql (+ database/entrega/usuarios_entrega.sql);
#   4. front: npm ci + npm run build en la copia limpia -> web/dist (sin node_modules en el zip);
#   5. Java mínimo con jlink (desde el JDK 25 local, sin descargar nada) -> entrega/java;
#   6. zip con una carpeta raíz SGIP\ (tar.exe de Windows, formato zip);
#   7. revisión de la lista del zip (lib/revisar_zip.sh): si lleva algo prohibido o desconocido, se borra.
set -uo pipefail

AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$AQUI/.." && pwd)"
SALIDA="C:/dev/SGIP-entregas"
INFORME_DESDE=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --salida) SALIDA="$2"; shift 2 ;;
    --informe-desde) INFORME_DESDE="$2"; shift 2 ;;
    *) echo "Opción desconocida: $1" >&2; exit 2 ;;
  esac
done

# Módulos de Java que necesita el back. Se calcularon con
#   jdeps --ignore-missing-deps --multi-release 25 --print-module-deps --class-path 'BOOT-INF/lib/*' BOOT-INF/classes
# y se añadieron a mano los que se cargan por reflexión o servicio y jdeps no ve: jdk.localedata (fechas y
# números en español de Colombia en los PDF y Excel), jdk.charsets, jdk.crypto.ec, jdk.zipfs, jdk.unsupported
# y jdk.naming.dns. java.desktop es por ImageIO (imágenes de productos) y el ancho de columnas de POI.
MODULOS="java.base,java.compiler,java.desktop,java.instrument,java.logging,java.management,java.naming,java.net.http,java.prefs,java.rmi,java.scripting,java.security.jgss,java.security.sasl,java.sql,java.sql.rowset,java.transaction.xa,java.xml,java.xml.crypto,jdk.charsets,jdk.crypto.cryptoki,jdk.crypto.ec,jdk.crypto.mscapi,jdk.jfr,jdk.localedata,jdk.management,jdk.naming.dns,jdk.net,jdk.unsupported,jdk.zipfs"

decir() { echo "$*"; }
paso()  { echo; echo "== $*"; }
morir() { echo >&2; echo "No se pudo empaquetar: $*" >&2; exit 1; }

FECHA="$(date +%F)"
mkdir -p "$SALIDA" || morir "no pude crear $SALIDA"
SALIDA="$(cd "$SALIDA" && pwd)"
ZIP="$SALIDA/SGIP-entrega-$FECHA.zip"

# Carpeta de trabajo temporal: la copia limpia (SGIP/) y la base temporal (base/.muestra-datos).
TRABAJO="$(mktemp -d "${TMPDIR:-/tmp}/sgip-empaquetar.XXXXXX")"
COPIA="$TRABAJO/SGIP"
REG="$TRABAJO/registros"
mkdir -p "$COPIA" "$REG"
MUESTRA_CARGADA=0

# Pase lo que pase (bien, error o Ctrl-C): se apaga la base y el back temporales y se borra el trabajo.
limpiar() {
  if [[ $MUESTRA_CARGADA -eq 1 ]]; then detener >/dev/null 2>&1; fi
  # Los registros se guardan junto al zip por si hay que mirar un fallo.
  mkdir -p "$SALIDA/registros-empaquetado" && cp -f "$REG"/*.log "$SALIDA/registros-empaquetado/" 2>/dev/null
  [[ "$TRABAJO" == */sgip-empaquetar.* ]] && rm -rf "$TRABAJO"
  return 0
}
trap limpiar EXIT
trap 'exit 130' INT TERM

# ---------------------------------------------------------------------------------------------------
paso "1. Copia limpia del commit actual"
COMMIT="$(git -C "$REPO" rev-parse --short HEAD)" || morir "no es un repositorio git"
decir "Commit: $COMMIT ($(git -C "$REPO" log -1 --format=%s))"
if [[ -n "$(git -C "$REPO" status --porcelain)" ]]; then
  decir "AVISO: hay cambios sin commitear; NO entran al zip (solo entra lo commiteado en $COMMIT)."
fi
git -C "$REPO" archive --format=tar HEAD | tar -x -C "$COPIA" || morir "git archive falló"
[[ -f "$COPIA/muestra/lib/muestra.sh" ]] || morir "la copia limpia no trae muestra/lib/muestra.sh"

# ---------------------------------------------------------------------------------------------------
paso "2. Base temporal con la cadena real (puerto al azar, nunca el 3306)"
# Las funciones de la muestra, tomadas de la COPIA LIMPIA: su RAIZ es la copia, así que el jar, aplicar.sh y
# usuarios_muestra.sql salen del commit. La carpeta de datos debe llamarse .muestra-datos (lo exige la muestra).
export MUESTRA_DATOS="$TRABAJO/base/.muestra-datos"
export MUESTRA_SIN_NAVEGADOR=1
# shellcheck source=../muestra/lib/muestra.sh
source "$COPIA/muestra/lib/muestra.sh" || morir "no pude cargar las funciones de la muestra"
MUESTRA_CARGADA=1
comprobar_herramientas || morir "faltan herramientas (Java 25, Node, MySQL)"
mkdir -p "$DATOS/registros"

decir "Construyendo el back en la copia limpia (mvnw package)..."
construir_backend || morir "no se pudo construir el back (mira $DATOS/registros/construccion.log)"
decir "Jar: $BACK_JAR"

iniciar_mysql || morir "no arrancó la base temporal"
decir "Base temporal en el puerto $MYSQL_PUERTO"
cargar_esquema_y_tienda || morir "aplicar.sh --demo falló"
iniciar_backend || morir "el back no arrancó contra la base temporal (Flyway)"
decir "Back temporal en el puerto $BACK_PUERTO: Flyway aplicó sus migraciones"

# Usuarios de ejemplo: el mismo contenido que arma cargar_usuarios de la muestra, guardado en un archivo
# con las claves YA derivadas (PBKDF2). El lanzador lo aplica solo la primera vez.
mkdir -p "$COPIA/database/entrega"
USUARIOS_SQL="$COPIA/database/entrega/usuarios_entrega.sql"
{
  echo "-- Usuarios de ejemplo del paquete de entrega de SGIP (generado por empaquetar/empaquetar.sh, commit $COMMIT)."
  echo "-- Lo aplica herramientas/sgip.ps1 solo la primera vez (después nada se repone): pone claves y PIN de ejemplo."
  echo "-- Las claves van derivadas (PBKDF2, como util/Seguridad del back); las legibles están en LEEME-INSTRUCTOR.md."
  echo "SET NAMES utf8mb4;"
  echo "SET @correo_admin='$MUESTRA_CORREO_ADMIN', @correo_vendedor='$MUESTRA_CORREO_VENDEDOR', @correo_plataforma='$MUESTRA_CORREO_PLATAFORMA';"
  echo "SET @h_admin='$(hash_de "$MUESTRA_CLAVE_ADMIN")';"
  echo "SET @h_vendedor='$(hash_de "$MUESTRA_CLAVE_VENDEDOR")';"
  echo "SET @h_plataforma='$(hash_de "$MUESTRA_CLAVE_PLATAFORMA")';"
  echo "SET @h_pin='$(hash_de "$MUESTRA_PIN_ADMIN")';"
  cat "$COPIA/muestra/datos/usuarios_muestra.sql"
} >"$USUARIOS_SQL"
grep -q "pbkdf2\\\$120000\\\$" "$USUARIOS_SQL" || morir "no se derivaron las claves de los usuarios"
mysql_muestra sgip <"$USUARIOS_SQL" >"$REG/usuarios.log" 2>&1 || morir "los usuarios de ejemplo no cargaron (mira registros-empaquetado/usuarios.log)"

# El back se apaga ANTES del volcado: así no queda ninguna sesión ni escritura a medias.
matar_arbol "$BACK_PID"
for _ in $(seq 1 30); do proceso_vivo "$BACK_PID" java.exe || break; sleep 1; done
proceso_vivo "$BACK_PID" java.exe && morir "el back temporal no se apagó"
BACK_PID=""; guardar_estado

paso "3. Volcado de la base (mysqldump)"
MYSQLDUMP="$(dirname "$MYSQL_BIN")/mysqldump.exe"
[[ -x "$MYSQLDUMP" ]] || morir "no encuentro mysqldump junto a $MYSQL_BIN"
VOLCADO="$COPIA/database/entrega/sgip_entrega.sql"
# --databases sgip: el volcado crea la base y la usa (el lanzador no tiene que nombrarla).
# --routines --triggers --events: lleva todo lo programado en la base, si lo hay.
# --set-gtid-purged=OFF: sin datos de replicación, que en otra instalación darían error.
# --skip-dump-date: el mismo commit da el mismo volcado.
"$MYSQLDUMP" --no-defaults --protocol=tcp -h127.0.0.1 -P"$MYSQL_PUERTO" -uroot \
  --databases sgip --routines --triggers --events --default-character-set=utf8mb4 \
  --set-gtid-purged=OFF --single-transaction --hex-blob --skip-dump-date \
  --result-file="$(winpath "$VOLCADO")" 2>"$REG/mysqldump.log" || morir "mysqldump falló (mira registros-empaquetado/mysqldump.log)"
grep -q 'CREATE TABLE `flyway_schema_history`' "$VOLCADO" || morir "el volcado no trae flyway_schema_history"
grep -q 'CREATE TABLE `productos`' "$VOLCADO" || morir "el volcado no trae la tabla productos"
# Lo propio de MySQL 9 iría en comentarios /*!9xxxx */, que un 8.0 se salta sin avisar: se rechazan.
if grep -nE '/\*!9[0-9]{4}' "$VOLCADO" >"$REG/volcado-mysql9.log"; then
  morir "el volcado trae sintaxis propia de MySQL 9 (mira registros-empaquetado/volcado-mysql9.log)"
fi
decir "Volcado: $(( $(stat -c %s "$VOLCADO") / 1024 )) KB"
detener >/dev/null 2>&1
MUESTRA_CARGADA=0

# ---------------------------------------------------------------------------------------------------
paso "4. Front construido (web/dist)"
( cd "$COPIA/web" && npm ci --prefer-offline --no-audit --no-fund && npm run build ) >"$REG/front.log" 2>&1 \
  || morir "no se pudo construir el front (mira registros-empaquetado/front.log; npm ci necesita la caché de npm o internet)"
[[ -f "$COPIA/web/dist/index.html" ]] || morir "el front no dejó web/dist/index.html"
rm -rf "$COPIA/web/node_modules"

# ---------------------------------------------------------------------------------------------------
paso "5. Back y Java mínimo (jlink)"
mkdir -p "$COPIA/entrega/backend"
cp "$BACK_JAR" "$COPIA/entrega/backend/sgip.jar" || morir "no pude copiar el jar"
# El commit empaquetado viaja dentro del zip: así cualquiera (y verificar_paquete.sh --zip) sabe de qué
# versión del código salió, sin depender de registros aparte.
git -C "$REPO" rev-parse HEAD >"$COPIA/entrega/COMMIT" || morir "no pude leer el commit"
rm -rf "$COPIA/backend/target"
JAVA_HOME_LOCAL="$(dirname "$(dirname "$(command -v jlink)")")"
"$JAVA_HOME_LOCAL/bin/jlink" --add-modules "$MODULOS" --strip-debug --no-man-pages --no-header-files \
  --compress=zip-6 --output "$(winpath "$COPIA/entrega/java")" >"$REG/jlink.log" 2>&1 \
  || morir "jlink falló (mira registros-empaquetado/jlink.log)"
"$COPIA/entrega/java/bin/java.exe" -version >"$REG/java-paquete.log" 2>&1 || morir "el Java del paquete no arranca"
decir "Java del paquete: $(head -1 "$REG/java-paquete.log" | tr -d '\r')"

# ---------------------------------------------------------------------------------------------------
if [[ -n "$INFORME_DESDE" ]]; then
  paso "6. Documentos del informe desde $INFORME_DESDE"
  mkdir -p "$COPIA/docs/informe"
  if [[ -d "$INFORME_DESDE/docs/informe" ]]; then
    # La versión de trabajo tal cual, menos los temporales de Word (~$...) en cualquier subcarpeta.
    ( cd "$INFORME_DESDE/docs/informe" && find . -type f ! -name '~$*' -print0 ) \
      | while IFS= read -r -d '' f; do
          mkdir -p "$COPIA/docs/informe/$(dirname "$f")"
          cp -f "$INFORME_DESDE/docs/informe/$f" "$COPIA/docs/informe/$f"
        done
  fi
  # Los SGIP_*.pdf|docx sueltos de la raíz van también a docs/informe/ (si el nombre coincide con uno de
  # docs/informe, gana el de la raíz: es la versión más reciente que dejó el usuario).
  for f in "$INFORME_DESDE"/SGIP_*.pdf "$INFORME_DESDE"/SGIP_*.docx; do
    [[ -f "$f" ]] && cp -f "$f" "$COPIA/docs/informe/"
  done
  decir "Copiados: $(find "$COPIA/docs/informe" -type f | wc -l) archivos en docs/informe"
fi

# ---------------------------------------------------------------------------------------------------
paso "7. Zip"
rm -f "$ZIP"
# tar.exe de Windows (bsdtar) escribe zip con -a según la extensión; los nombres van en UTF-8.
/c/Windows/System32/tar.exe -a -c -f "$(winpath "$ZIP")" -C "$(winpath "$TRABAJO")" SGIP >"$REG/zip.log" 2>&1 \
  || morir "no se pudo crear el zip (mira registros-empaquetado/zip.log)"

# ---------------------------------------------------------------------------------------------------
paso "8. Revisión del zip (lista blanca y lista negra)"
# Siempre, antes de dar el zip por bueno: todo lo que lleva está versionado en el commit o es lo generado
# conocido (entrega/, web/dist/, database/entrega/ y, con --informe-desde, docs/informe/), lleva todos los
# archivos versionados y no lleva ningún secreto ni dato local. Si algo falla, el zip se borra.
# shellcheck source=lib/revisar_zip.sh
source "$AQUI/lib/revisar_zip.sh"
unzip -Z1 "$ZIP" >"$REG/lista-zip.txt" 2>>"$REG/zip.log" || { rm -f "$ZIP"; morir "no pude leer la lista del zip"; }
if ! revisar_lista_zip "$REG/lista-zip.txt" "$REPO" "$COMMIT" "$([[ -n "$INFORME_DESDE" ]] && echo si || echo no)" --completo \
     >"$REG/revision-zip.log" 2>&1; then
  cat "$REG/revision-zip.log" >&2
  rm -f "$ZIP"
  morir "el zip no pasó la revisión (lo borré). Detalle en registros-empaquetado/revision-zip.log"
fi
decir "Revisión: $(grep -c '' "$REG/lista-zip.txt") entradas, todas versionadas o generadas, sin secretos"
decir "Zip: $ZIP"
decir "Tamaño: $(( $(stat -c %s "$ZIP") / 1048576 )) MB · commit $COMMIT"
decir "SHA-256: $(sha256sum "$ZIP" | cut -d' ' -f1)"

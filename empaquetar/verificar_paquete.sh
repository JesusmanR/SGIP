#!/usr/bin/env bash
# Prueba de punta a punta del paquete de entrega (el zip que se lleva al computador del instructor).
#
# Qué hace, en orden:
#   0. exige libres los puertos 3307, 8080 y 5173 (si la muestra u otro programa los usa, lo dice y para);
#   1. genera el zip con empaquetar.sh (o usa uno ya hecho con --zip);
#   2. revisa la lista del zip: lo que debe ir, lo que nunca debe ir (secretos, node_modules…), rutas cortas;
#   3. lo descomprime con Windows (Expand-Archive) en una carpeta con espacios y tildes;
#   4. comprueba CRLF en los .cmd/.ps1 y el BOM del .ps1;
#   5. ejecuta INICIAR-SGIP.cmd sin navegador y comprueba base (3307), back (8080) y front (5173);
#   6. corre la suite e2e completa (Chromium) contra esa instancia, sube una imagen de producto y
#      descarga un Excel de informes y el PDF de una cotización (todo a través del front);
#   7. DETENER-SGIP.cmd: los tres procesos terminan y los puertos quedan libres;
#   8. segundo INICIAR: no recarga la base, los datos, la clave nueva y el cliente siguen (nada se repone);
#   9. casos de borde: arranque doble, PID ajeno en el estado, puerto ocupado por otro programa.
# Termina dejando todo apagado. El zip probado nunca se toca: se prueba una copia descomprimida.
#
# Uso:  bash empaquetar/verificar_paquete.sh [--zip <ruta.zip> [--commit <commit>]] [--sin-e2e] [--informe-desde <carpeta>]
#   --commit         el commit con que se armó el zip; por omisión se lee de SGIP/entrega/COMMIT dentro del zip
#   --informe-desde  se pasa a empaquetar.sh y se comprueba que el zip lleva esos documentos del informe
#                    (sin la opción se comprueba lo contrario: docs/informe solo trae lo versionado)
#   SGIP_PRUEBAS  carpeta de trabajo de la prueba (por omisión C:/dev/SGIP-entregas/pruebas)
set -u

AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$AQUI/.." && pwd)"
PRUEBAS="${SGIP_PRUEBAS:-C:/dev/SGIP-entregas/pruebas}"
ZIP=""
CON_E2E=1
INFORME_DESDE=""
COMMIT_OPCION=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --zip) ZIP="$2"; shift 2 ;;
    --commit) COMMIT_OPCION="$2"; shift 2 ;;
    --sin-e2e) CON_E2E=0; shift ;;
    --informe-desde) INFORME_DESDE="$2"; shift 2 ;;
    *) echo "Opción desconocida: $1" >&2; exit 2 ;;
  esac
done

FALLOS=0
ok()    { echo "  OK    $*"; }
fallo() { echo "  FALLO $*"; FALLOS=$((FALLOS + 1)); }
paso()  { echo; echo "== $*"; }

# La instancia descomprimida: espacios y tildes en la ruta, como «Escritorio\Proyecto Final».
DESTINO="$PRUEBAS/Proyecto Fínal ñandú"
PAQ="$DESTINO/SGIP"
FRONT="http://127.0.0.1:5173"
REG="$PRUEBAS/registros"
mkdir -p "$PRUEBAS" "$REG"

# Que nada del entorno se cuele en la conexión a la base del paquete.
unset MYSQL_PWD MYSQL_HOST MYSQL_TCP_PORT
MYSQL_BIN="$(command -v mysql 2>/dev/null || echo "/c/Program Files/MySQL/MySQL Server 9.7/bin/mysql.exe")"
sql() { "$MYSQL_BIN" --no-defaults --default-character-set=utf8mb4 --protocol=tcp --host=127.0.0.1 --port=3307 --user=root -N -B "$@" 2>/dev/null | tr -d '\r'; }

json() { node -e "let d='';process.stdin.on('data',c=>d+=c).on('end',()=>{try{const o=JSON.parse(d);const v=($1);process.stdout.write(v===undefined||v===null?'':String(v))}catch(e){}})"; }

puerto_pid() { # PID que escucha en el puerto (vacío si nadie), IPv4 o IPv6
  netstat -ano 2>/dev/null | tr -d '\r' \
    | awk -v p=":$1" '$4=="LISTENING" && substr($2,length($2)-length(p)+1)==p {print $5; exit}'
}
padre_de() { powershell.exe -NoProfile -NonInteractive -Command "(Get-CimInstance Win32_Process -Filter 'ProcessId=$1').ParentProcessId" </dev/null 2>/dev/null | tr -d '\r\n '; }
proceso_vivo() { tasklist //FI "PID eq $1" //NH 2>/dev/null | tr -d '\r' | grep -qE "[[:space:]]$1[[:space:]]"; }
imagen_de() { tasklist //FI "PID eq $1" //NH //FO CSV 2>/dev/null | tr -d '\r' | head -1 | cut -d, -f1 | tr -d '"'; }

# Ejecuta un .cmd del paquete como lo haría el doble clic (con la carpeta del paquete como actual). La
# salida va a un archivo y la entrada a /dev/null: los procesos que deja encendidos heredarían una tubería
# y esta prueba se quedaría esperando para siempre.
ejecutar_cmd() { # ejecutar_cmd INICIAR-SGIP.cmd registro -> código de salida
  # «.\»: este entorno puede traer NoDefaultCurrentDirectoryInExePath, y entonces cmd no busca en la carpeta actual.
  ( cd "$PAQ" && SGIP_SIN_NAVEGADOR=1 SGIP_SIN_PAUSA=1 cmd.exe //c ".\\$1" >"$2" 2>&1 </dev/null )
}

estado_pid() { node -e 'try{const o=JSON.parse(require("fs").readFileSync(process.argv[1],"utf8").replace(/^\uFEFF/,""));process.stdout.write(String(o[process.argv[2]]?.pid??""))}catch{}' "$PAQ/datos-sgip/estado.json" "$1"; }

ingresar() { # ingresar correo clave -> token (por el front, que reenvía al back)
  curl -s -m 30 -X POST "$FRONT/api/v1/auth/login" -H 'Content-Type: application/json' \
    -d "{\"correo\":\"$1\",\"clave\":\"$2\"}" | json 'o.token'
}

# Las cuentas de ejemplo son las de la muestra (su único dueño); el paquete las pone solo la primera vez.
valor() { sed -nE "s/^$1=\"([^\"]*)\"/\1/p" "$REPO/muestra/lib/muestra.sh" | head -1; }
CORREO_ADMIN=$(valor MUESTRA_CORREO_ADMIN); CLAVE_ADMIN=$(valor MUESTRA_CLAVE_ADMIN)
CORREO_VEND=$(valor MUESTRA_CORREO_VENDEDOR); CLAVE_VEND=$(valor MUESTRA_CLAVE_VENDEDOR)

# ---------------------------------------------------------------------------------------------------
paso "0. Los puertos 3307, 8080 y 5173 están libres"
OCUPADO=0
for p in 3307 8080 5173; do
  dueno=$(puerto_pid "$p")
  if [[ -n "$dueno" ]]; then
    echo "  El puerto $p lo usa $(imagen_de "$dueno") (PID $dueno). Apágalo (¿la muestra?) y repite la prueba."
    OCUPADO=1
  fi
done
[[ $OCUPADO -eq 0 ]] || { echo "RESULTADO: no se probó (puertos ocupados)"; exit 2; }
ok "3307, 8080 y 5173 libres"

paso "0b. Piezas sueltas (tasks.json, versión de MySQL, rutas, revisión del zip)"
if bash "$AQUI/verificar_piezas.sh" >"$REG/piezas.log" 2>&1; then
  ok "verificar_piezas.sh: $(grep -c '^  OK' "$REG/piezas.log") comprobaciones en verde"
else
  fallo "verificar_piezas.sh:"; grep 'FALLO' "$REG/piezas.log" | sed 's/^/      /'
fi

# ---------------------------------------------------------------------------------------------------
paso "1. El zip"
if [[ -z "$ZIP" ]]; then
  [[ -f "$AQUI/empaquetar.sh" ]] || { fallo "no existe empaquetar/empaquetar.sh"; echo "RESULTADO: $FALLOS fallo(s)"; exit 1; }
  rm -f "$PRUEBAS"/zip/SGIP-entrega-*.zip
  OPC_INFORME=(); [[ -n "$INFORME_DESDE" ]] && OPC_INFORME=(--informe-desde "$INFORME_DESDE")
  if bash "$AQUI/empaquetar.sh" --salida "$PRUEBAS/zip" "${OPC_INFORME[@]}" >"$REG/empaquetar.log" 2>&1; then
    ok "empaquetar.sh terminó bien (registro: $REG/empaquetar.log)"
  else
    fallo "empaquetar.sh falló:"; tail -20 "$REG/empaquetar.log" | sed 's/^/        /'
    echo "RESULTADO: $FALLOS fallo(s)"; exit 1
  fi
  ZIP=$(ls -t "$PRUEBAS"/zip/SGIP-entrega-*.zip 2>/dev/null | head -1)
fi
[[ -f "$ZIP" ]] || { fallo "no hay zip ($ZIP)"; echo "RESULTADO: $FALLOS fallo(s)"; exit 1; }
ok "zip: $ZIP ($(( $(stat -c %s "$ZIP") / 1048576 )) MB)"
[[ "$(basename "$ZIP")" =~ ^SGIP-entrega-[0-9]{4}-[0-9]{2}-[0-9]{2}\.zip$ ]] && ok "nombre SGIP-entrega-AAAA-MM-DD.zip" || fallo "nombre inesperado: $(basename "$ZIP")"

# ---------------------------------------------------------------------------------------------------
paso "2. Lo que lleva el zip (y lo que nunca debe llevar)"
LISTA="$REG/lista-zip.txt"
unzip -Z1 "$ZIP" | tr -d '\r' >"$LISTA"
for e in SGIP/INICIAR-SGIP.cmd SGIP/DETENER-SGIP.cmd SGIP/herramientas/sgip.ps1 SGIP/LEEME-INSTRUCTOR.md \
         SGIP/.vscode/tasks.json SGIP/entrega/backend/sgip.jar SGIP/entrega/java/bin/java.exe \
         SGIP/web/dist/index.html SGIP/web/servidor-entrega.mjs SGIP/database/entrega/sgip_entrega.sql \
         SGIP/database/entrega/usuarios_entrega.sql SGIP/database/aplicar.sh SGIP/backend/pom.xml \
         SGIP/web/src/main.jsx SGIP/muestra/lib/muestra.sh; do
  grep -qxF "$e" "$LISTA" && ok "lleva $e" || fallo "falta $e"
done
grep -qE '^SGIP/backend/src/main/resources/db/migration/V[0-9]+__.*\.sql$' "$LISTA" && ok "lleva las migraciones de Flyway" || fallo "faltan las migraciones de Flyway"
grep -qE '^SGIP/database/migrations/.*\.sql$' "$LISTA" && ok "lleva las migraciones de database/migrations" || fallo "faltan database/migrations"
# La misma revisión que hace empaquetar.sh (lista blanca, lista negra y todo lo versionado presente).
# shellcheck source=lib/revisar_zip.sh
source "$AQUI/lib/revisar_zip.sh"
# El commit sale del propio zip (SGIP/entrega/COMMIT), o de --commit; nunca de un registro aparte.
COMMIT_ZIP="${COMMIT_OPCION:-$(commit_del_zip "$ZIP")}"
if [[ -z "$COMMIT_OPCION" ]]; then
  [[ -n "$COMMIT_ZIP" ]] && git -C "$REPO" cat-file -e "$COMMIT_ZIP^{commit}" 2>/dev/null \
    && ok "el zip dice su commit (SGIP/entrega/COMMIT = ${COMMIT_ZIP:0:7})" || fallo "el zip no trae un SGIP/entrega/COMMIT válido ('$COMMIT_ZIP')"
fi
if revisar_lista_zip "$LISTA" "$REPO" "${COMMIT_ZIP:-HEAD}" "$([[ -n "$INFORME_DESDE" ]] && echo si || echo no)" --completo >"$REG/revision-zip.log" 2>&1; then
  ok "revisión del zip: todo versionado o generado, todo el código presente, sin secretos (commit ${COMMIT_ZIP:-HEAD})"
else
  fallo "revisión del zip:"; head -15 "$REG/revision-zip.log" | sed 's/^/      /'
fi
[[ "$(grep -c '^' "$LISTA")" == "$(grep -c '^SGIP/' "$LISTA")" ]] && ok "todo cuelga de la carpeta raíz SGIP/" || fallo "hay entradas fuera de SGIP/"
# Documentos del informe: con --informe-desde, los de esa carpeta (sin temporales ~$ de Word); sin la
# opción, docs/informe solo trae lo versionado en el commit.
if [[ -n "$INFORME_DESDE" ]]; then
  FALTAN_INF=""
  for f in "$INFORME_DESDE"/SGIP_*.pdf "$INFORME_DESDE"/SGIP_*.docx; do
    [[ -f "$f" ]] && ! grep -qxF "SGIP/docs/informe/$(basename "$f")" "$LISTA" && FALTAN_INF+=" $(basename "$f")"
  done
  while IFS= read -r -d '' f; do
    grep -qxF "SGIP/docs/informe/${f#./}" "$LISTA" || FALTAN_INF+=" ${f#./}"
  done < <(cd "$INFORME_DESDE/docs/informe" 2>/dev/null && find . -type f ! -name '~$*' -print0)
  [[ -z "$FALTAN_INF" ]] && ok "lleva los documentos del informe de $INFORME_DESDE" || fallo "faltan documentos del informe:$FALTAN_INF"
else
  EXTRA_INF=$(grep '^SGIP/docs/informe/' "$LISTA" | grep -v '/$' | sed 's#^SGIP/##'     | while IFS= read -r f; do git -C "$REPO" cat-file -e "HEAD:$f" 2>/dev/null || echo "$f"; done)
  [[ -z "$EXTRA_INF" ]] && ok "sin --informe-desde, docs/informe solo lleva lo versionado" || fallo "docs/informe lleva archivos sin versionar: $EXTRA_INF"
fi
LARGO=$(awk '{ if (length($0) > m) { m = length($0); r = $0 } } END { print m " " r }' "$LISTA")
[[ "${LARGO%% *}" -le 150 ]] && ok "la ruta más larga mide ${LARGO%% *} caracteres (máximo 150)" || fallo "ruta demasiado larga para Windows: $LARGO"

# ---------------------------------------------------------------------------------------------------
paso "3. Se descomprime con Windows en una ruta con espacios y tildes"
# Si quedó encendida una corrida anterior de esta prueba, se apaga con su propio DETENER.
if [[ -f "$PAQ/datos-sgip/estado.json" && -f "$PAQ/DETENER-SGIP.cmd" ]]; then
  ejecutar_cmd DETENER-SGIP.cmd "$REG/detener-previo.log"
fi
[[ "$DESTINO" == */pruebas/* ]] && rm -rf "$DESTINO"
mkdir -p "$DESTINO"
SGIP_ZIP="$(cygpath -w "$ZIP")" SGIP_DESTINO="$(cygpath -w "$DESTINO")" \
  powershell.exe -NoProfile -NonInteractive -Command 'Expand-Archive -LiteralPath $env:SGIP_ZIP -DestinationPath $env:SGIP_DESTINO -Force' \
  >"$REG/descomprimir.log" 2>&1 </dev/null
[[ -f "$PAQ/INICIAR-SGIP.cmd" ]] && ok "descomprimido en $PAQ" || { fallo "no se descomprimió (mira $REG/descomprimir.log)"; echo "RESULTADO: $FALLOS fallo(s)"; exit 1; }
unzip -p "$PAQ/entrega/backend/sgip.jar" >/dev/null 2>&1
unzip -Z1 "$PAQ/entrega/backend/sgip.jar" | grep -qE '(^|/)application(-[^/]*)?\.ya?ml$' \
  && fallo "el jar lleva un application.yml" || ok "el jar no lleva application.yml"

# ---------------------------------------------------------------------------------------------------
paso "4. Fin de línea CRLF en .cmd/.ps1 y BOM en el .ps1"
for f in INICIAR-SGIP.cmd DETENER-SGIP.cmd herramientas/sgip.ps1; do
  # -U: el grep de Git Bash quita los \r al leer en modo texto; así cuenta los de verdad.
  lineas=$(grep -c '' "$PAQ/$f"); crlf=$(grep -Uc $'\r$' "$PAQ/$f")
  [[ "$lineas" -gt 0 && "$lineas" == "$crlf" ]] && ok "$f en CRLF ($lineas líneas)" || fallo "$f no está en CRLF ($crlf de $lineas)"
done
[[ "$(head -c3 "$PAQ/herramientas/sgip.ps1" | od -An -tx1 | tr -d ' \n')" == "efbbbf" ]] && ok "sgip.ps1 empieza con BOM UTF-8" || fallo "sgip.ps1 sin BOM"
LC_ALL=C grep -q $'[\x80-\xff]' "$PAQ/INICIAR-SGIP.cmd" "$PAQ/DETENER-SGIP.cmd" && fallo "los .cmd llevan caracteres no ASCII" || ok "los .cmd son ASCII puro"

# ---------------------------------------------------------------------------------------------------
paso "5. Primer INICIAR: crea la base, la carga y enciende los tres procesos"
ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-1.log"; RC=$?
[[ $RC -eq 0 ]] && ok "INICIAR-SGIP.cmd terminó bien" || { fallo "INICIAR-SGIP.cmd salió con $RC:"; tail -25 "$REG/iniciar-1.log" | sed 's/^/        /'; }
grep -q "Listo" "$REG/iniciar-1.log" && ok "dice «Listo»" || fallo "no dice «Listo»"
grep -q "Cargando" "$REG/iniciar-1.log" && ok "la primera vez carga la base" || fallo "la primera vez no dijo que cargaba la base"
[[ -f "$PAQ/datos-sgip/base.cargada" ]] && ok "dejó la marca datos-sgip/base.cargada" || fallo "no dejó la marca base.cargada"
MARCA_1=$(stat -c %Y "$PAQ/datos-sgip/base.cargada" 2>/dev/null)

TABLAS=$(sql -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='sgip'")
[[ "${TABLAS:-0}" -ge 30 ]] && ok "la base del 3307 tiene $TABLAS tablas" || fallo "la base del 3307 tiene ${TABLAS:-0} tablas"
for t in productos usuarios ventas cotizaciones flyway_schema_history; do
  [[ "$(sql -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='sgip' AND table_name='$t'")" == "1" ]] && ok "existe la tabla $t" || fallo "no existe la tabla $t"
done
[[ "$(sql -e "SELECT COUNT(*) FROM sgip.flyway_schema_history WHERE success=0")" == "0" ]] && ok "Flyway sin migraciones fallidas" || fallo "Flyway tiene migraciones fallidas"
PRODUCTOS=$(sql -e "SELECT COUNT(*) FROM sgip.productos")
[[ "${PRODUCTOS:-0}" -ge 1 ]] && ok "la tienda de ejemplo trae $PRODUCTOS productos" || fallo "la tienda de ejemplo no trae productos"

PID_BASE=$(estado_pid base); PID_BACK=$(estado_pid back); PID_FRONT=$(estado_pid front)
[[ "$(imagen_de "$PID_BASE")" == "mysqld.exe" ]] && ok "base: mysqld.exe (PID $PID_BASE)" || fallo "la base no es mysqld.exe (PID '$PID_BASE')"
[[ "$(imagen_de "$PID_BACK")" == "java.exe" ]] && ok "back: java.exe (PID $PID_BACK)" || fallo "el back no es java.exe (PID '$PID_BACK')"
[[ "$(imagen_de "$PID_FRONT")" == "node.exe" ]] && ok "front: node.exe (PID $PID_FRONT)" || fallo "el front no es node.exe (PID '$PID_FRONT')"
# En Windows mysqld deja un proceso vigilante (el PID guardado) y un hijo que es el que escucha.
PID_BASE_PUERTO=$(puerto_pid 3307)
[[ -n "$PID_BASE_PUERTO" && ( "$PID_BASE_PUERTO" == "$PID_BASE" || "$(padre_de "$PID_BASE_PUERTO")" == "$PID_BASE" ) ]]   && ok "la base escucha en 3307 (PID $PID_BASE_PUERTO)" || fallo "3307 no es de la base (${PID_BASE_PUERTO:-nadie})"
[[ "$(puerto_pid 8080)" == "$PID_BACK" ]] && ok "el back escucha en 8080" || fallo "8080 no es del back"
[[ "$(puerto_pid 5173)" == "$PID_FRONT" ]] && ok "el front escucha en 5173" || fallo "5173 no es del front"
CMD_BACK=$(powershell.exe -NoProfile -NonInteractive -Command "(Get-CimInstance Win32_Process -Filter 'ProcessId=$PID_BACK').ExecutablePath" </dev/null 2>/dev/null | tr -d '\r')
[[ "$CMD_BACK" == *'SGIP\entrega\java\bin\java.exe' ]] && ok "el back usa el Java del paquete" || fallo "el back no usa el Java del paquete ($CMD_BACK)"

# Nada de lo nuestro escucha fuera de 127.0.0.1 (ni el 33060 de MySQL X).
FUERA=$(netstat -ano | tr -d '\r' | awk -v a="$PID_BASE" -v b="$PID_BACK" -v c="$PID_FRONT" -v d="${PID_BASE_PUERTO:-x}" \
  '$4=="LISTENING" && ($5==a || $5==b || $5==c || $5==d) && $2 !~ /^127\.0\.0\.1:/ {print $2" (PID "$5")"}')
[[ -z "$FUERA" ]] && ok "todo escucha solo en 127.0.0.1" || fallo "escucha fuera de 127.0.0.1: $FUERA"
[[ -z "$(puerto_pid 33060)" || ( "$(puerto_pid 33060)" != "$PID_BASE" && "$(puerto_pid 33060)" != "${PID_BASE_PUERTO:-x}" ) ]] && ok "la base no abre el 33060 (MySQL X apagado)" || fallo "la base abre el 33060"

INDEX=$(curl -s -m 20 "$FRONT/")
echo "$INDEX" | grep -qi '<div id="raiz"' && ok "el front sirve index.html" || fallo "el front no sirve index.html"
RECURSO=$(echo "$INDEX" | grep -oE '/assets/[^"]+\.js' | head -1)
[[ -n "$RECURSO" && "$(curl -s -m 20 -o /dev/null -w '%{http_code}' "$FRONT$RECURSO")" == "200" ]] && ok "existe un recurso del front ($RECURSO)" || fallo "no responde un recurso del front ($RECURSO)"
[[ "$(curl -s -m 20 -o /dev/null -w '%{http_code}' "$FRONT/caja/turnos")" == "200" ]] && ok "una ruta de la pantalla (/caja/turnos) responde 200" || fallo "la ruta /caja/turnos no responde"
[[ "$(curl -s -m 20 -o /dev/null -w '%{http_code}' "$FRONT/api/v1/productos")" == "401" ]] && ok "el front reenvía /api al back (401 sin sesión)" || fallo "el front no reenvía /api"

T_ADMIN=$(ingresar "$CORREO_ADMIN" "$CLAVE_ADMIN")
[[ -n "$T_ADMIN" ]] && ok "el administrador entra por el front (5173 → 8080)" || fallo "el administrador no entra por el front"
T_VEND=$(ingresar "$CORREO_VEND" "$CLAVE_VEND")
[[ -n "$T_VEND" ]] && ok "el vendedor entra" || fallo "el vendedor no entra"

# Tildes: la cadena V1-V31 (verificar_codificacion.sh, con la base del paquete) y lo que escribe Flyway.
mysql() { "$MYSQL_BIN" --no-defaults --default-character-set=utf8mb4 --protocol=tcp --host=127.0.0.1 --port=3307 --user=root "$@"; }
export MYSQL_BIN; export -f mysql
CODIF=$(bash "$REPO/database/verificar_codificacion.sh" 2>&1) && ok "verificar_codificacion.sh: los textos están en UTF-8" \
  || { fallo "verificar_codificacion.sh"; echo "$CODIF" | tail -8 | sed 's/^/        /'; }
GEN=$(sql -e "SELECT COUNT(*) FROM sgip.categorias WHERE generica = TRUE AND HEX(nombre) = '53696E2063617465676F72C3AD61'")
[[ "${GEN:-0}" -ge 1 ]] && ok "«Sin categoría» (Flyway) en UTF-8" || fallo "«Sin categoría» no está en UTF-8"
CATS=$(curl -s -m 20 -H "Authorization: Bearer $T_ADMIN" "$FRONT/api/v1/categorias")
echo "$CATS" | grep -q 'Sin categoría' && ok "la API devuelve «Sin categoría» con su tilde" || fallo "la API no devuelve «Sin categoría» bien escrita"

# ---------------------------------------------------------------------------------------------------
paso "6. Imagen de producto, Excel de informes y PDF de cotización (a través del front)"
PNG="$PRUEBAS/prueba.png"
node -e '
  const z=require("zlib"),fs=require("fs");const w=64,h=48;
  const fila=Buffer.alloc(1+w*3);const crudo=Buffer.concat(Array.from({length:h},(_,y)=>{const f=Buffer.from(fila);for(let x=0;x<w;x++){f[1+x*3]=x*4;f[2+x*3]=y*5;f[3+x*3]=128}return f}));
  const trozo=(t,d)=>{const l=Buffer.alloc(4);l.writeUInt32BE(d.length);const td=Buffer.concat([Buffer.from(t),d]);const c=Buffer.alloc(4);c.writeUInt32BE(z.crc32(td)>>>0);return Buffer.concat([l,td,c])};
  const ih=Buffer.alloc(13);ih.writeUInt32BE(w,0);ih.writeUInt32BE(h,4);ih[8]=8;ih[9]=2;
  fs.writeFileSync(process.argv[1],Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),trozo("IHDR",ih),trozo("IDAT",z.deflateSync(crudo)),trozo("IEND",Buffer.alloc(0))]));
' "$PNG"
PROD_ID=$(sql -e "SELECT producto_id FROM sgip.productos WHERE empresa_id=1 ORDER BY existencia DESC, producto_id LIMIT 1")
COD=$(curl -s -m 60 -o "$REG/imagen.json" -w '%{http_code}' -H "Authorization: Bearer $T_ADMIN" \
  -F "archivo=@$PNG;type=image/png" "$FRONT/api/v1/productos/$PROD_ID/imagenes")
[[ "$COD" == "201" ]] && ok "sube una imagen al producto $PROD_ID (201)" || fallo "subir la imagen respondió $COD: $(head -c 300 "$REG/imagen.json")"
IMG_URL=$(json 'o.url' <"$REG/imagen.json")
if [[ -n "$IMG_URL" ]]; then
  TIPO=$(curl -s -m 30 -o "$REG/imagen.bin" -w '%{http_code} %{content_type}' -H "Authorization: Bearer $T_ADMIN" "$FRONT$IMG_URL")
  [[ "$TIPO" == "200 image/"* ]] && ok "la imagen subida se descarga ($TIPO)" || fallo "la imagen subida no se descarga ($TIPO)"
fi
[[ -n "$(find "$PAQ/datos-sgip/archivos" -type f 2>/dev/null | head -1)" ]] && ok "la imagen quedó en datos-sgip/archivos" || fallo "no hay imágenes en datos-sgip/archivos"

COD=$(curl -s -m 120 -o "$REG/inventario.xlsx" -w '%{http_code} %{content_type}' -H "Authorization: Bearer $T_ADMIN" "$FRONT/api/v1/informes/inventario-valorizado/excel")
[[ "$COD" == "200 application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"* && "$(head -c2 "$REG/inventario.xlsx")" == "PK" ]] \
  && ok "descarga el Excel del inventario valorizado ($(stat -c %s "$REG/inventario.xlsx") bytes)" || fallo "el Excel respondió $COD"
unzip -l "$REG/inventario.xlsx" >/dev/null 2>&1 && ok "el Excel es un .xlsx válido" || fallo "el Excel está dañado"

# Los cuerpos con tildes van por archivo (--data-binary @): en Windows un argumento de la línea de órdenes
# pasa por la página de códigos del sistema y dejaría de ser UTF-8.
printf '%s' "{\"lineas\":[{\"productoId\":$PROD_ID,\"cantidad\":2}],\"observaciones\":\"Prueba del paquete: año, señal, ñandú\"}" >"$REG/cotizacion-cuerpo.json"
COD=$(curl -s -m 60 -o "$REG/cotizacion.json" -w '%{http_code}' -X POST -H "Authorization: Bearer $T_ADMIN" \
  -H 'Content-Type: application/json' --data-binary @"$REG/cotizacion-cuerpo.json" "$FRONT/api/v1/cotizaciones")
COT_ID=$(json 'o.id' <"$REG/cotizacion.json")
[[ "$COD" == "201" && -n "$COT_ID" ]] && ok "crea una cotización ($COT_ID)" || fallo "crear la cotización respondió $COD: $(head -c 300 "$REG/cotizacion.json")"
COD=$(curl -s -m 120 -o "$REG/cotizacion.pdf" -w '%{http_code} %{content_type}' -H "Authorization: Bearer $T_ADMIN" "$FRONT/api/v1/cotizaciones/$COT_ID/pdf")
[[ "$COD" == "200 application/pdf"* && "$(head -c4 "$REG/cotizacion.pdf")" == "%PDF" ]] \
  && ok "descarga el PDF de la cotización ($(stat -c %s "$REG/cotizacion.pdf") bytes)" || fallo "el PDF respondió $COD"

if [[ $CON_E2E -eq 1 ]]; then
  paso "6b. Suite e2e completa (Chromium) contra el paquete"
  if [[ ! -d "$REPO/web/node_modules/@playwright/test" ]]; then
    fallo "falta web/node_modules (npm ci --offline en web/)"
  else
    ( cd "$REPO/web" && SGIP_E2E_URL="$FRONT" SGIP_E2E_CONFIRMO=si npx playwright test -c e2e/playwright.config.js ) \
      >"$REG/e2e.log" 2>&1 </dev/null
    RC=$?
    RESUMEN=$(grep -E '^\s+[0-9]+ (passed|failed|flaky|skipped|did not run)' "$REG/e2e.log" | tr -s ' ' | tr '\n' ' ')
    [[ $RC -eq 0 ]] && ok "e2e en verde: $RESUMEN" || { fallo "e2e en rojo: $RESUMEN (registro: $REG/e2e.log)"; grep -E '^\s+✘|^\s+[0-9]+\) ' "$REG/e2e.log" | head -20 | sed 's/^/        /'; }
  fi
fi

# ---------------------------------------------------------------------------------------------------
paso "7. DETENER: los tres procesos terminan y los puertos quedan libres"
# Antes de apagar: una marca propia y un PIN bloqueado, para comprobar el segundo arranque.
CENTINELA="Centinela del paquete $(date +%s) ñandú"
printf '%s' "{\"nombre\":\"$CENTINELA\",\"descripcion\":\"La deja verificar_paquete.sh\"}" >"$REG/centinela.json"
COD=$(curl -s -m 30 -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $T_ADMIN" -H 'Content-Type: application/json' \
  --data-binary @"$REG/centinela.json" "$FRONT/api/v1/categorias")
[[ "$COD" == "201" ]] && ok "se guarda una categoría centinela" || fallo "guardar la categoría centinela respondió $COD"
USUARIOS_1=$(sql -e "SELECT COUNT(*) FROM sgip.usuarios")
# Lo que el usuario cambia tiene que sobrevivir al reinicio, como en producción: una clave nueva y un cliente.
CLAVE_NUEVA="Nueva-Clave-Paquete-26"
COD=$(curl -s -m 30 -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $T_ADMIN" -H 'Content-Type: application/json' \
  -d "{\"claveActual\":\"$CLAVE_ADMIN\",\"claveNueva\":\"$CLAVE_NUEVA\"}" "$FRONT/api/v1/auth/clave")
[[ "$COD" == "204" ]] && ok "el administrador cambia su clave por la API" || fallo "cambiar la clave del administrador respondió $COD"
CLIENTE_DOC="9$(date +%s)"
printf '%s' "{\"nombre\":\"Cliente del paquete ñandú\",\"tipoDocumento\":\"CC\",\"identificacion\":\"$CLIENTE_DOC\",\"correo\":\"paquete$CLIENTE_DOC@example.com\",\"autorizacionDatos\":true}" >"$REG/cliente.json"
COD=$(curl -s -m 30 -o "$REG/cliente-respuesta.json" -w '%{http_code}' -X POST -H "Authorization: Bearer $T_ADMIN" -H 'Content-Type: application/json' \
  --data-binary @"$REG/cliente.json" "$FRONT/api/v1/caja/clientes")
[[ "$COD" == "201" ]] && ok "se guarda un cliente" || fallo "guardar el cliente respondió $COD: $(head -c 200 "$REG/cliente-respuesta.json")"

ejecutar_cmd DETENER-SGIP.cmd "$REG/detener-1.log"; RC=$?
[[ $RC -eq 0 ]] && ok "DETENER-SGIP.cmd terminó bien" || { fallo "DETENER-SGIP.cmd salió con $RC"; tail -10 "$REG/detener-1.log" | sed 's/^/        /'; }
sleep 2
for p in 3307 8080 5173; do [[ -z "$(puerto_pid $p)" ]] && ok "puerto $p libre" || fallo "el puerto $p sigue ocupado"; done
for pid in "$PID_BASE" "${PID_BASE_PUERTO:-}" "$PID_BACK" "$PID_FRONT"; do
  [[ -n "$pid" ]] || continue
  ! proceso_vivo "$pid" && ok "proceso $pid terminado" || fallo "el proceso ${pid:-?} sigue vivo"
done
grep -q "mysqladmin\|ordenad" "$REG/detener-1.log" && ok "la base se apagó de forma ordenada" || ok "(la base se apagó; el registro no detalla cómo)"

# ---------------------------------------------------------------------------------------------------
paso "8. Segundo INICIAR: no recarga la base y los datos (clave nueva, cliente) siguen"
ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-2.log"; RC=$?
[[ $RC -eq 0 ]] && ok "el segundo INICIAR terminó bien" || { fallo "el segundo INICIAR salió con $RC"; tail -15 "$REG/iniciar-2.log" | sed 's/^/        /'; }
grep -q "Cargando" "$REG/iniciar-2.log" && fallo "el segundo INICIAR volvió a cargar la base" || ok "no volvió a cargar la base"
[[ "$(stat -c %Y "$PAQ/datos-sgip/base.cargada" 2>/dev/null)" == "$MARCA_1" ]] && ok "la marca base.cargada no cambió" || fallo "la marca base.cargada cambió"
# La consulta va por la entrada (UTF-8 intacto), no como argumento.
[[ "$(printf "SELECT COUNT(*) FROM sgip.categorias WHERE nombre='%s';" "$CENTINELA" | sql)" == "1" ]] && ok "la categoría centinela sigue ahí" || fallo "se perdió la categoría centinela"
[[ "$(sql -e "SELECT COUNT(*) FROM sgip.usuarios")" == "$USUARIOS_1" ]] && ok "los usuarios no se duplicaron" || fallo "cambió el número de usuarios"
[[ -n "$(ingresar "$CORREO_ADMIN" "$CLAVE_NUEVA")" ]] && ok "la clave nueva del administrador sigue sirviendo" || fallo "la clave nueva del administrador no entra tras reiniciar"
[[ -z "$(ingresar "$CORREO_ADMIN" "$CLAVE_ADMIN")" ]] && ok "la clave vieja ya no entra (no se repone a escondidas)" || fallo "la clave vieja volvió a entrar: el reinicio repuso los usuarios"
[[ "$(printf "SELECT COUNT(*) FROM sgip.clientes WHERE nit='%s';" "$CLIENTE_DOC" | sql)" == "1" ]] && ok "el cliente creado sigue ahí" || fallo "se perdió el cliente creado"

# ---------------------------------------------------------------------------------------------------
paso "8b. Primera carga cortada: el siguiente INICIAR recrea la base (y dos INICIAR a la vez no chocan)"
# Sin la marca base.cargada es como si la primera carga se hubiera cortado a medias.
ejecutar_cmd DETENER-SGIP.cmd "$REG/detener-corte.log"
rm -f "$PAQ/datos-sgip/base.cargada"
( ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-recrea.log"; echo "rc=$?" >>"$REG/iniciar-recrea.log" ) &
PRIMERO=$!
sleep 6
ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-a-la-vez.log"; RC=$?
grep -q "ya se está encendiendo" "$REG/iniciar-a-la-vez.log" && ok "un segundo INICIAR a la vez espera su turno («ya se está encendiendo»)" \
  || fallo "el segundo INICIAR a la vez no vio el cerrojo (rc=$RC): $(tr -d '\r' <"$REG/iniciar-a-la-vez.log" | tail -3)"
wait "$PRIMERO"
grep -q "rc=0" "$REG/iniciar-recrea.log" && ok "INICIAR sin la marca terminó bien" || { fallo "INICIAR sin la marca falló"; tail -12 "$REG/iniciar-recrea.log" | sed 's/^/        /'; }
grep -q "Creando la base" "$REG/iniciar-recrea.log" && grep -q "Cargando" "$REG/iniciar-recrea.log" \
  && ok "recreó la base y la volvió a cargar" || fallo "no recreó la base"
[[ -f "$PAQ/datos-sgip/base.cargada" ]] && ok "dejó otra vez la marca base.cargada" || fallo "no dejó la marca base.cargada"
[[ "$(printf "SELECT COUNT(*) FROM sgip.categorias WHERE nombre='%s';" "$CENTINELA" | sql)" == "0" ]] && ok "la base es nueva (la categoría centinela ya no está)" || fallo "la base no se recreó (sigue la centinela)"
[[ -n "$(ingresar "$CORREO_ADMIN" "$CLAVE_ADMIN")" ]] && ok "el administrador entra en la base recreada" || fallo "el administrador no entra en la base recreada"

# ---------------------------------------------------------------------------------------------------
paso "9. Casos de borde"
P1=$(estado_pid back)
ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-doble.log"; RC=$?
[[ $RC -eq 0 ]] && grep -q "ya está en marcha" "$REG/iniciar-doble.log" && ok "un INICIAR con todo encendido avisa que ya está en marcha" || fallo "el INICIAR doble no lo detectó (rc=$RC)"
[[ "$(estado_pid back)" == "$P1" ]] && ok "no duplicó procesos" || fallo "cambió el PID del back"

# Sin estado.json pero con SGIP encendido: INICIAR reconoce sus procesos, los apaga y vuelve a encender solo
# (en vez de quejarse de que el 3307 lo usa mysqld.exe).
rm -f "$PAQ/datos-sgip/estado.json"
ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-sin-estado.log"; RC=$?
[[ $RC -eq 0 ]] && grep -q "Listo" "$REG/iniciar-sin-estado.log" && ok "sin estado.json y con SGIP encendido, INICIAR se recupera solo" \
  || { fallo "sin estado.json, INICIAR no se recuperó (rc=$RC)"; tr -d '\r' <"$REG/iniciar-sin-estado.log" | tail -6 | sed 's/^/        /'; }
[[ -n "$(estado_pid back)" && "$(estado_pid back)" != "$P1" && "$(puerto_pid 8080)" == "$(estado_pid back)" ]] \
  && ok "el back se volvió a encender y quedó en el estado" || fallo "el back no quedó bien tras recuperarse"

# Sin estado.json (se perdió): DETENER reconoce por su línea de comandos a quien escucha en los puertos.
rm -f "$PAQ/datos-sgip/estado.json"
ejecutar_cmd DETENER-SGIP.cmd "$REG/detener-2.log"; RC=$?
sleep 2
[[ $RC -eq 0 && -z "$(puerto_pid 3307)" && -z "$(puerto_pid 8080)" && -z "$(puerto_pid 5173)" ]] \
  && ok "sin estado.json, DETENER apaga lo que escucha en 3307/8080/5173 y es de SGIP" || fallo "sin estado.json, DETENER no apagó todo (rc=$RC)"
# Un estado viejo que apunta a un proceso ajeno: DETENER no lo toca.
node -e 'setTimeout(()=>{},120000)' &
AJENO=$!; sleep 1
AJENO_W=$(cat /proc/$AJENO/winpid)
printf '{"base":{"pid":null,"puerto":3307},"back":{"pid":null,"puerto":8080},"front":{"pid":%s,"puerto":5173}}' "$AJENO_W" >"$PAQ/datos-sgip/estado.json"
ejecutar_cmd DETENER-SGIP.cmd "$REG/detener-ajeno.log"
proceso_vivo "$AJENO_W" && ok "DETENER no mató un proceso ajeno" || fallo "DETENER mató un proceso ajeno"
grep -q "no es de SGIP" "$REG/detener-ajeno.log" && ok "lo explica («no es de SGIP»)" || fallo "no explicó el PID ajeno: $(tr -d '\r' <"$REG/detener-ajeno.log" | tail -3)"
kill "$AJENO" 2>/dev/null

# Un programa ajeno en el 5173: INICIAR lo dice, nombra el programa y no enciende nada.
node -e 'require("http").createServer((q,r)=>r.end("ajeno")).listen(5173,"127.0.0.1");setTimeout(()=>process.exit(0),120000)' &
OCUPA=$!; sleep 2
ejecutar_cmd INICIAR-SGIP.cmd "$REG/iniciar-ocupado.log"; RC=$?
[[ $RC -ne 0 ]] && ok "con el 5173 ocupado, INICIAR falla" || fallo "con el 5173 ocupado, INICIAR terminó bien"
grep -q "5173" "$REG/iniciar-ocupado.log" && grep -qi "node" "$REG/iniciar-ocupado.log" && ok "el mensaje nombra el puerto y el programa" || fallo "el mensaje no nombra el 5173 y el programa: $(tr -d '\r' <"$REG/iniciar-ocupado.log" | tail -3)"
[[ -z "$(puerto_pid 3307)" && -z "$(puerto_pid 8080)" ]] && ok "no encendió la base ni el back" || fallo "encendió algo con el puerto ocupado"
kill "$OCUPA" 2>/dev/null
sleep 1

paso "Cierre"
[[ -f "$PAQ/datos-sgip/estado.json" ]] && ejecutar_cmd DETENER-SGIP.cmd "$REG/detener-final.log"
sleep 2
for p in 3307 8080 5173; do [[ -z "$(puerto_pid $p)" ]] || fallo "el puerto $p sigue ocupado al final"; done

echo
if [[ $FALLOS -eq 0 ]]; then echo "RESULTADO: todo bien (0 fallos)"; exit 0; fi
echo "RESULTADO: $FALLOS fallo(s)"; exit 1

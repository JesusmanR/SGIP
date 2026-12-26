#!/usr/bin/env bash
# Prueba de punta a punta del arranque de la muestra.
#
# Detiene todo, arranca, espera al backend, entra como administrador y como
# vendedor, pide una página del catálogo, detiene y comprueba que no queda
# nada escuchando, arranca de nuevo y comprueba que los datos no se
# duplicaron ni se cargaron dos veces. Termina dejando todo detenido.
#
# Uso:  bash muestra/verificar_muestra.sh
set -u

AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LIB="$AQUI/lib/muestra.sh"
FALLOS=0

ok()    { echo "  OK    $*"; }
fallo() { echo "  FALLO $*"; FALLOS=$((FALLOS + 1)); }
paso()  { echo; echo "== $*"; }
comprobar() { # comprobar "descripción" comando...
  local d="$1"; shift
  if "$@" >/dev/null 2>&1; then ok "$d"; else fallo "$d"; fi
}

if [[ ! -f "$LIB" ]]; then
  echo "FALLO: no existe $LIB (esta es la prueba en rojo: aún no hay arranque)."
  exit 1
fi
# Al ser «sourced» solo define funciones y constantes; no arranca nada.
# shellcheck source=lib/muestra.sh
source "$LIB"

export MUESTRA_SIN_NAVEGADOR=1

json() { node -e "let d='';process.stdin.on('data',c=>d+=c).on('end',()=>{try{const o=JSON.parse(d);const v=($1);process.stdout.write(v===undefined||v===null?'':String(v))}catch(e){}})"; }

ingresar() { # ingresar correo clave -> token
  curl -s -m 20 -X POST "http://127.0.0.1:$BACK_PUERTO/api/v1/auth/login" \
    -H 'Content-Type: application/json' \
    -d "{\"correo\":\"$1\",\"clave\":\"$2\"}" | json 'o.token'
}

esperar_backend() { # hasta 180 s
  local i
  for i in $(seq 1 90); do
    local c
    c=$(curl -s -m 3 -o /dev/null -w '%{http_code}' \
        "http://127.0.0.1:$BACK_PUERTO/api/v1/productos" 2>/dev/null)
    [[ "$c" == "401" ]] && return 0
    sleep 2
  done
  return 1
}

contar() { # contar "SQL" -> número
  mysql_muestra -N -B -e "$1" sgip 2>/dev/null | tr -d '\r'
}

# La caja de esta rama: abre el turno del vendedor con base 0 (o reutiliza el que
# haya quedado abierto de una corrida anterior), vende 1 unidad en efectivo,
# repite la misma petición con la misma clave y comprueba que el inventario
# bajó exactamente 1 (la repetición no es una segunda venta).
api() { # api MÉTODO ruta token [cuerpo] -> imprime "CÓDIGO\ncuerpo"
  local m="$1" r="$2" t="$3" c="${4:-}"
  if [[ -n "$c" ]]; then
    curl -s -m 30 -X "$m" -o - -w '\n%{http_code}' -H "Authorization: Bearer $t" \
      -H 'Content-Type: application/json' -d "$c" "http://127.0.0.1:$BACK_PUERTO/api/v1$r"
  else
    curl -s -m 30 -X "$m" -o - -w '\n%{http_code}' -H "Authorization: Bearer $t" \
      "http://127.0.0.1:$BACK_PUERTO/api/v1$r"
  fi
}
codigo_de() { tail -n1 <<<"$1"; }
cuerpo_de() { sed '$d' <<<"$1"; }

verificar_caja() { # verificar_caja token_vendedor
  local t="$1" r cod cuerpo turno_id

  # 1. El turno: se reutiliza el abierto o se abre uno con base 0.
  r=$(api GET /caja/turnos/actual "$t"); cod=$(codigo_de "$r")
  ABRIO_TURNO=0
  if [[ "$cod" == "200" ]]; then
    ok "ya había un turno abierto de otra corrida: se reutiliza"
  elif [[ "$cod" == "204" ]]; then
    r=$(api POST /caja/turnos "$t" '{"baseEfectivo":0}'); cod=$(codigo_de "$r")
    if [[ "$cod" == "201" ]]; then ABRIO_TURNO=1; ok "el vendedor abre el turno con base 0 (201)"; else fallo "abrir el turno respondió $cod: $(cuerpo_de "$r")"; return; fi
  else
    fallo "GET /caja/turnos/actual respondió $cod (la caja debe existir en esta rama)"; return
  fi
  turno_id=$(cuerpo_de "$(api GET /caja/turnos/actual "$t")" | json 'o.id')
  [[ -n "$turno_id" ]] && ok "el turno actual es el $turno_id" || { fallo "no se pudo leer el turno actual"; return; }

  # 2. El medio de pago en efectivo.
  r=$(api GET /caja/medios-pago "$t")
  local medio
  medio=$(cuerpo_de "$r" | json 'o.find(m=>m.tipo==="EFECTIVO"&&m.activo).id')
  [[ -n "$medio" ]] && ok "hay un medio de pago en efectivo (id $medio)" || { fallo "no hay medio de pago en efectivo activo"; return; }

  # 3. Un producto del catálogo con existencia de sobra (el de más existencia).
  local codprod
  codprod=$(contar "SELECT codigo FROM productos WHERE empresa_id=1 ORDER BY existencia DESC, producto_id LIMIT 1")
  r=$(api GET "/caja/productos?codigo=$codprod" "$t")
  [[ "$(codigo_de "$r")" == "200" ]] || { fallo "el producto $codprod no se encuentra en la caja ($(codigo_de "$r"))"; return; }
  cuerpo=$(cuerpo_de "$r")
  local pid vendible total
  pid=$(json 'o.id' <<<"$cuerpo"); vendible=$(json 'o.vendible' <<<"$cuerpo")
  # Precio sin IVA más IVA redondeado a pesos (mitad hacia arriba), como el servidor.
  total=$(json 'Math.round(Number(o.precio)*(1+Number(o.tarifaIva))+1e-9)' <<<"$cuerpo")
  [[ "$vendible" == "true" && -n "$total" && "$total" -gt 0 ]] \
    && ok "producto $codprod (id $pid), total a cobrar $total" || { fallo "el producto $codprod no es vendible o no tiene precio"; return; }

  local abierto_ahora=0 esperado0 base
  [[ "$ABRIO_TURNO" == "1" ]] && abierto_ahora=1
  r=$(api GET /caja/turnos/actual/resumen "$t")
  [[ "$(codigo_de "$r")" == "200" ]] || { fallo "el resumen del turno respondió $(codigo_de "$r")"; return; }
  esperado0=$(cuerpo_de "$r" | json 'o.efectivoEsperado'); base=$(cuerpo_de "$r" | json 'o.baseEfectivo')

  # 4. La venta: 1 unidad, en efectivo, con clave nueva. Espera 201.
  local clave antes despues venta venta_id
  clave=$(node -e 'console.log(require("crypto").randomUUID())')
  venta="{\"claveIdempotencia\":\"$clave\",\"lineas\":[{\"productoId\":$pid,\"cantidad\":1}],\"pagos\":[{\"medioId\":$medio,\"monto\":$total,\"recibido\":$total}]}"
  antes=$(contar "SELECT existencia FROM productos WHERE producto_id=$pid")
  r=$(api POST /caja/ventas "$t" "$venta"); cod=$(codigo_de "$r")
  if [[ "$cod" == "201" ]]; then ok "la venta en efectivo se registra (201)"; else fallo "la venta respondió $cod: $(cuerpo_de "$r")"; return; fi
  venta_id=$(cuerpo_de "$r" | json 'o.id')
  despues=$(contar "SELECT existencia FROM productos WHERE producto_id=$pid")
  [[ "$((antes - despues))" == "1" ]] && ok "el inventario bajó exactamente 1 ($antes -> $despues)" || fallo "el inventario pasó de $antes a $despues (se esperaba bajar 1)"

  # 5. La misma petición con la misma clave: se repite la respuesta, no la venta.
  r=$(api POST /caja/ventas "$t" "$venta"); cod=$(codigo_de "$r")
  [[ "$cod" == "200" ]] && ok "la repetición con la misma clave responde 200 (reproducción)" || fallo "la repetición respondió $cod (se esperaba 200)"
  [[ "$(cuerpo_de "$r" | json 'o.id')" == "$venta_id" ]] && ok "es la misma venta ($venta_id)" || fallo "la repetición devolvió otra venta"
  local final
  final=$(contar "SELECT existencia FROM productos WHERE producto_id=$pid")
  [[ "$final" == "$despues" ]] && ok "la repetición no tocó el inventario ($final)" || fallo "la repetición cambió el inventario ($despues -> $final)"
  [[ "$(contar "SELECT COUNT(*) FROM ventas WHERE clave_idempotencia='$clave'")" == "1" ]] \
    && ok "hay una sola venta con esa clave" || fallo "hay más de una venta con la clave"

  # 6. El cierre: el efectivo esperado es la base más lo cobrado en efectivo.
  r=$(api GET /caja/turnos/actual/resumen "$t"); local esperado
  esperado=$(cuerpo_de "$r" | json 'o.efectivoEsperado')
  [[ "$(node -e "console.log(Number('$esperado')===Number('$esperado0')+$total)")" == "true" ]]     && ok "el efectivo esperado subió lo vendido en efectivo ($esperado0 -> $esperado)" || fallo "el efectivo esperado fue $esperado (antes $esperado0, venta $total)"
  if [[ "$abierto_ahora" == "1" ]]; then
    [[ "$(node -e "console.log(Number('$esperado')===Number('$base')+$total)")" == "true" ]]       && ok "turno nuevo: esperado = base $base + venta $total" || fallo "turno nuevo: esperado $esperado distinto de base $base + venta $total"
  fi
  r=$(api POST /caja/turnos/actual/cierre "$t" "{\"efectivoContado\":$esperado}"); cod=$(codigo_de "$r")
  if [[ "$cod" == "200" ]]; then ok "el cierre con el efectivo esperado responde 200"; else fallo "el cierre respondió $cod: $(cuerpo_de "$r")"; return; fi
  [[ "$(cuerpo_de "$r" | json 'o.diferencia!=null && Number(o.diferencia)===0')" == "true" ]] && ok "la diferencia del cierre es 0" || fallo "la diferencia no es 0: $(cuerpo_de "$r" | json 'o.diferencia')"
  r=$(api POST /caja/turnos/actual/cierre "$t" "{\"efectivoContado\":$esperado}"); cod=$(codigo_de "$r")
  [[ "$cod" == "409" ]] && ok "un segundo cierre responde 409" || fallo "el segundo cierre respondió $cod (se esperaba 409)"

  # 7. Se deja un turno abierto para la corrida siguiente (o para quien presente).
  r=$(api POST /caja/turnos "$t" '{"baseEfectivo":0}'); cod=$(codigo_de "$r")
  [[ "$cod" == "201" ]] && ok "se abre un turno nuevo para la siguiente corrida (201)" || fallo "reabrir el turno respondió $cod: $(cuerpo_de "$r")"
}

paso "0. Un puerto en IPv6 también cuenta como ocupado"
node -e 'require("net").createServer().listen(34997,"::1");setTimeout(()=>{},30000)' &
IP6=$!
sleep 2
if puerto_escucha 34997; then ok "el puerto 34997 en [::1] se ve como ocupado"; else fallo "no ve el puerto en [::1]"; fi
kill $IP6 2>/dev/null

paso "0b. Tras actualizar el código, la pantalla reinstala sus dependencias"
# Al traer código nuevo (git) cambia web/package-lock.json, pero node_modules sigue siendo el viejo:
# si arrancar solo instala cuando falta node_modules, la web nueva no encuentra sus paquetes.
PRUEBA_WEB=$(mktemp -d)
dependencias_web_al_dia "$PRUEBA_WEB" && fallo "sin node_modules se da por al día" || ok "sin node_modules hay que instalar"
mkdir -p "$PRUEBA_WEB/node_modules"
touch -d '2026-01-01 10:00' "$PRUEBA_WEB/package-lock.json"
touch -d '2026-01-02 10:00' "$PRUEBA_WEB/node_modules/.package-lock.json"
dependencias_web_al_dia "$PRUEBA_WEB" && ok "instaladas después del package-lock: al día" || fallo "instaladas después del package-lock y no se dan por al día"
touch -d '2026-01-03 10:00' "$PRUEBA_WEB/package-lock.json"
dependencias_web_al_dia "$PRUEBA_WEB" && fallo "package-lock más nuevo que lo instalado y se da por al día" || ok "package-lock más nuevo que lo instalado: hay que reinstalar"
rm -f "$PRUEBA_WEB/node_modules/.package-lock.json"
dependencias_web_al_dia "$PRUEBA_WEB" && fallo "node_modules sin su registro de npm se da por al día" || ok "node_modules a medias: hay que reinstalar"
rm -rf "$PRUEBA_WEB"

# Que arrancar use esa comprobación (y no solo «falta node_modules»): con un node_modules viejo
# tiene que llamar a npm ci, y si npm falla, decir que hace falta internet.
PRUEBA_RAIZ=$(mktemp -d)
mkdir -p "$PRUEBA_RAIZ/web/node_modules" "$PRUEBA_RAIZ/.muestra-datos/registros"
touch -d '2026-01-01 10:00' "$PRUEBA_RAIZ/web/node_modules/.package-lock.json"
touch -d '2026-01-02 10:00' "$PRUEBA_RAIZ/web/package-lock.json"
SALIDA=$( (
  RAIZ="$PRUEBA_RAIZ"; DATOS="$PRUEBA_RAIZ/.muestra-datos"
  npm() { echo "$*" >"$PRUEBA_RAIZ/npm-llamado"; return 1; }
  iniciar_web 2>&1; echo "rc=$?"
) )
[[ -f "$PRUEBA_RAIZ/npm-llamado" ]] && ok "con node_modules viejo, arrancar llama a npm ($(cat "$PRUEBA_RAIZ/npm-llamado"))" \
  || fallo "con node_modules viejo, arrancar no reinstaló la pantalla"
echo "$SALIDA" | grep -q "rc=1" && ok "si npm falla, iniciar_web falla" || fallo "iniciar_web siguió aunque npm falló"
echo "$SALIDA" | grep -q "internet" && ok "el mensaje dice que hace falta internet" || fallo "el mensaje no menciona internet: $SALIDA"
rm -rf "$PRUEBA_RAIZ"

paso "0c. La pantalla compila: no basta con que responda la página"
# Vite sirve index.html (200) aunque un import no resuelva; el que falla es el módulo, con 500.
falsa_web() { # falsa_web puerto código_de_main.jsx -> PID de un servidor de prueba
  node -e 'const [p,c]=process.argv.slice(1);require("http").createServer((q,r)=>{r.statusCode=q.url.startsWith("/src/main.jsx")?Number(c):200;r.end("x")}).listen(Number(p),"127.0.0.1");setTimeout(()=>process.exit(0),20000)' "$1" "$2" >/dev/null 2>&1 &
  echo $!
}
P_ROTA=$(puerto_libre_al_azar); PID_ROTA=$(falsa_web "$P_ROTA" 500)
P_BUENA=$(puerto_libre_al_azar); PID_BUENA=$(falsa_web "$P_BUENA" 200)
sleep 2
web_compila "$P_ROTA" && fallo "con /src/main.jsx en 500 se da la pantalla por buena" || ok "con /src/main.jsx en 500 la pantalla no compila"
web_compila "$P_BUENA" && ok "con /src/main.jsx en 200 la pantalla compila" || fallo "con /src/main.jsx en 200 no se da por buena"
kill "$PID_ROTA" "$PID_BUENA" 2>/dev/null

paso "0d. El ID de cliente de Google (ADR-0041): se lee del archivo y cambia la dirección que se abre"
PRUEBA_RAIZ=$(mktemp -d)
mkdir -p "$PRUEBA_RAIZ/.muestra-datos/registros"
# Llama a iniciar_backend sin construir ni lanzar nada: el falso lanzar_oculto anota lo que heredaría el back.
id_que_recibe_el_back() { # id_que_recibe_el_back carpeta_raíz
  (
    unset SGIP_GOOGLE_CLIENTE_ID
    DATOS="$1/.muestra-datos"; ESTADO="$DATOS/estado"; JAVA_BIN=java; MYSQL_PUERTO=34000
    construir_backend() { BACK_JAR="$DATOS/falso.jar"; }
    lanzar_oculto() { printf '[%s]' "${SGIP_GOOGLE_CLIENTE_ID-sin}" >"$DATOS/heredado"; return 1; }
    iniciar_backend >/dev/null 2>&1
    cat "$DATOS/heredado"
  )
}
direccion_de() { ( DATOS="$1/.muestra-datos"; WEB_PUERTO=5173; url_web ); }
[[ "$(id_que_recibe_el_back "$PRUEBA_RAIZ")" == "[sin]" ]] && ok "sin el archivo, el back no recibe ningún ID" || fallo "sin el archivo, el back recibió un ID"
[[ "$(direccion_de "$PRUEBA_RAIZ")" == "http://127.0.0.1:5173" ]] && ok "sin el archivo se abre 127.0.0.1" || fallo "sin el archivo la dirección es $(direccion_de "$PRUEBA_RAIZ")"
# Como lo deja el Bloc de notas: marca BOM, espacios y fin de línea de Windows. La segunda línea no cuenta.
printf '\xEF\xBB\xBF  123-abc.apps.googleusercontent.com \t\r\notra cosa\r\n' >"$PRUEBA_RAIZ/.muestra-datos/google-cliente-id.txt"
RECIBIDO=$(id_que_recibe_el_back "$PRUEBA_RAIZ")
[[ "$RECIBIDO" == "[123-abc.apps.googleusercontent.com]" ]] && ok "el back recibe la primera línea sin espacios" || fallo "el back recibió $RECIBIDO"
[[ "$(direccion_de "$PRUEBA_RAIZ")" == "http://localhost:5173" ]] && ok "con el archivo se abre localhost" || fallo "con el archivo la dirección es $(direccion_de "$PRUEBA_RAIZ")"
printf '456.apps.googleusercontent.com' >"$PRUEBA_RAIZ/.muestra-datos/google-cliente-id.txt"
RECIBIDO=$(id_que_recibe_el_back "$PRUEBA_RAIZ")
[[ "$RECIBIDO" == "[456.apps.googleusercontent.com]" ]] && ok "también sin salto de línea al final" || fallo "sin salto de línea el back recibió $RECIBIDO"
# Un archivo sin ID (vacío, o solo marca BOM, espacios y fines de línea) es como no tenerlo.
for CONTENIDO in '' '\xEF\xBB\xBF \t\r\n'; do
  printf "$CONTENIDO" >"$PRUEBA_RAIZ/.muestra-datos/google-cliente-id.txt"
  CASO="archivo ${CONTENIDO:+sin ID}"; [[ -n "$CONTENIDO" ]] || CASO="archivo vacío"
  RECIBIDO=$(id_que_recibe_el_back "$PRUEBA_RAIZ")
  [[ "$RECIBIDO" == "[sin]" ]] && ok "$CASO: el back no recibe ningún ID" || fallo "$CASO: el back recibió $RECIBIDO"
  [[ "$(direccion_de "$PRUEBA_RAIZ")" == "http://127.0.0.1:5173" ]] && ok "$CASO: se abre 127.0.0.1" || fallo "$CASO: la dirección es $(direccion_de "$PRUEBA_RAIZ")"
done
rm -rf "$PRUEBA_RAIZ"

paso "1. Detener y arrancar"
bash "$LIB" detener >/dev/null 2>&1
comprobar "arranca sin error" bash "$LIB" arrancar
leer_estado
BACK_1="${BACK_PID:-}"; WEB_1="${WEB_PID:-}"; MYSQL_1="${MYSQL_PID:-}"
PUERTOS=("${MYSQL_PUERTO:-0}" "${BACK_PUERTO:-0}" "${WEB_PUERTO:-0}")
echo "  puertos: mysql=${MYSQL_PUERTO:-?} backend=${BACK_PUERTO:-?} web=${WEB_PUERTO:-?}"

paso "2. El backend responde"
comprobar "backend sano" esperar_backend

paso "3. Entrar como administrador y como vendedor"
T_ADMIN=$(ingresar "$MUESTRA_CORREO_ADMIN" "$MUESTRA_CLAVE_ADMIN")
[[ -n "$T_ADMIN" ]] && ok "administrador entra" || fallo "administrador no entra"
T_VEND=$(ingresar "$MUESTRA_CORREO_VENDEDOR" "$MUESTRA_CLAVE_VENDEDOR")
[[ -n "$T_VEND" ]] && ok "vendedor entra" || fallo "vendedor no entra"
T_PLAT=$(ingresar "$MUESTRA_CORREO_PLATAFORMA" "$MUESTRA_CLAVE_PLATAFORMA")
[[ -n "$T_PLAT" ]] && ok "usuario de plataforma entra" || fallo "plataforma no entra"
CAMBIO=$(curl -s -m 20 -X POST "http://127.0.0.1:$BACK_PUERTO/api/v1/auth/login" \
  -H 'Content-Type: application/json' \
  -d "{\"correo\":\"$MUESTRA_CORREO_ADMIN\",\"clave\":\"$MUESTRA_CLAVE_ADMIN\"}" | json 'o.debeCambiarClave')
[[ "$CAMBIO" == "false" ]] && ok "no obliga a cambiar la clave" || fallo "obliga a cambiar la clave ($CAMBIO)"

paso "4. Una página del catálogo con productos"
N=$(curl -s -m 20 -H "Authorization: Bearer $T_VEND" \
  "http://127.0.0.1:$BACK_PUERTO/api/v1/productos?limite=50" | json 'Array.isArray(o)?o.length:-1')
[[ "${N:-0}" -ge 1 ]] && ok "el catálogo trae $N productos" || fallo "el catálogo no trae productos ($N)"
W=$(curl -s -m 20 "http://127.0.0.1:$WEB_PUERTO/api/v1/productos" -o /dev/null -w '%{http_code}')
[[ "$W" == "401" ]] && ok "la web reenvía /api al backend" || fallo "la web no reenvía /api (HTTP $W)"
W=$(curl -s -m 60 "http://127.0.0.1:$WEB_PUERTO/src/main.jsx" -o /dev/null -w '%{http_code}')
[[ "$W" == "200" ]] && ok "la web compila (/src/main.jsx responde 200)" || fallo "la web no compila (/src/main.jsx respondió $W)"
verificar_caja "$T_VEND"

paso "4b. Los textos con tilde llegaron bien a la base"
# Los guiones hijos ven mysql_muestra (la base propia de la muestra) por las
# funciones exportadas; el puerto viaja en el entorno.
export MYSQL_PUERTO
export -f mysql mysql_muestra
CODIF=$(bash "$AQUI/../database/verificar_codificacion.sh" 2>&1) \
  && ok "database/verificar_codificacion.sh: los textos de la cadena V1-V31 están en UTF-8" \
  || { fallo "database/verificar_codificacion.sh"; echo "$CODIF" | sed 's/^/        /'; }
# Control del otro camino: lo que escribe Flyway por JDBC (V32 en adelante).
# La categoría «Sin categoría» la siembra la V45; sus bytes deben ser UTF-8.
GEN_OK=$(contar "SELECT COUNT(*) FROM categorias WHERE generica = TRUE AND HEX(nombre) = '53696E2063617465676F72C3AD61'")
GEN_MAL=$(contar "SELECT COUNT(*) FROM categorias WHERE generica = TRUE AND HEX(nombre) <> '53696E2063617465676F72C3AD61'")
[[ "${GEN_OK:-0}" -ge 1 && "${GEN_MAL:-1}" == "0" ]] \
  && ok "lo que escribe Flyway también quedó en UTF-8 ($GEN_OK categorías genéricas)" \
  || fallo "la categoría genérica de la V45 no está en UTF-8 (bien=$GEN_OK, mal=$GEN_MAL)"

paso "5. Detener: no queda nada escuchando"
PRODUCTOS_1=$(contar "SELECT COUNT(*) FROM productos")
USUARIOS_1=$(contar "SELECT COUNT(*) FROM usuarios")
CLIENTES_1=$(contar "SELECT COUNT(*) FROM clientes")
# Simular un bloqueo del PIN en plena demostración: al reiniciar NO se repone (como en producción).
# Las columnas son de la V42 y esta rama las tiene: si faltan, es un fallo.
PIN_BLOQUEO=$(contar "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='sgip' AND table_name='usuarios' AND column_name IN ('pin_intentos','pin_bloqueado_en','pin_errados_emitidos','pin_emision_bloqueada_en')")
[[ "$PIN_BLOQUEO" == "4" ]] && ok "la base tiene las columnas del bloqueo del PIN (V42)" || fallo "faltan columnas del bloqueo del PIN ($PIN_BLOQUEO de 4)"
mysql_muestra sgip -e "UPDATE usuarios SET pin_intentos=5, pin_bloqueado_en=NOW(), pin_errados_emitidos=3, pin_emision_bloqueada_en=NOW() WHERE correo='$MUESTRA_CORREO_ADMIN'" >/dev/null 2>&1
[[ "$(contar "SELECT pin_intentos FROM usuarios WHERE correo='$MUESTRA_CORREO_ADMIN'")" == "5" ]] && ok "se simuló un PIN bloqueado" || fallo "no se pudo simular el bloqueo del PIN"
comprobar "detiene sin error" bash "$LIB" detener
sleep 2
for p in "${PUERTOS[@]}"; do
  if puerto_escucha "$p"; then fallo "el puerto $p sigue escuchando"; else ok "puerto $p libre"; fi
done
for pid in "$BACK_1" "$WEB_1" "$MYSQL_1"; do
  if [[ -n "$pid" ]] && proceso_vivo "$pid"; then fallo "el proceso $pid sigue vivo"; else ok "proceso ${pid:-?} terminado"; fi
done

paso "6. Arrancar otra vez: sin duplicados"
comprobar "arranca de nuevo" bash "$LIB" arrancar
leer_estado
comprobar "backend sano otra vez" esperar_backend
PRODUCTOS_2=$(contar "SELECT COUNT(*) FROM productos")
USUARIOS_2=$(contar "SELECT COUNT(*) FROM usuarios")
CLIENTES_2=$(contar "SELECT COUNT(*) FROM clientes")
[[ -n "$PRODUCTOS_1" && "$PRODUCTOS_1" == "$PRODUCTOS_2" ]] && ok "productos: $PRODUCTOS_2" || fallo "productos $PRODUCTOS_1 -> $PRODUCTOS_2"
[[ -n "$USUARIOS_1" && "$USUARIOS_1" == "$USUARIOS_2" ]] && ok "usuarios: $USUARIOS_2" || fallo "usuarios $USUARIOS_1 -> $USUARIOS_2"
[[ -n "$CLIENTES_1" && "$CLIENTES_1" == "$CLIENTES_2" ]] && ok "clientes: $CLIENTES_2" || fallo "clientes $CLIENTES_1 -> $CLIENTES_2"
DUP=$(contar "SELECT COUNT(*) FROM (SELECT correo FROM usuarios GROUP BY correo HAVING COUNT(*)>1) x")
[[ "$DUP" == "0" ]] && ok "ningún correo repetido" || fallo "correos repetidos: $DUP"
PIN=$(contar "SELECT pin_hash IS NOT NULL FROM usuarios WHERE correo='$MUESTRA_CORREO_ADMIN'")
[[ "$PIN" == "1" ]] && ok "el administrador tiene PIN (pin_hash)" || fallo "el administrador no tiene PIN (pin_hash=$PIN)"
LIMPIO=$(contar "SELECT pin_intentos=0 AND pin_bloqueado_en IS NULL AND pin_errados_emitidos=0 AND pin_emision_bloqueada_en IS NULL FROM usuarios WHERE correo='$MUESTRA_CORREO_ADMIN'")
[[ "$LIMPIO" == "0" ]] && ok "reiniciar no repone el bloqueo del PIN (los datos se conservan)" || fallo "el reinicio repuso el bloqueo del PIN a escondidas"
T2=$(ingresar "$MUESTRA_CORREO_VENDEDOR" "$MUESTRA_CLAVE_VENDEDOR")
[[ -n "$T2" ]] && ok "el vendedor sigue entrando" || fallo "el vendedor no entra tras reiniciar"

paso "7. Arranque doble: solo abre el navegador"
BACK_2="$BACK_PID"; WEB_2="$WEB_PID"
SALIDA=$(bash "$LIB" arrancar 2>&1)
echo "$SALIDA" | grep -qi "ya está en marcha" && ok "avisa que ya estaba en marcha" || fallo "no detectó el arranque doble"
leer_estado
[[ "$BACK_PID" == "$BACK_2" && "$WEB_PID" == "$WEB_2" ]] && ok "los procesos son los mismos" || fallo "se duplicaron procesos"
echo "$SALIDA" | grep -qF "$(url_web)" && ok "abre en $(url_web)" || fallo "la dirección no es $(url_web)"

paso "7b. Detener"
PUERTOS=("$MYSQL_PUERTO" "$BACK_PUERTO" "$WEB_PUERTO")
bash "$LIB" detener >/dev/null 2>&1
sleep 2
for p in "${PUERTOS[@]}"; do
  if puerto_escucha "$p"; then fallo "el puerto $p sigue escuchando"; else ok "puerto $p libre"; fi
done

paso "8. Un registro viejo con un PID ajeno no mata nada"
node -e 'setTimeout(()=>{},600000)' &
AJENO=$!
sleep 1
AJENO_W=$(cat /proc/$AJENO/winpid)
mkdir -p "$DATOS"
printf 'MYSQL_PID=
MYSQL_PUERTO=
BACK_PID=
BACK_PUERTO=
WEB_PID=%s
WEB_PUERTO=34998
' "$AJENO_W" > "$ESTADO"
SALIDA=$(bash "$LIB" detener 2>&1)
proceso_vivo "$AJENO_W" node.exe && ok "el proceso ajeno sigue vivo" || fallo "se mató un proceso ajeno"
echo "$SALIDA" | grep -q "no es de la muestra" && ok "lo explica en claro" || fallo "no explicó el registro viejo"
[[ ! -f "$ESTADO" ]] && ok "el registro viejo se borró" || fallo "el registro viejo sigue ahí"
printf 'MYSQL_PID=
MYSQL_PUERTO=
BACK_PID=
BACK_PUERTO=
WEB_PID=%s
WEB_PUERTO=34998
' "$AJENO_W" > "$ESTADO"

paso "9. Cerrojo viejo y arranque doble mientras arranca"
mkdir -p "$DATOS/.lock"; echo 999999 > "$DATOS/.lock/pid"
SAL1="$DATOS/primero.log"
( bash "$LIB" arrancar > "$SAL1" 2>&1 ) &
PRIMERO=$!
sleep 5
SEGUNDO=$(bash "$LIB" arrancar 2>&1)
echo "$SEGUNDO" | grep -q "ya se está iniciando" && ok "el segundo aviso: ya se está iniciando" || fallo "el segundo no detectó el cerrojo: $SEGUNDO"
wait $PRIMERO
leer_estado
comprobar "el primero terminó y todo está en marcha" en_marcha
comprobar "el backend responde" esperar_backend
proceso_vivo "$AJENO_W" node.exe && ok "el proceso ajeno sigue vivo tras arrancar" || fallo "arrancar mató el proceso ajeno"
[[ ! -d "$DATOS/.lock" ]] && ok "el cerrojo se quitó" || fallo "el cerrojo quedó"
kill $AJENO 2>/dev/null

paso "10. Si el cerrojo no se consigue, lo dice y falla"
CODIGO=$( ( mkdir() { return 1; }; rm() { :; }; adquirir_cerrojo >/dev/null 2>&1; echo $? ) )
[[ "$CODIGO" == "3" ]] && ok "adquirir_cerrojo distingue «perdí los dos intentos» (3)" || fallo "adquirir_cerrojo devolvió $CODIGO, se esperaba 3"
SALIDA=$( ( mkdir() { return 1; }; rm() { :; }; arrancar 2>&1; echo "rc=$?" ) )
echo "$SALIDA" | grep -q "otra ejecución tiene el cerrojo" && ok "arrancar explica el cerrojo" || fallo "arrancar no explicó el cerrojo"
echo "$SALIDA" | grep -q "rc=1" && ok "arrancar sale con error" || fallo "arrancar no salió con error"

paso "11. La línea de comando de Vite lleva la carpeta web de esta copia"
leer_estado
CMD=$(linea_de_comando "$WEB_PID")
echo "$CMD" | grep -qF "$(winpath "$RAIZ/web")" && ok "la línea de comando de Vite incluye $(winpath "$RAIZ/web")" || fallo "no incluye la ruta web: $CMD"

paso "Cierre"
PUERTOS=("$MYSQL_PUERTO" "$BACK_PUERTO" "$WEB_PUERTO")
bash "$LIB" detener >/dev/null 2>&1
sleep 2
for p in "${PUERTOS[@]}"; do
  if puerto_escucha "$p"; then fallo "el puerto $p sigue escuchando al final"; fi
done

echo
if [[ $FALLOS -eq 0 ]]; then echo "RESULTADO: todo bien (0 fallos)"; exit 0; fi
echo "RESULTADO: $FALLOS fallo(s)"; exit 1

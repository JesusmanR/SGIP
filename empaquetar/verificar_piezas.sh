#!/usr/bin/env bash
# Pruebas rápidas de las piezas del paquete de entrega (segundos; no arranca nada ni genera el zip):
#   1. .vscode/tasks.json es JSON válido (quitando sus comentarios de línea);
#   2. el lanzador (herramientas/sgip.ps1, cargado con «.» sin arrancar nada) clasifica bien la versión de
#      mysqld (MySQL 8.0.16, 8.4, 9.7 sirven; 8.0.15, 5.7 y MariaDB no) y detecta rutas en OneDrive o que no
#      caben en la página de códigos ANSI;
#   3. la revisión de la lista del zip (empaquetar/lib/revisar_zip.sh) acepta lo versionado y lo generado
#      conocido, y rechaza secretos y archivos sueltos.
# La llama verificar_paquete.sh al empezar; también se puede correr sola:  bash empaquetar/verificar_piezas.sh
set -u

AQUI="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$AQUI/.." && pwd)"
FALLOS=0
ok()    { echo "  OK    $*"; }
fallo() { echo "  FALLO $*"; FALLOS=$((FALLOS + 1)); }
paso()  { echo; echo "== $*"; }

# ---------------------------------------------------------------------------------------------------
paso "Piezas 1. .vscode/tasks.json es JSON válido"
if node -e '
  const fs = require("fs");
  const texto = fs.readFileSync(process.argv[1], "utf8").split("\n").filter((l) => !/^\s*\/\//.test(l)).join("\n");
  const o = JSON.parse(texto);
  const etiquetas = o.tasks.map((t) => t.label).join(",");
  if (etiquetas !== "Iniciar SGIP,Detener SGIP") throw new Error("tareas: " + etiquetas);
  for (const t of o.tasks) if (!/[\\/](INICIAR|DETENER)-SGIP\.cmd$/.test(t.args[1])) throw new Error("ruta: " + t.args[1]);
' "$REPO/.vscode/tasks.json" 2>"${TMPDIR:-/tmp}/tasks-json.err"; then
  ok "tasks.json se lee con JSON.parse y llama a INICIAR/DETENER-SGIP.cmd"
else
  fallo "tasks.json no es JSON válido: $(head -c 300 "${TMPDIR:-/tmp}/tasks-json.err")"
fi

# ---------------------------------------------------------------------------------------------------
paso "Piezas 2. El lanzador: versión de MySQL y rutas"
# Se carga sgip.ps1 con «.» (sin arrancar nada) y se le preguntan sus funciones; cada respuesta sale en una
# línea «caso|resultado».
PS1="$(cygpath -w "$REPO/herramientas/sgip.ps1")"
SALIDA=$(SGIP_PS1="$PS1" powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command '
  . $env:SGIP_PS1
  $casos = [ordered]@{
    "mysql-8.0.16" = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe  Ver 8.0.16 for Win64 on x86_64 (MySQL Community Server - GPL)"
    "mysql-8.0.15" = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqld.exe  Ver 8.0.15 for Win64 on x86_64 (MySQL Community Server - GPL)"
    "mysql-8.4"    = "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe  Ver 8.4.3 for Win64 on x86_64 (MySQL Community Server - GPL)"
    "mysql-9.7"    = "C:\Program Files\MySQL\MySQL Server 9.7\bin\mysqld.exe  Ver 9.7.2 for Win64 on x86_64 (MySQL Community Server - GPL)"
    "mariadb-10.4" = "C:\xampp\mysql\bin\mysqld.exe  Ver 10.4.32-MariaDB for Win64 on AMD64 (mariadb.org binary distribution)"
    "mysql-5.7"    = "C:\Program Files\MySQL\MySQL Server 5.7\bin\mysqld.exe  Ver 5.7.44 for Win64 on x86_64 (MySQL Community Server (GPL))"
    "basura"       = "no es una versión"
  }
  foreach ($c in $casos.Keys) {
    $r = Clasificar-Version-MySQL $casos[$c]
    "$c|$($r.version)|mariadb=$($r.mariadb)|apta=$($r.apta)"
  }
  "onedrive-si|" + (Esta-En-OneDrive "C:\Users\ana\OneDrive\Escritorio\SGIP")
  "onedrive-empresa|" + (Esta-En-OneDrive "C:\Users\ana\OneDrive - Colegio\SGIP")
  "onedrive-no|" + (Esta-En-OneDrive "C:\SGIP")
  "ansi-tildes|" + (Ruta-Cabe-En-ANSI "C:\Users\ana\Escritorio\Proyecto Fínal ñandú")
  "ansi-chino|" + (Ruta-Cabe-En-ANSI ("C:\Users\ana\" + [char]0x9879 + [char]0x76EE))
' </dev/null 2>&1 | tr -d '\r')
esperado() { # esperado caso "resultado esperado" "descripción"
  local linea
  linea=$(grep -m1 "^$1|" <<<"$SALIDA")
  [[ "$linea" == "$1|$2" ]] && ok "$3" || fallo "$3 (obtenido: ${linea:-nada})"
}
esperado mysql-8.0.16 "8.0.16|mariadb=False|apta=True" "MySQL 8.0.16 sirve (mínimo)"
esperado mysql-8.0.15 "8.0.15|mariadb=False|apta=False" "MySQL 8.0.15 no sirve"
esperado mysql-8.4 "8.4.3|mariadb=False|apta=True" "MySQL 8.4 sirve"
esperado mysql-9.7 "9.7.2|mariadb=False|apta=True" "MySQL 9.7 sirve"
esperado mariadb-10.4 "10.4.32|mariadb=True|apta=False" "MariaDB 10.4 (XAMPP) no sirve aunque su número sea mayor"
esperado mysql-5.7 "5.7.44|mariadb=False|apta=False" "MySQL 5.7 no sirve"
esperado basura "|mariadb=False|apta=False" "una salida sin versión no sirve"
esperado onedrive-si "True" "detecta una carpeta de OneDrive"
esperado onedrive-empresa "True" "detecta OneDrive de empresa («OneDrive - …»)"
esperado onedrive-no "False" "C:\\SGIP no es OneDrive"
esperado ansi-tildes "True" "una ruta con tildes y eñes cabe en la página ANSI (1252)"
esperado ansi-chino "False" "una ruta con caracteres chinos no cabe en la página ANSI"

# ---------------------------------------------------------------------------------------------------
paso "Piezas 3. Revisión de la lista del zip (lista blanca y lista negra)"
# shellcheck source=lib/revisar_zip.sh
source "$AQUI/lib/revisar_zip.sh"
PRUEBA="$(mktemp -d)"
COMMIT_PRUEBA="$(git -C "$REPO" rev-parse HEAD)"
# Una lista buena: unos archivos versionados de verdad y lo generado conocido.
{
  echo "SGIP/"
  echo "SGIP/README.md"
  echo "SGIP/web/package.json"
  echo "SGIP/backend/pom.xml"
  echo "SGIP/entrega/"
  echo "SGIP/entrega/backend/sgip.jar"
  echo "SGIP/entrega/java/bin/java.exe"
  echo "SGIP/web/dist/index.html"
  echo "SGIP/web/dist/assets/index-abc.js"
  echo "SGIP/database/entrega/sgip_entrega.sql"
  echo "SGIP/database/entrega/usuarios_entrega.sql"
} >"$PRUEBA/buena.txt"
revisar_lista_zip "$PRUEBA/buena.txt" "$REPO" "$COMMIT_PRUEBA" no >"$PRUEBA/salida.txt" 2>&1 \
  && ok "acepta lo versionado y lo generado conocido" || { fallo "rechazó una lista buena:"; sed 's/^/        /' "$PRUEBA/salida.txt"; }
caso_malo() { # caso_malo "entrada" "descripción" [informe si|no]
  cp "$PRUEBA/buena.txt" "$PRUEBA/mala.txt"; echo "$1" >>"$PRUEBA/mala.txt"
  if revisar_lista_zip "$PRUEBA/mala.txt" "$REPO" "$COMMIT_PRUEBA" "${3:-no}" >"$PRUEBA/salida.txt" 2>&1; then
    fallo "aceptó $2 ($1)"
  else
    grep -qF "$1" "$PRUEBA/salida.txt" && ok "rechaza $2 y lo nombra" || fallo "rechaza $2 pero no lo nombra"
  fi
}
caso_malo "SGIP/backend/src/main/resources/application.yml" "un application.yml"
caso_malo "SGIP/backend/src/main/resources/application-prod.properties" "un application*.properties"
caso_malo "SGIP/.env" "un .env"
caso_malo "SGIP/web/.env.local" "un .env.local"
caso_malo "SGIP/web/.npmrc" "un .npmrc"
caso_malo "SGIP/.claude/settings.local.json" "un settings.local.json"
caso_malo "SGIP/.git/config" "la carpeta .git"
caso_malo "SGIP/llaves/servidor.key" "un .key"
caso_malo "SGIP/id_rsa" "una llave SSH"
caso_malo "SGIP/.muestra-datos/estado" "los datos de la muestra"
caso_malo "SGIP/datos-sgip/estado.json" "los datos del paquete"
caso_malo "SGIP/web/node_modules/react/index.js" "node_modules"
caso_malo "SGIP/backend/target/backend.jar" "target"
caso_malo "SGIP/notas-sueltas.txt" "un archivo sin versionar fuera de lo generado"
caso_malo "SGIP/docs/informe/SGIP_Informe_suelto.docx" "un documento del informe sin --informe-desde"
caso_malo "SGIP/docs/informe/~\$IP_Anexo.docx" "un temporal de Word aun con --informe-desde" si
caso_malo "OTRA/README.md" "una entrada fuera de SGIP/"
cp "$PRUEBA/buena.txt" "$PRUEBA/informe.txt"; echo "SGIP/docs/informe/SGIP_Informe_suelto.docx" >>"$PRUEBA/informe.txt"
revisar_lista_zip "$PRUEBA/informe.txt" "$REPO" "$COMMIT_PRUEBA" si >/dev/null 2>&1 \
  && ok "con --informe-desde acepta documentos sueltos en docs/informe" || fallo "con --informe-desde rechazó docs/informe"
# Un archivo versionado que falte en el zip también es un error (el zip debe llevar todo el código).
revisar_lista_zip "$PRUEBA/buena.txt" "$REPO" "$COMMIT_PRUEBA" no --completo >"$PRUEBA/salida.txt" 2>&1 \
  && fallo "con --completo aceptó una lista a la que le falta casi todo el código" || ok "con --completo exige todos los archivos versionados"
# El commit empaquetado viaja dentro del zip (SGIP/entrega/COMMIT): verificar_paquete.sh --zip lo lee de ahí.
mkdir -p "$PRUEBA/zip/SGIP/entrega"
printf '%s\r\n' "$COMMIT_PRUEBA" >"$PRUEBA/zip/SGIP/entrega/COMMIT"
/c/Windows/System32/tar.exe -a -c -f "$(cygpath -w "$PRUEBA/con-commit.zip")" -C "$(cygpath -w "$PRUEBA/zip")" SGIP >/dev/null 2>&1
[[ "$(commit_del_zip "$PRUEBA/con-commit.zip")" == "$COMMIT_PRUEBA" ]] && ok "commit_del_zip lee SGIP/entrega/COMMIT (sin retornos de carro)" \
  || fallo "commit_del_zip leyó '$(commit_del_zip "$PRUEBA/con-commit.zip")'"
rm -f "$PRUEBA/zip/SGIP/entrega/COMMIT"; echo x >"$PRUEBA/zip/SGIP/entrega/otro"
/c/Windows/System32/tar.exe -a -c -f "$(cygpath -w "$PRUEBA/sin-commit.zip")" -C "$(cygpath -w "$PRUEBA/zip")" SGIP >/dev/null 2>&1
[[ -z "$(commit_del_zip "$PRUEBA/sin-commit.zip")" ]] && ok "un zip sin COMMIT da vacío" || fallo "un zip sin COMMIT dio algo"
rm -rf "$PRUEBA"

# ---------------------------------------------------------------------------------------------------
paso "Piezas 4. Los usuarios de ejemplo se ponen solo la primera vez (nada se repone a escondidas)"
node -e '
  const t = require("fs").readFileSync(process.argv[1], "utf8");
  const f = t.slice(t.indexOf("function Iniciar-Base"), t.indexOf("function Iniciar-Back"));
  const usuarios = f.indexOf("$Usuarios");
  const marca = f.indexOf("Set-Content -LiteralPath $MarcaCargada");
  const carga = f.indexOf("$Volcado");
  const cierre = f.slice(marca).search(/\r?\n    \}\r?\n/) + marca;   // fin del bloque if ($primeraVez)
  if (!(marca > 0 && cierre > marca && carga > 0 && carga < usuarios && usuarios < marca && marca < cierre)) process.exit(1);
' "$REPO/herramientas/sgip.ps1" && ok "Iniciar-Base aplica usuarios_entrega.sql dentro de la primera vez, antes de la marca base.cargada" \
  || fallo "Iniciar-Base repone los usuarios fuera de la primera vez (o antes de la carga/después de la marca)"

echo
if [[ $FALLOS -eq 0 ]]; then echo "PIEZAS: todo bien (0 fallos)"; exit 0; fi
echo "PIEZAS: $FALLOS fallo(s)"; exit 1

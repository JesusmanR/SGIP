#!/usr/bin/env bash
# Revisión de la lista de un zip de entrega (la usan empaquetar.sh antes de dar el zip por bueno y
# verificar_paquete.sh / verificar_piezas.sh en sus pruebas). Solo define funciones.
#
#   revisar_lista_zip LISTA REPO COMMIT INFORME [--completo]
#     LISTA    archivo con una entrada del zip por línea (unzip -Z1); las carpetas terminan en «/»
#     REPO     el repositorio git; COMMIT el commit empaquetado
#     INFORME  «si» si el zip lleva los documentos del informe (--informe-desde), «no» si no
#     --completo  exige además que estén TODOS los archivos versionados del commit
#   Devuelve 0 si todo está bien; si no, imprime cada problema (con la entrada) y devuelve 1.
#
# Dos reglas:
#   - lista blanca: cada archivo está versionado en el commit o en una carpeta generada conocida
#     (entrega/, web/dist/, database/entrega/ y, con el informe, docs/informe/);
#   - lista negra: ningún secreto ni dato local, aunque estuviera versionado por error.
revisar_lista_zip() {
  local lista="$1" repo="$2" commit="$3" informe="$4" completo="${5:-}"
  local versionados
  versionados="$(mktemp)"
  git -C "$repo" -c core.quotepath=off ls-tree -r --name-only "$commit" >"$versionados" || { rm -f "$versionados"; echo "  no pude leer los archivos del commit $commit"; return 1; }
  # Un solo awk recorre la lista (miles de entradas): primero lee lo versionado y después revisa el zip.
  awk -v informe="$informe" -v completo="$completo" '
    NR == FNR { versionado[$0] = 1; next }
    {
      sub(/\r$/, "")
      e = $0
      if (e == "") next
      if (substr(e, 1, 5) != "SGIP/") { print "  fuera de la carpeta SGIP/: " e; mal = 1; next }
      rel = substr(e, 6)
      if (rel == "") next
      r = "/" rel
      # Lista negra (también para carpetas).
      negra = 0
      if (r ~ /\/application(-[^\/]*)?\.(ya?ml|properties)$/) negra = 1
      if (r ~ /\/\.env(\.[^\/]*)?$/ && r !~ /\/\.env\.ejemplo$/) negra = 1
      if (r ~ /\.(key|pem|p12|pfx|jks|keystore)$/) negra = 1
      if (r ~ /\/id_(rsa|dsa|ecdsa|ed25519)[^\/]*$/) negra = 1
      if (r ~ /\/\.npmrc$/ || r ~ /\/settings\.local\.json$/ || r ~ /\/credenciales[^\/]*\.json$/) negra = 1
      if (r ~ /\/(\.git|\.muestra-datos|datos-sgip|node_modules|target)(\/|$)/) negra = 1
      if (r ~ /\/~\$/) negra = 1
      if (negra) { print "  prohibido (secreto o dato local): " e; mal = 1; next }
      if (rel ~ /\/$/) next
      visto[rel] = 1
      # Lista blanca.
      if (rel in versionado) next
      if (rel ~ /^(entrega|web\/dist|database\/entrega)\//) next
      if (informe == "si" && rel ~ /^docs\/informe\//) next
      print "  ni versionado ni generado conocido: " e; mal = 1
    }
    END {
      if (completo == "--completo") {
        for (v in versionado) if (!(v in visto)) { print "  falta en el zip (versionado): SGIP/" v; mal = 1; faltan++ ; if (faltan >= 20) break }
      }
      exit mal ? 1 : 0
    }
  ' "$versionados" "$lista"
  local codigo=$?
  rm -f "$versionados"
  return $codigo
}

# commit_del_zip ZIP: el commit con que se armó el zip (lo escribe empaquetar.sh en SGIP/entrega/COMMIT);
# vacío si el zip no lo trae.
commit_del_zip() {
  unzip -p "$1" SGIP/entrega/COMMIT 2>/dev/null | tr -d '\r\n '
}

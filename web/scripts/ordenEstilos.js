/**
 * El orden de las hojas en el build: base.css, luego comun.css y después las de pantalla. Lo fija el
 * grupo de trozos «estilos» de vite.config.js; esto comprueba que el resultado real lo respeta.
 * Las marcas son reglas que solo existen en cada hoja.
 */
const MARCA_BASE = '.casilla input:focus-visible'
const MARCA_COMUN = '.encabezado-pagina{'

/**
 * @param {string} html  el index.html del build
 * @param {(nombre: string) => string | undefined} leerCss  lee una hoja de assets/ por su nombre
 * @returns {string[]} los errores; vacío si el orden es el correcto
 */
export function comprobarOrdenEstilos(html, leerCss) {
  const hojas = [...html.matchAll(/<link\b[^>]*rel="stylesheet"[^>]*href="[^"]*\/assets\/([^"]+\.css)"/g)].map((m) => m[1])
  if (hojas.length === 0) return ['index.html no enlaza ninguna hoja de estilos']
  const primera = hojas[0]
  if (!/^estilos-[\w-]+\.css$/.test(primera)) {
    return [`la primera hoja de index.html es ${primera}, no estilos-*.css (base.css y comun.css)`]
  }
  const css = leerCss(primera) ?? ''
  const base = css.indexOf(MARCA_BASE)
  const comun = css.indexOf(MARCA_COMUN)
  const errores = []
  if (base < 0) errores.push(`${primera} no trae base.css`)
  if (comun < 0) errores.push(`${primera} no trae comun.css`)
  if (base >= 0 && comun >= 0 && base > comun) errores.push(`en ${primera} base.css va después de comun.css`)
  return errores
}

// Resaltado de sintaxis mínimo para las láminas de código del video (Java, JavaScript/JSX y SQL).
// Hecho a mano para no añadir dependencias: reconoce comentarios, cadenas, anotaciones, números,
// palabras reservadas, tipos (palabra con mayúscula inicial) y llamadas (palabra seguida de «(»).
// Devuelve HTML con <span class="t-…">; los colores salen de web/src/estilos/tokens.css (ver laminas.mjs).

const PALABRAS = {
  java: new Set(`abstract boolean break case catch class continue default do double else enum extends final finally
    for if implements import instanceof int interface long new null package private protected public record return
    static super switch this throw throws true false try var void while`.split(/\s+/)),
  js: new Set(`async await break case catch class const continue default delete do else export extends false finally
    for from function if import in instanceof let new null of return switch this throw true try typeof undefined var
    void while`.split(/\s+/)),
  sql: new Set(`add alter column and as by check constraint create default delete drop exists foreign from ignore index insert
    into key not null on or primary references select set table unique update values where for`.split(/\s+/)),
}

const LETRA = 'A-Za-z_$À-ɏ'
const REGLAS = {
  java: [
    ['comentario', /\/\*[\s\S]*?\*\//y], ['comentario', /\/\/[^\n]*/y],
    ['cadena', /"(?:[^"\\\n]|\\.)*"/y], ['cadena', /'(?:[^'\\\n]|\\.)*'/y],
    ['anotacion', /@[A-Za-z_]\w*/y],
  ],
  js: [
    ['comentario', /\/\*[\s\S]*?\*\//y], ['comentario', /\/\/[^\n]*/y],
    ['cadena', /"(?:[^"\\\n]|\\.)*"/y], ['cadena', /'(?:[^'\\\n]|\\.)*'/y], ['cadena', /`(?:[^`\\]|\\.)*`/y],
  ],
  sql: [
    ['comentario', /--[^\n]*/y], ['cadena', /'(?:[^'\n]|'')*'/y], ['cadena', /`[^`\n]*`/y],
  ],
}

const escapar = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
const envolver = (clase, s) => s.split('\n').map((t) => (t ? `<span class="t-${clase}">${escapar(t)}</span>` : '')).join('\n')

/** Resalta `codigo` (varias líneas) según `lenguaje` ('java', 'js', 'sql' o cualquier otro = texto plano). */
export function resaltar(codigo, lenguaje) {
  const reglas = REGLAS[lenguaje]
  if (!reglas) return escapar(codigo)
  const palabras = PALABRAS[lenguaje]
  const numero = /\d[\d_]*(?:\.\d+)?/y
  const ident = new RegExp(`[${LETRA}][${LETRA}0-9]*`, 'y')
  let html = ''
  let i = 0
  while (i < codigo.length) {
    let hecho = false
    for (const [clase, re] of reglas) {
      re.lastIndex = i
      const m = re.exec(codigo)
      if (m) { html += envolver(clase, m[0]); i += m[0].length; hecho = true; break }
    }
    if (hecho) continue
    numero.lastIndex = i
    const anterior = codigo[i - 1] ?? ' '
    let m = !new RegExp(`[${LETRA}0-9]`).test(anterior) && numero.exec(codigo)
    if (m) { html += envolver('numero', m[0]); i += m[0].length; continue }
    ident.lastIndex = i
    m = ident.exec(codigo)
    if (m) {
      const w = m[0]
      const siguiente = codigo.slice(i + w.length).match(/^\s*\(/)
      const clave = lenguaje === 'sql' ? w.toLowerCase() : w
      let clase = null
      if (palabras.has(clave)) clase = 'clave'
      else if (lenguaje !== 'sql' && /^[A-Z]/.test(w)) clase = 'tipo'
      else if (siguiente) clase = 'llamada'
      html += clase ? envolver(clase, w) : escapar(w)
      i += w.length
      continue
    }
    html += escapar(codigo[i])
    i++
  }
  return html
}

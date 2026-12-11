/**
 * Imprime solo el recibo, como una tirilla continua de 80 mm.
 *
 * `@page { size: 80mm auto }` no es CSS válido (una longitud no se mezcla con
 * `auto`) y Chrome lo descarta y cae a Carta. Por eso se mide el recibo en
 * milímetros, a 80 mm de ancho, y se fija esa altura exacta en un `@page`
 * temporal. El recibo se copia a un contenedor propio (`.recibo-impresion`):
 * al imprimir, `caja.css` oculta con `display: none` todo lo demás, así que
 * no sobran páginas en blanco.
 */
// El recibo se imprime en rollo de 80 mm; el alto se ajusta al contenido.
const ANCHO_MM = 80
const PX_POR_MM = 96 / 25.4
const ALTO_MINIMO_MM = 20
const PLAZO_DE_LIMPIEZA_MS = 60_000
// Tope para esperar a las imágenes (el logo): pasado esto se imprime sin ellas.
const PLAZO_DE_IMAGENES_MS = 2000

// La impresión en curso: un doble clic recibe la misma promesa en vez de imprimir dos veces.
let enCurso = null

/** Espera a que cada imagen pendiente del recibo cargue o falle, con un tope de 2 s en total. */
function esperarImagenes(recibo) {
  const pendientes = [...recibo.querySelectorAll('img')].filter((img) => !img.complete)
  if (pendientes.length === 0) return Promise.resolve()
  return new Promise((resolver) => {
    let faltan = pendientes.length
    const quitarOyentes = () => pendientes.forEach((img) => {
      img.removeEventListener('load', terminada)
      img.removeEventListener('error', terminada)
    })
    const plazo = setTimeout(() => { quitarOyentes(); resolver() }, PLAZO_DE_IMAGENES_MS)
    function terminada() {
      faltan -= 1
      if (faltan === 0) { clearTimeout(plazo); resolver() }
    }
    pendientes.forEach((img) => {
      img.addEventListener('load', terminada, { once: true })
      img.addEventListener('error', terminada, { once: true })
    })
  })
}

// Pasos: 1. se copia el recibo de la pantalla a un contenedor aparte (para que solo eso salga impreso),
// 2. se fija el tamaño de página según su alto, 3. se abre el diálogo de impresión, 4. se limpia al terminar (o a los 60 s).
/**
 * Devuelve una promesa que se resuelve cuando `window.print()` retorna y se rechaza si lanza.
 * Mientras una impresión está en curso, otra llamada recibe la misma promesa.
 */
export function imprimirRecibo() {
  if (enCurso) return enCurso
  const inicial = document.querySelector('.recibo')
  if (!inicial) return Promise.resolve()
  enCurso = esperarImagenes(inicial)
    .then(imprimirAhora)
    .finally(() => { enCurso = null })
  return enCurso
}

function imprimirAhora() {
  // Se vuelve a buscar: pudo cerrarse la pantalla del recibo durante la espera.
  const original = document.querySelector('.recibo')
  if (!original) return

  // Una impresión anterior que no avisó de su fin no debe dejar copias viejas.
  document.querySelectorAll('.recibo-impresion, style[data-impresion-recibo]').forEach((n) => n.remove())

  const contenedor = document.createElement('div')
  contenedor.className = 'recibo-impresion'
  contenedor.setAttribute('aria-hidden', 'true')
  contenedor.appendChild(original.cloneNode(true))
  document.body.appendChild(contenedor)

  // +1 mm de holgura: un redondeo hacia abajo cortaría la última línea.
  const alto = Math.max(ALTO_MINIMO_MM, Math.ceil(contenedor.offsetHeight / PX_POR_MM) + 1)
  const estilo = document.createElement('style')
  estilo.setAttribute('data-impresion-recibo', '')
  estilo.textContent = `@page { size: ${ANCHO_MM}mm ${alto}mm; margin: 0; }`
  document.head.appendChild(estilo)

  let plazo
  const limpiar = () => {
    clearTimeout(plazo)
    window.removeEventListener('afterprint', limpiar)
    estilo.remove()
    contenedor.remove()
  }
  window.addEventListener('afterprint', limpiar)
  plazo = setTimeout(limpiar, PLAZO_DE_LIMPIEZA_MS)
  try {
    window.print()
  } catch (error) {
    limpiar()
    throw error
  }
}

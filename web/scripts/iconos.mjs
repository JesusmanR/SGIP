// La parte pura de scripts/generar-iconos.mjs: qué PNG salen, de qué SVG de public/ sale cada uno y la
// página que se fotografía. Vive aparte para que src/servicios/instalable.prueba.js la pruebe sin abrir Chrome.

export const FONDO_ICONO = '#6C54DF' // --marca-morado de src/estilos/tokens.css (la prueba los compara)

// - icono-192.png e icono-512.png: el ícono de la app (icono.svg) tal cual, con las esquinas transparentes.
// - icono-maskable-512.png: fondo morado a sangre y el ícono al 80 % en el centro, para que el recorte de
//   Android (círculo, gota…) nunca corte la «S».
// - apple-touch-icon.png: opaco y a sangre (iOS pinta de negro la transparencia y redondea él mismo).
// - favicon.png: el favicon (favicon.svg, la «S» simplificada a color), para los navegadores sin favicon SVG.
export const ICONOS = [
  { archivo: 'iconos/icono-192.png', fuente: 'icono.svg', lado: 192, escala: 1, aSangre: false },
  { archivo: 'iconos/icono-512.png', fuente: 'icono.svg', lado: 512, escala: 1, aSangre: false },
  { archivo: 'iconos/icono-maskable-512.png', fuente: 'icono.svg', lado: 512, escala: 0.8, aSangre: true },
  { archivo: 'iconos/apple-touch-icon.png', fuente: 'icono.svg', lado: 180, escala: 1, aSangre: true },
  { archivo: 'favicon.png', fuente: 'favicon.svg', lado: 32, escala: 1, aSangre: false },
]

// Solo en la etiqueta <svg>: un <rect width="512" height="512"> adentro no cuenta.
const MEDIDA_FUENTE = /(<svg\b[^>]*?\s)width="512" height="512"/

/** Una página de `lado`×`lado` con el SVG `svg` (public/`fuente`) centrado a `escala` del lado. */
export function pagina(svg, { lado, escala, aSangre, fuente }) {
  const medida = lado * escala
  const fondo = aSangre ? FONDO_ICONO : 'transparent'
  // Sin esta pareja el ícono saldría a su medida de origen y los PNG quedarían mal sin avisar.
  if (!MEDIDA_FUENTE.test(svg)) throw new Error(`public/${fuente} tiene que traer width="512" height="512" en su <svg>.`)
  const icono = svg.replace(MEDIDA_FUENTE, `$1width="${medida}" height="${medida}"`)
  return `<!doctype html><html><body style="margin:0;width:${lado}px;height:${lado}px;background:${fondo};`
    + `display:grid;place-items:center;overflow:hidden">${icono.replace('<svg ', '<svg style="display:block" ')}</body></html>`
}

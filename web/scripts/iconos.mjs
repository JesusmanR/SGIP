// La parte pura de scripts/generar-iconos.mjs: qué PNG salen del sello y la página que se fotografía para
// cada uno. Vive aparte para que src/servicios/instalable.prueba.js la pruebe sin abrir Chrome.

export const FONDO_SELLO = '#6C54DF' // --sello-fondo de src/estilos/tokens.css (la prueba los compara)

// - icono-192.png, icono-512.png y favicon.png: el sello tal cual, con las esquinas transparentes.
// - icono-maskable-512.png: fondo del sello a sangre y el sello al 80 % en el centro, para que el
//   recorte de Android (círculo, gota…) nunca corte las barras.
// - apple-touch-icon.png: opaco y a sangre (iOS pinta de negro la transparencia y redondea él mismo).
export const ICONOS = [
  { archivo: 'iconos/icono-192.png', lado: 192, escala: 1, aSangre: false },
  { archivo: 'iconos/icono-512.png', lado: 512, escala: 1, aSangre: false },
  { archivo: 'iconos/icono-maskable-512.png', lado: 512, escala: 0.8, aSangre: true },
  { archivo: 'iconos/apple-touch-icon.png', lado: 180, escala: 1, aSangre: true },
  { archivo: 'favicon.png', lado: 32, escala: 1, aSangre: false },
]

const MEDIDA_FUENTE = /width="512" height="512"/

/** Una página de `lado`×`lado` con el sello `svg` centrado a `escala` del lado. */
export function pagina(svg, { lado, escala, aSangre }) {
  const medida = lado * escala
  const fondo = aSangre ? FONDO_SELLO : 'transparent'
  // Sin esta pareja el sello saldría a su medida de origen y los PNG quedarían mal sin avisar.
  if (!MEDIDA_FUENTE.test(svg)) throw new Error('public/icono.svg tiene que traer width="512" height="512" en su <svg>.')
  const sello = svg.replace(MEDIDA_FUENTE, `width="${medida}" height="${medida}"`)
  return `<!doctype html><html><body style="margin:0;width:${lado}px;height:${lado}px;background:${fondo};`
    + `display:grid;place-items:center;overflow:hidden">${sello.replace('<svg ', '<svg style="display:block" ')}</body></html>`
}

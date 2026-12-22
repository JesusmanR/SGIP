// Genera los PNG de la web instalable a partir de public/icono.svg (el sello del menú), con el Chrome
// del sistema a través de Playwright. Los PNG se suben al repositorio; este script solo hace falta
// si cambia el sello. Desde web/:
//
//   node scripts/generar-iconos.mjs
//
// - icono-192.png, icono-512.png y favicon.png: el sello tal cual, con las esquinas transparentes.
// - icono-maskable-512.png: fondo del sello a sangre y el sello al 80 % en el centro, para que el
//   recorte de Android (círculo, gota…) nunca corte las barras.
// - apple-touch-icon.png: opaco y a sangre (iOS pinta de negro la transparencia y redondea él mismo).
import { readFileSync } from 'node:fs'
import { mkdir } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from '@playwright/test'

const FONDO_SELLO = '#6C54DF' // --sello-fondo de src/estilos/tokens.css
const publico = fileURLToPath(new URL('../public/', import.meta.url))
const svg = readFileSync(`${publico}icono.svg`, 'utf8')

const ICONOS = [
  { archivo: 'iconos/icono-192.png', lado: 192, escala: 1, aSangre: false },
  { archivo: 'iconos/icono-512.png', lado: 512, escala: 1, aSangre: false },
  { archivo: 'iconos/icono-maskable-512.png', lado: 512, escala: 0.8, aSangre: true },
  { archivo: 'iconos/apple-touch-icon.png', lado: 180, escala: 1, aSangre: true },
  { archivo: 'favicon.png', lado: 32, escala: 1, aSangre: false },
]

/** Una página de `lado`×`lado` con el sello centrado a `escala` del lado. */
function pagina({ lado, escala, aSangre }) {
  const medida = lado * escala
  const fondo = aSangre ? FONDO_SELLO : 'transparent'
  const sello = svg.replace(/width="512" height="512"/, `width="${medida}" height="${medida}"`)
  return `<!doctype html><html><body style="margin:0;width:${lado}px;height:${lado}px;background:${fondo};`
    + `display:grid;place-items:center;overflow:hidden">${sello.replace('<svg ', '<svg style="display:block" ')}</body></html>`
}

await mkdir(`${publico}iconos`, { recursive: true })
const navegador = await chromium.launch({ channel: 'chrome' })
try {
  for (const icono of ICONOS) {
    const p = await navegador.newPage({ viewport: { width: icono.lado, height: icono.lado }, deviceScaleFactor: 1 })
    await p.setContent(pagina(icono))
    await p.screenshot({ path: `${publico}${icono.archivo}`, omitBackground: !icono.aSangre })
    await p.close()
    console.log(`${icono.archivo} (${icono.lado}×${icono.lado})`)
  }
} finally {
  await navegador.close()
}

// Genera los PNG de la web instalable con el Chrome del sistema a través de Playwright: el ícono de la app
// sale de public/icono.svg y favicon.png de public/favicon.svg. Los PNG se suben al repositorio; este
// script solo hace falta si cambia el logo. Desde web/:
//
//   node scripts/generar-iconos.mjs
//
// Qué PNG salen, de qué SVG y cómo se arma cada página está en scripts/iconos.mjs (la parte que prueban los tests).
import { readFileSync } from 'node:fs'
import { mkdir } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from '@playwright/test'
import { ICONOS, pagina } from './iconos.mjs'

const publico = fileURLToPath(new URL('../public/', import.meta.url))
const fuentes = {}
const leer = (fuente) => (fuentes[fuente] ??= readFileSync(`${publico}${fuente}`, 'utf8'))

await mkdir(`${publico}iconos`, { recursive: true })
const navegador = await chromium.launch({ channel: 'chrome' })
try {
  for (const icono of ICONOS) {
    const p = await navegador.newPage({ viewport: { width: icono.lado, height: icono.lado }, deviceScaleFactor: 1 })
    await p.setContent(pagina(leer(icono.fuente), icono))
    await p.screenshot({ path: `${publico}${icono.archivo}`, omitBackground: !icono.aSangre })
    await p.close()
    console.log(`${icono.archivo} (${icono.lado}×${icono.lado}) ← ${icono.fuente}`)
  }
} finally {
  await navegador.close()
}

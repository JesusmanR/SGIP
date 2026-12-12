// Genera las láminas del video: un HTML por escena de tipo «lamina» y su captura PNG de 1280×720 con Chromium.
//
// Uso: node laminas.mjs --salida <carpeta> --datos <carpeta> [--raiz <árbol de SGIP>] [--solo <id>]
//   --raiz   de dónde se leen el código citado, los diagramas y tokens.css (por defecto, este repositorio;
//            en la Fase B, la carpeta descomprimida del zip entregado).
//   --datos  carpeta con carpeta.txt (lo que hay en la carpeta descomprimida) y consola.txt (la salida real de
//            INICIAR-SGIP), que usa la lámina «encender».
// Playwright se toma de <raiz>/web/node_modules o de la variable SGIP_NODE_MODULES (no se instala nada).
import { createRequire } from 'node:module'
import { readFileSync, writeFileSync, mkdirSync, readdirSync, existsSync } from 'node:fs'
import { join, dirname, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { resaltar } from './resaltar.mjs'

const AQUI = dirname(fileURLToPath(import.meta.url))
const args = Object.fromEntries(process.argv.slice(2).reduce((acc, v, i, a) => (v.startsWith('--') ? [...acc, [v.slice(2), a[i + 1]]] : acc), []))
const RAIZ = resolve(args.raiz ?? join(AQUI, '..', '..', '..'))
const SALIDA = resolve(args.salida ?? fail('Falta --salida'))
const DATOS = resolve(args.datos ?? fail('Falta --datos'))
const MODULOS = process.env.SGIP_NODE_MODULES ?? join(RAIZ, 'web', 'node_modules')
function fail(m) { console.error(m); process.exit(2) }

const guion = JSON.parse(readFileSync(join(AQUI, 'escenas.json'), 'utf8'))
const url = (p) => pathToFileURL(p).href
const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')

// --- Código citado: se copia tal cual del archivo, por rangos de líneas, y cada rango se comprueba ---
function trozosDe(bloque) {
  if (bloque.lenguaje === 'lista') {
    const carpeta = join(RAIZ, bloque.archivo)
    const patron = new RegExp('^' + bloque.listar.replace('.', '\\.').replace('*', '.*') + '$')
    const nombres = readdirSync(carpeta).filter((n) => patron.test(n))
      .sort((a, b) => Number(a.match(/\d+/)) - Number(b.match(/\d+/)))
    const vistos = nombres.slice(-bloque.ultimos)
    const filas = [{ n: '', html: `<span class="t-comentario">${nombres.length} migraciones en esta carpeta; las últimas:</span>` }]
    vistos.forEach((n) => filas.push({ n: '', html: esc(n) }))
    return filas
  }
  const lineas = readFileSync(join(RAIZ, bloque.archivo), 'utf8').split(/\r?\n/)
  const piezas = bloque.trozos.map((t) => {
    if (!lineas[t.desde - 1]?.includes(t.verifica)) {
      fail(`${bloque.archivo}:${t.desde} ya no empieza con «${t.verifica}»: actualiza el rango en escenas.json`)
    }
    return { desde: t.desde, texto: lineas.slice(t.desde - 1, t.hasta) }
  })
  // Se quita la sangría común para aprovechar el ancho de la lámina.
  const sangria = Math.min(...piezas.flatMap((p) => p.texto.filter((l) => l.trim()).map((l) => l.match(/^ */)[0].length)))
  const filas = []
  piezas.forEach((p, k) => {
    if (k > 0) filas.push({ elision: '' })
    const html = resaltar(p.texto.map((l) => l.slice(sangria)).join('\n'), bloque.lenguaje).split('\n')
    html.forEach((h, j) => filas.push({ n: p.desde + j, html: h }))
  })
  return filas
}

function bloqueDeCodigo(bloque) {
  const filas = trozosDe(bloque).map((f) => (f.elision !== undefined
    ? `<div class="fila elision"><span class="n">⋮</span><span class="c">${esc(f.elision)}</span></div>`
    : `<div class="fila"><span class="n">${f.n}</span><span class="c">${f.html || ' '}</span></div>`)).join('')
  return `<section class="codigo"><header>${esc(bloque.archivo)}</header><div class="cuerpo">${filas}</div></section>`
}

// --- Plantillas ---
const sello = `<span class="sello"><i></i><i></i><i></i></span>`
const marca = `<div class="marca">${sello}SGIP</div>`
const ceja = (e) => `<div class="ceja">${e.parte === 2 ? 'Parte 2 · El código' : 'Parte 1 · Cómo funciona'}</div>`
const cabeza = (e, titulo) => `<div class="cabeza"><div>${ceja(e)}<h1>${esc(titulo)}</h1></div>${marca}</div>`

const PLANTILLAS = {
  portada: () => `<main class="oscura portada">
      <div class="marca grande">${sello}SGIP</div>
      <h1>Sistema de Gestión de Inventario de Productos</h1>
      <p class="sub">Video explicativo · cómo funciona y cómo está hecho</p>
      <div class="pie-portada">
        <p>Proyecto final · Tecnología en Análisis y Desarrollo de Software</p>
        <p>SENA · Centro Industrial de Mantenimiento Integral · Ficha 3234206</p>
      </div></main>`,
  cierre: () => `<main class="oscura portada">
      <div class="marca grande">${sello}SGIP</div>
      <h1>Gracias</h1>
      <p class="sub">Funciona de punta a punta · el código se puede leer, comprobar y mantener</p>
      <div class="pie-portada">
        <p>Para empezar: LEEME-INSTRUCTOR.md · Documentación: docs/README.md</p>
        <p>SENA · Ficha 3234206</p>
      </div></main>`,
  texto: (e, v) => `<main>${cabeza(e, v.encabezado)}
      <ul class="puntos">${v.puntos.map((p) => `<li>${esc(p)}</li>`).join('')}</ul></main>`,
  diagrama: (e, v) => `<main>${cabeza(e, v.encabezado)}
      <div class="dos"><figure><img src="${url(join(RAIZ, v.imagen))}"><figcaption>${esc(v.pie)}</figcaption></figure>
      <dl>${v.puntos.map(([t, d]) => `<dt>${esc(t)}</dt><dd>${esc(d)}</dd>`).join('')}</dl></div></main>`,
  codigo: (e, v) => `<main class="${v.compacto ? 'compacto' : ''}">${cabeza(e, v.encabezado)}
      <div class="pila">${v.bloques.map(bloqueDeCodigo).join('')}</div></main>`,
  tarjetas: (e, v) => `<main>${cabeza(e, v.encabezado)}
      <div class="tarjetas n${v.tarjetas.length}">${v.tarjetas.map(([c, r, d]) => `<div class="tarjeta"><div class="cifra">${esc(c)}</div><div class="rotulo">${esc(r)}</div><div class="detalle">${esc(d)}</div></div>`).join('')}</div>
      <p class="pie">${esc(v.pie)}</p></main>`,
  encender: (e) => {
    const carpeta = readFileSync(join(DATOS, 'carpeta.txt'), 'utf8').trim().split(/\r?\n/)
    const consola = readFileSync(join(DATOS, 'consola.txt'), 'utf8').replace(/\s+$/, '')
    return `<main>${cabeza(e, 'Cómo se enciende')}
      <div class="dos encender"><section class="carpeta"><header>La carpeta descomprimida</header><ul>${carpeta.map((n) => {
        const dir = n.endsWith('/') || n.endsWith('\\')
        const clase = /INICIAR-SGIP/.test(n) ? 'clave' : /DETENER-SGIP/.test(n) ? 'apagar' : ''
        return `<li class="${clase}"><span class="ico">${dir ? '▸' : '·'}</span>${esc(n.replace(/[\\/]$/, ''))}${clase === 'clave' ? '<em>doble clic</em>' : ''}</li>`
      }).join('')}</ul></section>
      <section class="consola"><header>La ventana de INICIAR-SGIP</header><pre>${esc(consola)}</pre></section></div></main>`
  },
}

// Fuentes del propio proyecto (@fontsource) y colores de tokens.css: la lámina se ve como la aplicación.
const fuente = (familia, archivo, peso) => `@font-face{font-family:"${familia}";font-weight:${peso};src:url("${url(join(MODULOS, '@fontsource', archivo.split('-latin')[0], 'files', archivo))}") format("woff2")}`
const FUENTES = [400, 500, 600, 700].map((p) => fuente('DM Sans', `dm-sans-latin-${p}-normal.woff2`, p)).join('')
  + [600, 700, 800].map((p) => fuente('Manrope', `manrope-latin-${p}-normal.woff2`, p)).join('')
const pagina = (cuerpo) => `<!doctype html><html lang="es"><head><meta charset="utf-8">
  <link rel="stylesheet" href="${url(join(RAIZ, 'web', 'src', 'estilos', 'tokens.css'))}">
  <link rel="stylesheet" href="${url(join(AQUI, 'laminas', 'lamina.css'))}">
  <style>${FUENTES}</style></head><body>${cuerpo}</body></html>`

// --- Captura ---
const require = createRequire(join(MODULOS, 'noop.js'))
const { chromium } = require('playwright')
mkdirSync(SALIDA, { recursive: true })
const navegador = await chromium.launch()
const pestana = await navegador.newPage({ viewport: { width: 1280, height: 720 }, deviceScaleFactor: 1 })
let hechas = 0
for (const e of guion.escenas) {
  if (e.visual.tipo !== 'lamina' || (args.solo && args.solo !== e.id)) continue
  const html = join(SALIDA, `${e.id}.html`)
  writeFileSync(html, pagina(PLANTILLAS[e.visual.plantilla](e, e.visual)))
  await pestana.goto(url(html))
  await pestana.evaluate(() => document.fonts.ready)
  // Ajuste automático: el código y la consola bajan de letra hasta caber sin cortar nada.
  const aviso = await pestana.evaluate(() => {
    const cajas = [...document.querySelectorAll('.pila, .consola pre, .carpeta ul')]
    for (const caja of cajas) {
      let t = parseFloat(getComputedStyle(caja).fontSize)
      while (caja.scrollHeight > caja.clientHeight + 1 && t > 11) { t -= 0.5; caja.style.fontSize = t + 'px' }
      if (caja.scrollHeight > caja.clientHeight + 1) return `no cabe (${caja.className})`
    }
    const main = document.querySelector('main')
    return main.scrollHeight > 720 ? 'la lámina pasa de 720 px' : ''
  })
  if (aviso) fail(`${e.id}: ${aviso}`)
  await pestana.screenshot({ path: join(SALIDA, `${e.id}.png`) })
  hechas++
}
await navegador.close()
console.log(`Láminas: ${hechas} en ${SALIDA}`)

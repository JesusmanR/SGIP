// Fase B: graba en vivo las escenas de la parte 1 con Playwright (Chromium, recordVideo) contra SGIP encendido
// con INICIAR-SGIP.cmd. El ritmo sale de <trabajo>/tiempos.json (node armar.mjs medir): cada acción ocurre cuando
// empieza la frase que la narra, y la escena dura lo que su voz.
//
// Uso: node grabar.mjs --trabajo <carpeta> --leeme <carpeta del zip>/LEEME-INSTRUCTOR.md
//                      [--url http://127.0.0.1:5173] [--solo <toma>]
// Sale: <trabajo>/grabaciones/<toma>.webm y <toma>.json ({ inicios: { <escena>: segundo } }), que usa armar.mjs.
// Las cuentas y el PIN se leen del LEEME del paquete; en pantalla las claves salen como puntos y nadie las lee.
import { createRequire } from 'node:module'
import { readFileSync, writeFileSync, mkdirSync, renameSync, existsSync, rmSync } from 'node:fs'
import { join, dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const AQUI = dirname(fileURLToPath(import.meta.url))
const args = Object.fromEntries(process.argv.slice(2).reduce((acc, v, i, a) => (v.startsWith('--') ? [...acc, [v.slice(2), a[i + 1]]] : acc), []))
const TRABAJO = resolve(args.trabajo ?? fail('Falta --trabajo'))
const URL_WEB = args.url ?? 'http://127.0.0.1:5173'
const MODULOS = process.env.SGIP_NODE_MODULES ?? join(AQUI, '..', '..', '..', 'web', 'node_modules')
const SALIDA = join(TRABAJO, 'grabaciones')
function fail(m) { console.error(m); process.exit(2) }

const tiempos = JSON.parse(readFileSync(join(TRABAJO, 'tiempos.json'), 'utf8'))
const t = (id) => tiempos.find((x) => x.id === id) ?? fail(`tiempos.json no trae ${id}`)

// Cuentas del paquete: la tabla «Rol | Correo | Clave» y la línea del PIN de LEEME-INSTRUCTOR.md.
const leeme = readFileSync(resolve(args.leeme ?? fail('Falta --leeme')), 'utf8')
const cuenta = (rol) => {
  const fila = leeme.split('\n').find((l) => l.startsWith('|') && l.toLowerCase().includes(rol))
  const celdas = fila?.match(/`([^`]+)`/g)?.map((c) => c.slice(1, -1))
  return celdas?.length >= 2 ? celdas.slice(0, 2) : fail(`LEEME: no encuentro la cuenta de «${rol}»`)
}
const CUENTAS = { admin: cuenta('administrador de la tienda'), vendedor: cuenta('vendedor'), plataforma: cuenta('plataforma') }
const PIN = leeme.match(/PIN del administrador\*\*: `(\d+)`/)?.[1] ?? fail('LEEME: no encuentro el PIN')

const require = createRequire(join(MODULOS, 'noop.js'))
const { chromium } = require('playwright')
mkdirSync(SALIDA, { recursive: true })
const fallos = []

// Un puntero visible: Playwright no graba el del sistema. Sigue al ratón y marca cada clic.
const PUNTERO = () => {
  addEventListener('DOMContentLoaded', () => {
    const p = document.createElement('div')
    p.style.cssText = 'position:fixed;left:-40px;top:-40px;width:22px;height:22px;margin:-11px 0 0 -11px;border-radius:50%;' +
      'background:rgba(108,84,223,.35);border:2px solid #6C54DF;z-index:2147483647;pointer-events:none;transition:transform .12s'
    document.body.appendChild(p)
    addEventListener('mousemove', (e) => { p.style.left = e.clientX + 'px'; p.style.top = e.clientY + 'px' }, true)
    addEventListener('mousedown', () => { p.style.transform = 'scale(.7)' }, true)
    addEventListener('mouseup', () => { p.style.transform = 'scale(1)' }, true)
  })
}

/** Una toma: un contexto con video; `preparar` va antes (se recorta), `escenas` marca el inicio de cada escena. */
async function toma(nombre, preparar, guion) {
  if (args.solo && args.solo !== nombre) return
  const navegador = await chromium.launch()
  const contexto = await navegador.newContext({
    viewport: { width: 1280, height: 720 }, deviceScaleFactor: 1, locale: 'es-CO', acceptDownloads: true,
    // El back guarda el navegador en una columna de 120 caracteres: se manda uno corto.
    userAgent: 'Mozilla/5.0 Chrome/139.0 SGIP-video',
    recordVideo: { dir: SALIDA, size: { width: 1280, height: 720 } },
  })
  await contexto.addInitScript(PUNTERO)
  const page = await contexto.newPage()
  const cero = Date.now()   // el video empieza con la página
  page.setDefaultTimeout(15000)
  const inicios = {}
  const h = ayudas(page)
  try {
    await preparar(h)
    for (const [escena, pasos] of guion) {
      const tt = t(escena)
      const inicio = Date.now()
      inicios[escena] = (inicio - cero) / 1000
      for (let k = 0; k < tt.frases.length; k++) {
        await h.hasta(inicio + tt.frases[k].inicio * 1000)
        if (pasos[k]) await pasos[k](h).catch((e) => fallos.push(`${nombre}/${escena}/frase ${k + 1}: ${e.message.split('\n')[0]}`))
      }
      await h.hasta(inicio + tt.voz * 1000)
    }
  } catch (e) {
    fallos.push(`${nombre}: ${e.message.split('\n')[0]}`)
    await page.screenshot({ path: join(SALIDA, `${nombre}-error.png`) }).catch(() => {})
  }
  const video = page.video()
  await contexto.close()
  await navegador.close()
  const destino = join(SALIDA, `${nombre}.webm`)
  if (existsSync(destino)) rmSync(destino)
  renameSync(await video.path(), destino)
  writeFileSync(join(SALIDA, `${nombre}.json`), JSON.stringify({ inicios }, null, 2))
  console.log(`toma ${nombre}: ${Object.keys(inicios).join(', ')}`)
}

function ayudas(page) {
  const h = {
    page,
    espera: (ms) => page.waitForTimeout(ms),
    hasta: async (instante) => { const r = instante - Date.now(); if (r > 0) await page.waitForTimeout(r) },
    ir: async (ruta) => { await page.goto(`${URL_WEB}${ruta}`); await page.waitForLoadState('networkidle'); await page.waitForTimeout(300) },
    /** Mueve el puntero hasta el elemento a ritmo humano y hace clic. */
    clic: async (loc) => {
      await loc.scrollIntoViewIfNeeded()
      const caja = await loc.boundingBox()
      if (caja) await page.mouse.move(caja.x + caja.width / 2, caja.y + caja.height / 2, { steps: 18 })
      await page.waitForTimeout(180)
      await loc.click()
    },
    /** Escribe letra por letra, como una persona. */
    escribir: async (loc, texto, ms = 55) => { await h.clic(loc); await loc.fill(''); await loc.pressSequentially(texto, { delay: ms }) },
    boton: (nombre, exacto = true) => page.getByRole('button', { name: nombre, exact: exacto }),
    campo: (nombre, exacto = true) => page.getByLabel(nombre, { exact: exacto }),
    entrar: async (rol, { lento = false } = {}) => {
      const [correo, clave] = CUENTAS[rol]
      if (!page.url().includes('/acceso')) await h.ir('/acceso')
      if (lento) {
        await h.escribir(h.campo('Correo'), correo)
        await h.escribir(h.campo('Contraseña'), clave, 70)
      } else {
        await h.campo('Correo').fill(correo)
        await h.campo('Contraseña').fill(clave)
      }
      await h.clic(h.boton('Iniciar sesión'))
      await page.waitForURL((u) => !u.pathname.startsWith('/acceso'))
      await page.waitForLoadState('networkidle')
    },
    salir: async () => { await h.clic(h.boton('Salir')); await page.waitForURL((u) => u.pathname.startsWith('/acceso')) },
    turnoAbierto: async () => {
      await h.ir('/caja')
      if (await h.campo('Base de efectivo').count()) {
        await h.campo('Base de efectivo').fill('0')
        await h.boton('Abrir turno').click()
        await page.waitForLoadState('networkidle')
      }
    },
    /** Comprueba que la pantalla muestra un texto que la narración da por hecho (si no, el guion miente). */
    exige: async (texto) => {
      if (!(await page.getByText(texto).first().isVisible().catch(() => false))) throw new Error(`no se ve «${texto}»: ajusta la narración`)
    },
  }
  return h
}

// Imágenes de demostración para el catálogo: dibujos simples (no fotos de nadie), hechos aquí mismo como PNG.
const DIBUJOS = {
  celular: (c) => `<rect x="190" y="70" width="220" height="460" rx="34" fill="${c}"/><rect x="206" y="110" width="188" height="360" rx="8" fill="#E9E8ED"/><circle cx="300" cy="498" r="14" fill="#E9E8ED"/>`,
  monitor: (c) => `<rect x="70" y="110" width="460" height="290" rx="16" fill="${c}"/><rect x="88" y="128" width="424" height="240" rx="6" fill="#E9E8ED"/><rect x="280" y="400" width="40" height="70" fill="${c}"/><rect x="200" y="466" width="200" height="22" rx="10" fill="${c}"/>`,
  portatil: (c) => `<rect x="120" y="140" width="360" height="240" rx="14" fill="${c}"/><rect x="136" y="156" width="328" height="206" rx="6" fill="#E9E8ED"/><path d="M70 392 H530 L500 440 H100 Z" fill="${c}"/>`,
  torre: (c) => `<rect x="200" y="80" width="200" height="440" rx="18" fill="${c}"/><circle cx="300" cy="150" r="20" fill="#E9E8ED"/><rect x="230" y="220" width="140" height="10" rx="5" fill="#E9E8ED"/><rect x="230" y="250" width="140" height="10" rx="5" fill="#E9E8ED"/>`,
}
const PRODUCTOS_CON_IMAGEN = [
  [/Celular económico/, 'celular', '#4A4270'], [/Celular gama media/, 'celular', '#6C54DF'],
  [/Monitor de 27/, 'monitor', '#2B2250'], [/Portátil/, 'portatil', '#625C74'], [/Servidor de torre/, 'torre', '#4A4270'],
]
async function dibujos(navegador) {
  const p = await navegador.newPage({ viewport: { width: 600, height: 600 } })
  const archivos = []
  for (const [, forma, color] of PRODUCTOS_CON_IMAGEN) {
    const archivo = join(SALIDA, `demo-${forma}-${color.slice(1)}.png`)
    await p.setContent(`<body style="margin:0;background:#F7F7F9"><svg width="600" height="600">${DIBUJOS[forma](color)}</svg></body>`)
    await p.screenshot({ path: archivo })
    archivos.push(archivo)
  }
  await p.close()
  return archivos
}

// Estado compartido entre tomas (el consecutivo de la venta para la devolución, el número de la cotización).
// Se guarda en disco para que también sirva entre ejecuciones con --solo.
const ARCHIVO_ESTADO = join(SALIDA, 'estado.json')
const estado = existsSync(ARCHIVO_ESTADO) ? JSON.parse(readFileSync(ARCHIVO_ESTADO, 'utf8')) : {}
process.on('exit', () => writeFileSync(ARCHIVO_ESTADO, JSON.stringify(estado)))

// --- Las tomas, en el orden del guion ---
await toma('ingreso', async (h) => { await h.ir('/acceso') }, [
  ['05-ingreso', [
    async (h) => { await h.escribir(h.campo('Correo'), CUENTAS.plataforma[0]); await h.escribir(h.campo('Contraseña'), CUENTAS.plataforma[1], 70) },
    async (h) => { await h.clic(h.boton('Iniciar sesión')); await h.page.waitForURL((u) => !u.pathname.startsWith('/acceso')) },
    async (h) => { if (!h.page.url().includes('/plataforma/empresas')) await h.ir('/plataforma/empresas') },
    async (h) => { await h.salir(); await h.entrar('admin') },
    async (h) => { await h.salir(); await h.entrar('vendedor'); await h.turnoAbierto() },
  ]],
])

await toma('catalogo', async (h) => {
  await h.entrar('admin'); await h.ir('/catalogo')
  // Antes de la escena (se recorta): cada producto de la muestra recibe su imagen, si aún no tiene.
  const archivos = await dibujos(h.page.context().browser())
  for (let i = 0; i < PRODUCTOS_CON_IMAGEN.length; i++) {
    const fila = h.page.getByRole('row', { name: PRODUCTOS_CON_IMAGEN[i][0] }).first()
    if (!(await fila.count()) || !(await fila.getByRole('button', { name: 'Añadir imágenes' }).count())) continue
    await fila.getByRole('button', { name: 'Añadir imágenes' }).click()
    await h.page.locator('[role=dialog] input[type=file]').setInputFiles(archivos[i])
    await h.page.getByRole('dialog').getByText('Principal').first().waitFor()
    await h.boton('Cerrar').click()
  }
  await h.ir('/catalogo')
}, [
  ['06-catalogo', [
    async (h) => { await h.espera(1500); await h.page.mouse.move(640, 420, { steps: 20 }) },
    async (h) => { await h.clic(h.page.getByRole('row', { name: /Celular gama media/ }).first().getByRole('button', { name: /^Ver imágenes/ })) },
    async (h) => {
      await h.clic(h.boton('Cerrar'))
      await h.clic(h.boton('Nuevo producto'))
      await h.escribir(h.campo('Costo'), '100000')
      await h.escribir(h.campo('% de ganancia de contado', false), '30')
    },
  ]],
])

await toma('caja', async (h) => {
  await h.entrar('vendedor'); await h.turnoAbierto()
  await h.boton('Nueva venta').click({ timeout: 1000 }).catch(() => {})
}, [
  ['08-caja', [
    async (h) => {
      await h.escribir(h.campo('Buscar producto o escanear código'), 'monitor')
      await h.clic(h.boton('Buscar'))
      await h.clic(h.page.getByRole('button', { name: /^Agregar .*Monitor/ }).first())
    },
    async (h) => {
      await h.page.getByLabel('Tipo de descuento de toda la compra').selectOption('$')
      await h.escribir(h.campo('Descuento de toda la compra'), '50000')
      await h.espera(600)
      await h.exige('$ 1.368.500')
    },
    async (h) => {
      await h.page.getByLabel('Medio de pago').selectOption({ label: 'Efectivo' })
      await h.escribir(h.campo('Monto'), '1368500', 35)
      await h.escribir(h.campo('Recibido'), '1400000', 35)
      await h.clic(h.boton('Agregar pago'))
    },
    async (h) => {
      await h.clic(h.boton('Cobrar'))
      await h.page.getByLabel('Administrador', { exact: true }).selectOption({ index: 1 }).catch(() => {})
      await h.escribir(h.campo('PIN'), PIN, 120)
    },
  ]],
  ['09-recibo', [
    async (h) => {
      await h.clic(h.boton('Autorizar y cobrar'))
      await h.page.getByText('Venta registrada').waitFor()
      estado.venta = (await h.page.getByText(/V-\d{8}/).first().innerText()).match(/V-\d{8}/)[0]
    },
    async (h) => { await h.exige('$ 218.500'); await h.page.mouse.move(420, 600, { steps: 25 }) },
    async (h) => { await h.exige('$ 31.500'); await h.page.mouse.move(450, 250, { steps: 25 }) },
  ]],
])

await toma('cotizacion', async (h) => {
  await h.entrar('vendedor'); await h.turnoAbierto()
  await h.boton('Nueva venta').click({ timeout: 1000 }).catch(() => {})
  // La cotización se crea antes de la escena (se recorta): en pantalla se ve ya guardada.
  await h.ir('/cotizaciones/nueva')
  await h.page.getByLabel('Buscar producto o escanear código').fill('celular')
  await h.boton('Buscar').click(); await h.espera(800)
  await h.page.getByRole('button', { name: /^Agregar .*Celular/ }).first().click(); await h.espera(500)
  await h.boton('Guardar cotización').click()
  await h.page.getByText(/COT-\d{8}/).first().waitFor()
  estado.cotizacion = (await h.page.getByText(/COT-\d{8}/).first().innerText()).match(/COT-(\d{8})/)[1]
}, [
  ['10-cotizacion', [
    async (h) => { await h.page.mouse.move(900, 140, { steps: 25 }) },
    async (h) => {
      await h.ir('/caja')
      await h.clic(h.boton('Cargar cotización'))
      await h.escribir(h.campo('Número de la cotización'), String(Number(estado.cotizacion)))
      await h.clic(h.boton('Cargar'))
    },
    async (h) => { await h.page.mouse.move(1180, 600, { steps: 25 }) },
  ]],
])

await toma('devolucion', async (h) => { await h.entrar('vendedor'); await h.turnoAbierto(); await h.ir('/caja/devoluciones') }, [
  ['11-devolucion', [
    async (h) => {
      await h.escribir(h.campo('Consecutivo de la venta'), estado.venta ?? 'V-00000001')
      await h.clic(h.boton('Buscar venta'))
      await h.escribir(h.page.getByLabel(/^Cantidad a devolver de /).first(), '1')
      await h.escribir(h.campo('Motivo de la devolución'), 'El cliente se arrepintió', 40)
    },
    async (h) => {
      const efectivo = h.campo('Efectivo')
      await h.escribir(efectivo, '1368500', 35)
    },
  ]],
])

await toma('informes', async (h) => { await h.entrar('admin'); await h.ir('/informes') }, [
  ['12-informes', [
    async (h) => { await h.clic(h.page.getByRole('tab', { name: 'Inventario valorizado' })) },
    async (h) => {
      await h.clic(h.page.getByRole('tab', { name: 'Ventas netas' }))
      await h.espera(800)
      await h.clic(h.boton('Descargar en Excel'))
    },
  ]],
])

await toma('mi-empresa', async (h) => { await h.entrar('admin'); await h.ir('/empresa') }, [
  ['13-mi-empresa', [
    async (h) => { await h.page.mouse.move(960, 300, { steps: 25 }) },
    async (h) => { await h.page.mouse.move(430, 330, { steps: 25 }) },
  ]],
])

if (fallos.length) {
  console.log(`\n${fallos.length} pasos fallaron (la toma sigue; revisa los fotogramas):\n- ${fallos.join('\n- ')}`)
  process.exitCode = 1
} else console.log('\nTodas las tomas, sin fallos.')

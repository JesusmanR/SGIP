// Utilidades de las capturas del manual. Requiere la muestra en marcha (muestra/lib/muestra.sh arrancar)
// y usa el Chromium que Playwright ya tiene instalado; no descarga nada.
import { createRequire } from 'node:module'
import { readFileSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const aqui = path.dirname(fileURLToPath(import.meta.url))
export const RAIZ = path.resolve(aqui, '../../..')
const requerir = createRequire(path.join(RAIZ, 'web', 'package.json'))
export const { chromium } = requerir('playwright-core')

export const IMG = path.join(RAIZ, 'docs/manual-de-usuario/img')
export const PANTALLAS = path.join(RAIZ, 'docs/mockups/pantallas-actuales')

export const CUENTAS = {
  admin: ['admin@muestra.com', 'Admin-Muestra-26'],
  vendedor: ['vendedor@muestra.com', 'Vende-Muestra-26'],
  plataforma: ['plataforma@muestra.com', 'Plata-Muestra-26'],
}
export const PIN = '4829'

export function urlWeb() {
  const estado = readFileSync(path.join(RAIZ, '.muestra-datos/estado'), 'utf8')
  return `http://127.0.0.1:${/WEB_PUERTO=(\d+)/.exec(estado)[1]}`
}

export async function abrir(navegador, rol, movil = false) {
  const contexto = await navegador.newContext({
    viewport: movil ? { width: 390, height: 844 } : { width: 1366, height: 768 },
    deviceScaleFactor: 1,
    locale: 'es-CO',
    // El backend guarda el User-Agent en una columna de 120 caracteres: uno más largo rompe el inicio de sesión.
    userAgent: 'Mozilla/5.0 Chrome/139.0 SGIP-capturas',
    isMobile: movil,
    hasTouch: movil,
  })
  const page = await contexto.newPage()
  page.setDefaultTimeout(15000)
  if (rol) await entrar(page, rol)
  return { contexto, page }
}

export async function entrar(page, rol) {
  const [correo, clave] = CUENTAS[rol]
  await page.goto(`${urlWeb()}/acceso`)
  await page.getByLabel('Correo').fill(correo)
  await page.getByLabel('Contraseña', { exact: true }).fill(clave)
  await page.getByRole('button', { name: 'Iniciar sesión' }).click()
  await page.waitForURL((u) => !u.pathname.startsWith('/acceso'))
  await page.waitForLoadState('networkidle')
}

export async function ir(page, ruta) {
  await page.goto(`${urlWeb()}${ruta}`)
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(300)
}

/**
 * Guarda una captura. nombre va a img/; si se da `pantalla`, además queda en
 * mockups/pantallas-actuales/ (con el sufijo -movil en celular).
 */
export async function foto(page, nombre, { pantalla, movil = false, completa = false } = {}) {
  const sufijo = movil ? '-movil' : ''
  await page.screenshot({ path: path.join(IMG, `${nombre}.png`), fullPage: completa })
  if (pantalla) await page.screenshot({ path: path.join(PANTALLAS, `${pantalla}${sufijo}.png`), fullPage: completa })
  console.log('captura', nombre)
}

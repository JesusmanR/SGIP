import { readFileSync } from 'node:fs'
import { chromium } from '@playwright/test'
import { CUENTAS } from './cuentas.js'
import { ponerCookieDeSesion, sesionSinToken } from './sesion-navegador.js'

/** El estado de la muestra de ESTE repositorio (el que contiene la suite), o null si no está arrancada. */
const ESTADO_MUESTRA = new URL('../../../.muestra-datos/estado', import.meta.url)

function puertoDeLaMuestraPropia() {
  try {
    return readFileSync(ESTADO_MUESTRA, 'utf8').match(/^WEB_PUERTO=(\d+)/m)?.[1] ?? null
  } catch {
    return null
  }
}

/**
 * La suite crea usuarios, empresas y ventas que no se pueden borrar: solo corre contra la muestra de
 * este mismo worktree, salvo que quien la lanza lo confirme con SGIP_E2E_CONFIRMO=si.
 */
function exigirLaMuestraPropia(base) {
  if (process.env.SGIP_E2E_CONFIRMO === 'si') return
  const url = new URL(base)
  const local = ['127.0.0.1', 'localhost'].includes(url.hostname)
  const puerto = puertoDeLaMuestraPropia()
  if (!local || !puerto || url.port !== puerto) {
    throw new Error(`${base} no es la muestra de este worktree (${puerto ? `su web está en el puerto ${puerto}` : 'no está arrancada'}). `
      + 'La suite deja datos que no se pueden borrar: arranca la muestra de esta carpeta (muestra/lib/muestra.sh arrancar) '
      + 'o, si de verdad quieres usar otra, repite con SGIP_E2E_CONFIRMO=si.')
  }
}

/**
 * Antes de la primera prueba: comprueba que la dirección es la de una web de
 * SGIP con su backend detrás y calienta las pantallas. Vite transforma cada
 * pantalla perezosa la primera vez que alguien la pide; sin este paso, la
 * primera prueba que llega a cada una se lleva ese costo y puede pasar de plazo.
 */
export default async function prepararGlobal(config) {
  const base = config.projects[0]?.use?.baseURL
  if (!base) {
    throw new Error('Falta SGIP_E2E_URL (la web de la muestra, p. ej. http://127.0.0.1:5173). '
      + 'Esta suite no tiene dirección por omisión para no escribir datos donde no debe.')
  }
  exigirLaMuestraPropia(base)
  const sinSesion = await fetch(new URL('/api/v1/productos', base)).catch(() => null)
  if (sinSesion?.status !== 401) {
    throw new Error(`${base} no responde como SGIP (se esperaba 401 en /api/v1/productos y llegó `
      + `${sinSesion?.status ?? 'nada'}). ¿Está arrancada la muestra?`)
  }

  const respuesta = await fetch(new URL('/api/v1/auth/login', base), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ correo: CUENTAS.administrador.correo, clave: CUENTAS.administrador.clave }),
  })
  if (!respuesta.ok) throw new Error(`El administrador de la muestra no pudo entrar (${respuesta.status}).`)
  const sesion = await respuesta.json()

  const navegador = await chromium.launch()
  try {
    const contexto = await navegador.newContext({ baseURL: base })
    await ponerCookieDeSesion(contexto, base, sesion.token)
    const pagina = await contexto.newPage()
    await pagina.goto('/acceso')
    await pagina.evaluate((s) => sessionStorage.setItem('sgip.sesion', s), sesionSinToken(sesion))
    for (const ruta of ['/panel', '/caja', '/caja/domicilios', '/caja/devoluciones', '/caja/encargos',
      '/caja/turnos', '/cotizaciones', '/informes', '/catalogo', '/clientes', '/proveedores', '/compras',
      '/inventario', '/precios', '/impuestos', '/usuarios', '/empresa', '/caja/medios-pago']) {
      await pagina.goto(ruta)
      await pagina.locator('main h1').first().waitFor({ timeout: 60_000 }).catch(() => {})
    }
  } finally {
    await navegador.close()
  }
}

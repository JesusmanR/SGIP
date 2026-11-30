import { chromium } from '@playwright/test'
import { CUENTAS } from './cuentas.js'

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
    const pagina = await navegador.newPage({ baseURL: base })
    await pagina.goto('/acceso')
    await pagina.evaluate((s) => sessionStorage.setItem('sgip.sesion', s), JSON.stringify(sesion))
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

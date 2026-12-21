import AxeBuilder from '@axe-core/playwright'
import { test, expect } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'
import { abrirTurno, escanear } from './soporte/caja.js'
import { abrirMenu, cabeAlAncho, sinDesbordeHorizontal } from './soporte/pantalla.js'

/**
 * Grupo 8 · Accesibilidad básica. axe-core (WCAG 2.1 A y AA) en cada pantalla
 * principal, y la caja, el catálogo y el acceso a 200 % de zoom: una ventana de
 * 683×384 CSS px es lo que ve quien usa 200 % en un monitor de 1366×768.
 */

const ETIQUETAS_WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']

/** Las violaciones serias o críticas, resumidas para que el mensaje del fallo se lea. */
async function violaciones(page) {
  const { violations } = await new AxeBuilder({ page }).withTags(ETIQUETAS_WCAG).analyze()
  return violations
    .filter((v) => v.impact === 'serious' || v.impact === 'critical')
    .map((v) => `${v.id} (${v.impact}): ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(' | ')}`)
}

const PANTALLAS = [
  { rol: 'administrador', rutas: ['/panel', '/catalogo', '/inventario', '/informes', '/compras', '/proveedores', '/precios', '/impuestos', '/usuarios', '/empresa', '/clientes', '/cotizaciones'] },
  { rol: 'vendedor', rutas: ['/caja/devoluciones', '/caja/domicilios'] },
  { rol: 'plataforma', rutas: ['/plataforma/empresas', '/plataforma/tributario'] },
]

test('el acceso no tiene violaciones serias de axe', async ({ page }) => {
  await page.goto('/acceso')
  await expect(page.getByRole('heading', { name: 'Inicia sesión en tu cuenta' })).toBeVisible()
  expect(await violaciones(page)).toEqual([])
})

for (const { rol, rutas } of PANTALLAS) {
  for (const ruta of rutas) {
    test(`axe sin violaciones serias en ${ruta} (${rol})`, async ({ page, entrar, request }) => {
      await entrar(page, await Api.entrar(request, CUENTAS[rol].correo, CUENTAS[rol].clave), ruta)
      await expect(page.locator('main h1').first()).toBeVisible()
      await page.waitForLoadState('networkidle')
      expect(await violaciones(page)).toEqual([])
      // Ni a 1366 ni a 390 de ancho la página se sale por la derecha.
      await sinDesbordeHorizontal(page)
    })
  }
}

test('axe sin violaciones serias en la caja con una venta armada', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await escanear(page, productos[0])
  expect(await violaciones(page)).toEqual([])
})

// El modo oscuro sigue al sistema: con colorScheme 'dark' el contraste se mide con la paleta oscura.
test.describe('modo oscuro', () => {
  test.use({ colorScheme: 'dark' })

  test('axe sin violaciones serias en /panel (administrador)', async ({ page, entrar, request }) => {
    await entrar(page, await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave), '/panel')
    await expect(page.locator('main h1').first()).toBeVisible()
    await page.waitForLoadState('networkidle')
    await expect(page.locator('html')).toHaveAttribute('data-tema', 'oscuro')
    expect(await violaciones(page)).toEqual([])
  })

  test('axe sin violaciones serias en la caja con una venta armada', async ({ page, api, prefijo, entrar }) => {
    const { productos } = await api.surtido(prefijo, 1)
    const vendedor = await api.crearUsuario(prefijo)
    await entrar(page, vendedor.sesion)
    await abrirTurno(page)
    await escanear(page, productos[0])
    await expect(page.locator('html')).toHaveAttribute('data-tema', 'oscuro')
    expect(await violaciones(page)).toEqual([])
  })
})

test.describe('a 200 % de zoom (683×384)', () => {
  test.use({ viewport: { width: 683, height: 384 }, isMobile: false, hasTouch: false, deviceScaleFactor: 2 })

  test('acceso: el formulario cabe y se puede enviar', async ({ page }) => {
    await page.goto('/acceso')
    await sinDesbordeHorizontal(page)
    for (const control of [page.getByLabel('Correo'), page.getByLabel('Contraseña', { exact: true }),
      page.getByRole('button', { name: 'Iniciar sesión' }), page.getByRole('link', { name: '¿Olvidaste tu contraseña?' })]) {
      await control.scrollIntoViewIfNeeded()
      await cabeAlAncho(page, control)
    }
  })

  test('caja: buscador, carrito, total y «Cobrar» se alcanzan sin cortes', async ({ page, api, prefijo, entrar }) => {
    const { productos } = await api.surtido(prefijo, 1)
    const vendedor = await api.crearUsuario(prefijo)
    await entrar(page, vendedor.sesion)
    await abrirTurno(page)
    await escanear(page, productos[0])
    await sinDesbordeHorizontal(page)
    const controles = [
      page.getByLabel('Buscar producto o escanear código'),
      page.getByRole('table', { name: 'Productos de la venta' }).getByText(productos[0].nombre),
      page.getByRole('textbox', { name: `Cantidad de ${productos[0].nombre}` }),
      page.getByRole('table', { name: 'Productos de la venta' }).getByRole('button', { name: `Quitar ${productos[0].nombre}` }),
      // «Lo que lleva»: el ticket del resumen, con su propio «Quitar».
      page.getByRole('region', { name: 'Resumen de la venta' }).getByRole('button', { name: `Quitar ${productos[0].nombre}` }),
      page.getByLabel('Medio de pago'),
      page.getByRole('button', { name: 'Cobrar', exact: true }),
    ]
    for (const control of controles) {
      await control.scrollIntoViewIfNeeded()
      await cabeAlAncho(page, control)
    }
  })

  test('catálogo: búsqueda, filtros y la tabla se leen sin cortes', async ({ page, entrar, request }) => {
    await entrar(page, await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave), '/catalogo')
    await expect(page.getByRole('heading', { level: 1, name: 'Catálogo' })).toBeVisible()
    await sinDesbordeHorizontal(page)
    for (const control of [page.getByLabel('Buscar por nombre, código o SKU'), page.getByRole('button', { name: 'Nuevo producto' }),
      // O-4: el filtro se encuentra por su etiqueta exacta (antes su nombre era «Categoría Todas»).
      page.getByRole('search').getByLabel('Categoría', { exact: true })]) {
      await control.scrollIntoViewIfNeeded()
      await cabeAlAncho(page, control)
    }
    await abrirMenu(page)
    await expect(page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: 'Catálogo', exact: true })).toBeVisible()
  })
})

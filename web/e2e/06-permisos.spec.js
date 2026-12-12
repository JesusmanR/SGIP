import { test, expect } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'
import { abrirMenu } from './soporte/pantalla.js'

/** Grupo 6 · Permisos: el vendedor no ve costo, proveedores ni kárdex; sin sesión todo pide acceso. */

const SOLO_DEL_ADMINISTRADOR = ['/proveedores', '/compras', '/inventario', '/precios', '/impuestos',
  '/usuarios', '/panel', '/informes', '/caja/turnos', '/caja/encargos', '/caja/medios-pago', '/importar']

test.describe('sin sesión', () => {
  for (const ruta of ['/caja', '/panel', '/catalogo', '/inventario', '/plataforma/empresas', '/caja/cierre']) {
    test(`${ruta} lleva al acceso`, async ({ page }) => {
      await page.goto(ruta)
      await expect(page).toHaveURL(/\/acceso$/)
      await expect(page.getByRole('heading', { name: 'Inicia sesión en tu cuenta' })).toBeVisible()
    })
  }

  test('el backend responde 401 a las rutas de datos', async ({ request }) => {
    for (const ruta of ['/productos', '/caja/turnos/actual', '/proveedores', '/panel']) {
      expect((await request.get(`/api/v1${ruta}`)).status(), ruta).toBe(401)
    }
  })
})

test.describe('vendedor', () => {
  test('el menú no ofrece las secciones del administrador', async ({ page, entrar, request }) => {
    const sesion = await Api.entrar(request, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
    await entrar(page, sesion, '/caja')
    await abrirMenu(page)
    const menu = page.getByRole('navigation', { name: 'Principal' })
    for (const nombre of ['Proveedores', 'Órdenes de compra', 'Inventario', 'Reglas de ganancia', 'Usuarios', 'Panel', 'Informes']) {
      await expect(menu.getByRole('link', { name: nombre, exact: true })).toHaveCount(0)
    }
  })

  for (const ruta of SOLO_DEL_ADMINISTRADOR) {
    test(`escribir ${ruta} en la barra lo devuelve a la caja`, async ({ page, entrar, request }) => {
      const sesion = await Api.entrar(request, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
      await entrar(page, sesion, ruta)
      await expect(page).toHaveURL(/\/caja$/)
    })
  }

  test('el backend le niega proveedores, kárdex, compras e informes (403)', async ({ request }) => {
    const vendedor = new Api(request, (await Api.entrar(request, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)).token)
    for (const ruta of ['/proveedores', '/inventario/movimientos?limite=5', '/inventario/productos/1/movimientos?limite=5',
      '/compras/ordenes', '/informes/inventario-valorizado', '/panel', '/usuarios', '/precios/reglas']) {
      await vendedor.pedir('GET', ruta, undefined, { esperado: 403 })
    }
  })

  test('el catálogo que recibe no trae costo, proveedor ni margen', async ({ request, api, prefijo }) => {
    const { productos } = await api.surtido(prefijo, 1)
    const vendedor = new Api(request, (await Api.entrar(request, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)).token)
    const lista = await vendedor.get(`/productos?busqueda=${prefijo}`)
    const uno = await vendedor.get(`/productos/${productos[0].productoId}`)
    for (const producto of [...lista, uno]) {
      for (const campo of ['costo', 'proveedor', 'proveedorId', 'margenContado', 'margenCredito', 'porcentajeContado']) {
        expect(producto, `campo ${campo}`).not.toHaveProperty(campo)
      }
    }
  })

  test('en la pantalla del catálogo no aparece el costo ni el proveedor', async ({ page, entrar, request, api, prefijo }) => {
    await api.surtido(prefijo, 1, { proveedorPropio: true })
    const sesion = await Api.entrar(request, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
    await entrar(page, sesion, '/catalogo')
    await page.getByRole('main').getByRole('searchbox').or(page.getByRole('main').getByLabel(/buscar/i)).first().fill(prefijo)
    await expect(page.getByText(`Articulo ${prefijo} 1`).first()).toBeVisible()
    const principal = page.locator('main')
    await expect(principal.getByText(/costo/i)).toHaveCount(0)
    await expect(principal.getByText(`Proveedor ${prefijo}`)).toHaveCount(0)
  })
})

test.describe('plataforma', () => {
  test('no entra a las pantallas de una tienda', async ({ page, entrar, request }) => {
    const sesion = await Api.entrar(request, CUENTAS.plataforma.correo, CUENTAS.plataforma.clave)
    for (const ruta of ['/caja', '/catalogo', '/usuarios']) {
      await entrar(page, sesion, ruta)
      await expect(page).toHaveURL(/\/plataforma\/empresas$/)
    }
  })
})

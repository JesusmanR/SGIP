import { randomUUID } from 'node:crypto'
import { test, expect, pesos } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'
import { precioDe } from './soporte/caja.js'

/**
 * Grupo 4 · Informes y Panel. Las cifras de toda la tienda cambian con cada
 * prueba que corre en paralelo, así que se aíslan por lo que solo esta prueba
 * toca: su categoría (inventario valorizado), su vendedor (ventas netas) y su
 * producto (existencia crítica).
 */

async function venderPorApi(vendedor, lineas) {
  const total = lineas.reduce((s, { producto, cantidad }) => s + Math.round(precioDe(producto.costo) * cantidad * 1.19), 0)
  await vendedor.api.post('/caja/turnos', { baseEfectivo: 0 })
  const medios = await vendedor.api.get('/caja/medios-pago')
  const efectivo = medios.find((m) => m.tipo === 'EFECTIVO')
  await vendedor.api.post('/caja/ventas', {
    claveIdempotencia: randomUUID(),
    lineas: lineas.map(({ producto, cantidad }) => ({ productoId: producto.productoId, cantidad })),
    pagos: [{ medioId: efectivo.id, monto: total, recibido: total }],
  })
  return total
}

async function comoAdministrador(page, entrar, request, ruta) {
  await entrar(page, await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave), ruta)
}

/** Busca una fila por su texto recorriendo las páginas de una tabla paginada de informes. */
async function filaEnPaginas(page, tabla, texto) {
  const filas = page.getByRole('table', { name: tabla }).getByRole('row')
  const estado = page.getByRole('navigation', { name: `Páginas de ${tabla.toLowerCase()}` }).getByRole('status')
  for (let i = 0; i < 30; i += 1) {
    // Se espera a que la página pedida esté pintada antes de mirar sus filas.
    await expect(estado).toHaveText(/^Mostrando /)
    const fila = filas.filter({ hasText: texto })
    if (await fila.count()) return fila
    const siguiente = page.getByRole('button', { name: 'Siguiente', exact: true })
    if (!(await siguiente.isVisible()) || await siguiente.isDisabled()) break
    const antes = await estado.innerText()
    await siguiente.click()
    await expect(estado).not.toHaveText(antes)
  }
  return filas.filter({ hasText: texto })
}

test('ventas netas del vendedor cuadran con lo vendido en la corrida', async ({ page, entrar, request, api, prefijo }) => {
  const { productos } = await api.surtido(prefijo, 2, { existencia: 10 })
  const vendedor = await api.crearUsuario(prefijo)
  const total = await venderPorApi(vendedor, [{ producto: productos[0], cantidad: 2 }, { producto: productos[1], cantidad: 1 }])

  const suya = await api.ventasNetasDe(vendedor.nombre)
  expect(suya).toMatchObject({ vendidas: 3, devueltas: 0 })
  expect(Number(suya.neto)).toBe(total)

  await comoAdministrador(page, entrar, request, '/informes?informe=ventas-netas&agrupar=vendedor')
  await expect(page.getByRole('tab', { name: 'Ventas netas', selected: true })).toBeVisible()
  const fila = await filaEnPaginas(page, 'Ventas netas', vendedor.nombre)
  await expect(fila).toBeVisible()
  await expect(fila).toContainText(pesos(total))
})

test('inventario valorizado de la categoría cuadra con existencias por costo', async ({ page, entrar, request, api, prefijo }) => {
  const { categoria, productos } = await api.surtido(prefijo, 2, { existencia: 10 })
  const vendedor = await api.crearUsuario(prefijo)
  await venderPorApi(vendedor, [{ producto: productos[0], cantidad: 2 }, { producto: productos[1], cantidad: 1 }])
  // Quedan 8 del de $ 10.000 y 9 del de $ 20.000.
  const alCosto = 8 * productos[0].costo + 9 * productos[1].costo

  const informe = await api.get(`/informes/inventario-valorizado?categoriaId=${categoria.id}`)
  expect(informe.totales).toMatchObject({ referencias: 2, unidades: 17 })
  expect(Number(informe.totales.valorAlCosto)).toBe(alCosto)

  await comoAdministrador(page, entrar, request, `/informes?informe=inventario-valorizado&categoriaId=${categoria.id}`)
  const cifras = page.getByRole('region', { name: 'Cifras de lo que hay en bodega' }).or(page.getByLabel('Cifras de lo que hay en bodega')).first()
  await expect(cifras).toContainText(pesos(alCosto))
  const tabla = page.getByRole('table', { name: 'Inventario valorizado' })
  await expect(tabla.getByRole('row').filter({ hasText: productos[0].nombre })).toContainText(pesos(8 * productos[0].costo))
  await expect(tabla.getByRole('row').filter({ hasText: productos[1].nombre })).toContainText(pesos(9 * productos[1].costo))
})

test('existencia crítica: el producto bajo su mínimo aparece en el panel y en «Ver todas»', async ({ page, entrar, request, api, prefijo }) => {
  const { productos } = await api.surtido(prefijo, 1, { existencia: 6, existenciaMinima: 5 })
  const vendedor = await api.crearUsuario(prefijo)
  await venderPorApi(vendedor, [{ producto: productos[0], cantidad: 3 }])
  const ahora = await api.get(`/productos/${productos[0].productoId}`)
  expect(ahora).toMatchObject({ existencia: 3, estadoStock: 'CRITICO' })

  await comoAdministrador(page, entrar, request, '/panel')
  await expect(page.getByRole('heading', { level: 1, name: /^Buen(os días|as tardes|as noches)/ })).toBeVisible()
  const panel = await api.get('/panel')
  expect(panel.cifras.enExistenciaCritica).toBeGreaterThanOrEqual(1)
  await expect(page.getByRole('region', { name: /indicadores/i })).toContainText(String(panel.cifras.enExistenciaCritica))
  await page.getByRole('link', { name: 'Ver todas las existencias críticas' }).click()
  await expect(page).toHaveURL(/\/catalogo\?estado=CRITICO/)
  // El enlace llega con el filtro ya puesto: el selector dice «Stock bajo» y ninguna fila visible trae otra
  // insignia de existencia. No se exige que el producto aparezca sin buscar (la base de e2e es compartida).
  await expect(page.getByRole('status').filter({ hasText: /^[0-9.]+ productos?$/ })).toBeVisible()
  await expect(page.getByLabel('Existencia', { exact: true }).locator('option:checked')).toHaveText('Stock bajo')
  const otraInsignia = page.getByRole('row').filter({ hasText: /\b(Disponible|Agotado)\b/ })
  await expect(otraInsignia).toHaveCount(0)
  await page.getByLabel('Buscar por nombre, código o SKU').fill(productos[0].nombre)
  await expect(page.getByRole('row').filter({ hasText: productos[0].nombre })).toBeVisible()
})

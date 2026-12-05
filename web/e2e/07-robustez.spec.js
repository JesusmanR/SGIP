import { test, expect, esMovil } from './soporte/fixtures.js'
import { abrirTurno, agregarPago, cobrar, escanear, precioDe } from './soporte/caja.js'
import { capturarHallazgo } from './soporte/pantalla.js'

/**
 * Grupo 7 · Robustez de la caja. Cuántas ventas quedaron se cuenta en el
 * backend (ventas netas por vendedor), porque cada prueba tiene su vendedor.
 */

async function ventasDe(api, vendedor) {
  return (await api.ventasNetasDe(vendedor.nombre))?.vendidas ?? 0
}

async function cajaConUnProducto({ page, api, prefijo, entrar }) {
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await escanear(page, productos[0])
  const total = Math.round(precioDe(productos[0].costo) * 1.19)
  await agregarPago(page, { medio: 'Efectivo', recibido: total })
  return { producto: productos[0], vendedor, total }
}

test('doble clic en «Cobrar» registra una sola venta', async ({ page, api, prefijo, entrar }) => {
  const { producto, vendedor } = await cajaConUnProducto({ page, api, prefijo, entrar })
  let envios = 0
  page.on('request', (r) => { if (r.method() === 'POST' && r.url().endsWith('/api/v1/caja/ventas')) envios += 1 })
  await page.getByRole('button', { name: 'Cobrar', exact: true }).dblclick()
  await expect(page.getByRole('heading', { name: 'Venta registrada' })).toBeVisible()
  expect(envios, 'peticiones de venta enviadas').toBe(1)
  expect(await ventasDe(api, vendedor)).toBe(1)
  expect((await api.get(`/productos/${producto.productoId}`)).existencia).toBe(producto.existencia - 1)
})

test('recargar con el cobro en vuelo: al volver se reintenta y queda una sola venta', async ({ page, api, prefijo, entrar }) => {
  const { producto, vendedor } = await cajaConUnProducto({ page, api, prefijo, entrar })
  // El cobro llega al servidor, pero la respuesta no vuelve: la recarga la corta. Solo la primera
  // petición se intercepta (times: 1); quitar la ruta a mano dejaría que la petición colgada siguiera
  // su camino y trajera la respuesta antes de la recarga.
  await page.route('**/api/v1/caja/ventas', async (ruta) => {
    await ruta.fetch()
    await new Promise(() => {})
  }, { times: 1 })
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click()
  await expect.poll(() => ventasDe(api, vendedor)).toBe(1)
  await page.reload()
  await expect(page.getByText('No sabemos si se registró. Reintenta: no se cobrará dos veces.')).toBeVisible()
  await page.getByRole('button', { name: 'Reintentar el cobro' }).click()
  await expect(page.getByRole('heading', { name: 'Venta registrada' })).toBeVisible()
  expect(await ventasDe(api, vendedor)).toBe(1)
  expect((await api.get(`/productos/${producto.productoId}`)).existencia).toBe(producto.existencia - 1)
})

test('recargar con el carrito a medio armar no cobra nada y deja el turno abierto', async ({ page, api, prefijo, entrar }) => {
  const { vendedor } = await cajaConUnProducto({ page, api, prefijo, entrar })
  await page.reload()
  await expect(page.getByRole('link', { name: 'Cerrar turno' })).toBeVisible()
  // Por diseño el carrito vive en memoria: una recarga lo vacía (ver el informe, observación O-2).
  await expect(page.getByRole('table', { name: 'Productos de la venta' })).toHaveCount(0)
  expect(await ventasDe(api, vendedor)).toBe(0)
})

test('backend caído al cobrar: avisa, no pierde la venta y al volver se cobra una vez', async ({ page, api, prefijo, entrar }) => {
  const { producto, vendedor } = await cajaConUnProducto({ page, api, prefijo, entrar })
  // Simulación: así responde el proxy de Vite cuando el backend no está (no se apaga el backend real).
  await page.route('**/api/v1/**', (ruta) => ruta.fulfill({ status: 502, body: '' }))
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click()
  await expect(page.getByText('No sabemos si se registró. Reintenta: no se cobrará dos veces.')).toBeVisible()
  await expect(page.getByRole('table', { name: 'Productos de la venta' }).getByText(producto.nombre)).toBeVisible()
  expect(await ventasDe(api, vendedor)).toBe(0)

  await page.unrouteAll({ behavior: 'ignoreErrors' })
  await page.getByRole('button', { name: 'Reintentar el cobro' }).click()
  await expect(page.getByRole('heading', { name: 'Venta registrada' })).toBeVisible()
  expect(await ventasDe(api, vendedor)).toBe(1)
})

const SIN_CONEXION = 'Sin conexión. No podrás guardar cambios hasta que vuelva.'

test('sin conexión: «Cobrar» se apaga, avisa y vuelve al recuperarla', async ({ page, api, prefijo, entrar, context }) => {
  await cajaConUnProducto({ page, api, prefijo, entrar })
  const cobrarBoton = page.getByRole('button', { name: 'Cobrar', exact: true })
  await expect(cobrarBoton).toBeEnabled()
  await context.setOffline(true)
  await expect(page.getByText(SIN_CONEXION).first()).toBeVisible()
  await expect(cobrarBoton).toBeDisabled()
  await context.setOffline(false)
  await expect(page.getByText('Conexión restablecida. Ya puedes continuar.').first()).toBeVisible()
  await expect(cobrarBoton).toBeEnabled()
  await cobrar(page)
})

test('sin conexión: la caja muestra un solo aviso', async ({ page, api, prefijo, entrar, context }, info) => {
  // H-3: en la caja el aviso de conexión sale dos veces (lo pinta el armazón y también la caja).
  test.fail(true, 'H-3: el aviso «Sin conexión» aparece duplicado en la caja')
  await cajaConUnProducto({ page, api, prefijo, entrar })
  await context.setOffline(true)
  const aviso = page.getByText(SIN_CONEXION)
  await aviso.first().waitFor()
  if ((await aviso.count()) > 1) await capturarHallazgo(page, info, 'H-3-aviso-sin-conexion-duplicado')
  try {
    await expect(aviso).toHaveCount(1)
  } finally {
    await context.setOffline(false)
  }
})

test('la caja se usa solo con teclado (Tab y Enter)', async ({ page, api, prefijo, entrar }, info) => {
  test.skip(esMovil(info), 'En el teléfono no hay teclado físico')
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await vendedor.api.post('/caja/turnos', { baseEfectivo: 100000 })
  await entrar(page, vendedor.sesion, '/caja')
  await expect(page.getByLabel('Buscar producto o escanear código')).toBeVisible()

  /** Pulsa Tab hasta que el foco quede en el elemento; falla si no llega. */
  async function tabHasta(locator, maximo = 60) {
    for (let i = 0; i < maximo; i += 1) {
      if (await locator.evaluate((el) => el === document.activeElement)) return
      await page.keyboard.press('Tab')
    }
    throw new Error('El foco nunca llegó al elemento con Tab')
  }

  await tabHasta(page.getByLabel('Buscar producto o escanear código'))
  await page.keyboard.type(productos[0].codigo)
  await page.keyboard.press('Enter')
  await expect(page.getByRole('table', { name: 'Productos de la venta' }).getByText(productos[0].nombre)).toBeVisible()
  await tabHasta(page.getByRole('button', { name: 'Agregar pago' }))
  await page.keyboard.press('Enter')
  await tabHasta(page.getByRole('button', { name: 'Cobrar', exact: true }))
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Venta registrada' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Venta registrada' })).toBeFocused()
})

test('cuatro altas de productos distintos a la vez se guardan todas', async ({ api, prefijo }, info) => {
  // H-4: altas simultáneas de productos distintos chocan en la base y la mayoría responde 409
  // «Otra persona estaba guardando al mismo tiempo» (CannotAcquireLockException en el backend).
  test.fail(true, 'H-4: altas simultáneas de productos responden 409 por bloqueo en la base')
  test.skip(esMovil(info), 'Prueba de la API: basta con un proyecto')
  const proveedor = await api.proveedorDeLaMuestra()
  const categorias = await Promise.all([0, 1, 2, 3].map((i) => api.crearCategoria(`${prefijo}${i}`)))
  const respuestas = await Promise.all(categorias.map((c, i) => api.request.post('/api/v1/productos', {
    headers: { Authorization: `Bearer ${api.token}` },
    data: { categoriaId: c.id, proveedorId: proveedor.id, codigo: `${prefijo}-S${i}`, nombre: `Simultaneo ${prefijo} ${i}`,
      costo: 1000, existencia: 5, existenciaMinima: 1, contado: { porcentaje: 20 } },
  })))
  expect(respuestas.map((x) => x.status())).toEqual([201, 201, 201, 201])
})

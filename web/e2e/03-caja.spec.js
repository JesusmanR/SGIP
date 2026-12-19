import { test, expect, esMovil, pesos } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'
import {
  abrirTurno, agregarPago, autorizarSiLaPide, cobrar, consecutivoDelRecibo, crearCliente, escanear, filaDe,
  identificarCliente, precioDe, totalACobrar,
} from './soporte/caja.js'
import { capturarHallazgo } from './soporte/pantalla.js'

/**
 * Grupo 3 · Vendedor en la caja. Cada prueba usa su propio vendedor (un turno
 * abierto por persona) y sus propios productos: nada depende de otra prueba.
 */

test('venta de contado con tres productos, descuentos, pago mixto, cambio y recibo', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 3)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  for (const producto of productos) await escanear(page, producto)

  // 10 % en la primera línea y $ 5.000 a toda la compra.
  await filaDe(page, productos[0]).getByRole('textbox', { name: /^Descuento de/ }).fill('10')
  await page.getByLabel('Tipo de descuento de toda la compra').selectOption('$')
  await page.getByRole('textbox', { name: 'Descuento de toda la compra' }).fill('5000')

  const subtotal = productos.reduce((s, p) => s + precioDe(p.costo), 0)
  const descuento = Math.round(precioDe(productos[0].costo) * 0.1) + 5000
  const total = Math.round((subtotal - descuento) * 1.19)
  await expect(totalACobrar(page)).toHaveText(pesos(total))

  await agregarPago(page, { medio: 'Transferencia', monto: 20000, referencia: `REF${prefijo}` })
  await agregarPago(page, { medio: 'Efectivo', recibido: total + 50000 - 20000 })
  const resumen = page.getByRole('region', { name: 'Resumen de la venta' })
  await expect(resumen.locator('.caja-cambio')).toContainText('Cambio')
  await expect(resumen.locator('.caja-cambio')).toContainText(pesos(50000))

  const consecutivo = await cobrar(page)
  const recibo = page.getByRole('article', { name: 'Recibo de venta' })
  for (const producto of productos) await expect(recibo.getByText(producto.nombre)).toBeVisible()
  await expect(recibo.getByText(`Cajero: ${vendedor.nombre}`)).toBeVisible()
  await expect(recibo.getByText('Transferencia')).toBeVisible()
  await expect(recibo.getByText(`Ref. REF${prefijo}`)).toBeVisible()
  await expect(recibo.locator('.recibo-total')).toContainText(pesos(total))
  await expect(recibo.getByText('Cambio')).toBeVisible()
  expect(consecutivo).not.toBe('')

  // Cada producto vendido bajó una unidad de su existencia.
  for (const producto of productos) {
    expect((await api.get(`/productos/${producto.productoId}`)).existencia).toBe(producto.existencia - 1)
  }
  // «Nueva venta» deja la caja vacía para el siguiente cliente.
  await page.getByRole('button', { name: 'Nueva venta' }).click()
  await expect(page.getByRole('table', { name: 'Productos de la venta' })).toHaveCount(0)
})

test('el cliente cambia de opinión: el producto se quita desde «Lo que lleva», junto al total', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 2)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  const resumen = page.getByRole('region', { name: 'Resumen de la venta' })
  const ticket = resumen.getByRole('region', { name: /^Lo que lleva/ })
  await expect(ticket.getByText('Aún no hay productos.')).toBeVisible()

  for (const producto of productos) await escanear(page, producto)
  await expect(ticket.getByRole('heading', { name: 'Lo que lleva (2)' })).toBeVisible()
  for (const producto of productos) await expect(ticket.getByText(producto.nombre)).toBeVisible()

  // El segundo ya no lo lleva: se quita sin bajar hasta la tabla.
  await ticket.getByRole('button', { name: `Quitar ${productos[1].nombre}` }).click()
  await expect(ticket.getByRole('heading', { name: 'Lo que lleva (1)' })).toBeVisible()
  await expect(filaDe(page, productos[1])).toHaveCount(0)
  await expect(totalACobrar(page)).toHaveText(pesos(Math.round(precioDe(productos[0].costo) * 1.19)))

  await agregarPago(page, { medio: 'Efectivo' })
  await cobrar(page)
  const recibo = page.getByRole('article', { name: 'Recibo de venta' })
  await expect(recibo.getByText(productos[0].nombre)).toBeVisible()
  await expect(recibo.getByText(productos[1].nombre)).toHaveCount(0)
})

test('cierre de turno que cuadra y aparece en «Mis cierres»', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page, 50000)
  await escanear(page, productos[0])
  const total = Math.round(precioDe(productos[0].costo) * 1.19)
  await agregarPago(page, { medio: 'Efectivo', recibido: total })
  await cobrar(page)

  await page.getByRole('button', { name: 'Nueva venta' }).click()
  await page.getByRole('link', { name: 'Cerrar turno' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Cerrar turno' })).toBeVisible()
  const esperado = 50000 + total
  await expect(page.locator('.caja-desglose').first()).toContainText(pesos(esperado))
  await page.getByLabel('Efectivo contado').fill(String(esperado))
  await expect(page.getByRole('status', { name: 'Diferencia' })).toHaveText('El efectivo cuadra')
  await page.getByRole('button', { name: 'Cerrar turno' }).click()
  await expect(page.getByRole('heading', { name: 'Turno cerrado' })).toBeVisible()

  await page.goto('/caja/mis-cierres')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await expect(page.locator('main')).toContainText(pesos(esperado))
})

test('cierre de turno con diferencia exige explicarla', async ({ page, api, prefijo, entrar }) => {
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page, 80000)
  await page.getByRole('link', { name: 'Cerrar turno' }).click()
  await page.getByLabel('Efectivo contado').fill('75000')
  await expect(page.getByRole('status', { name: 'Diferencia' })).toContainText(pesos(5000))
  await page.getByRole('button', { name: 'Cerrar turno' }).click()
  await expect(page.getByText('Explica la diferencia: por qué sobra o falta efectivo.')).toBeVisible()
  await page.getByLabel('Observación').fill('Faltó un billete de cinco mil')
  await page.getByRole('button', { name: 'Cerrar turno' }).click()
  await expect(page.getByRole('heading', { name: 'Turno cerrado' })).toBeVisible()
  await expect(page.getByText('Observación: Faltó un billete de cinco mil')).toBeVisible()
  // Sin turno, la caja vuelve a pedir abrirlo.
  await page.goto('/caja')
  await expect(page.getByRole('button', { name: 'Abrir turno' })).toBeVisible()
})

test('venta a domicilio contra entrega: se despacha, se entrega y se cobra', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1)
  const cliente = await crearCliente(api, prefijo)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await identificarCliente(page, cliente)
  await page.getByRole('checkbox', { name: 'Domicilio' }).check()
  await page.getByLabel('Teléfono').fill('3201112233')
  await page.getByLabel('Dirección').fill('Carrera 7 # 12-34')
  await page.getByLabel('Ciudad').fill('Bogotá')
  await page.getByLabel('¿Quién recibe?').fill('Portería')
  await page.getByRole('checkbox', { name: '¿Paga contra entrega?' }).check()
  await escanear(page, productos[0])
  await page.getByRole('button', { name: 'Registrar para cobrar en la entrega' }).click()
  const registrada = page.getByRole('heading', { name: 'Venta registrada' })
  await autorizarSiLaPide(page, registrada)
  await expect(registrada).toBeVisible()
  const recibo = page.getByRole('article', { name: 'Recibo de venta' })
  await expect(recibo.getByText('Por cobrar en la entrega')).toBeVisible()
  await expect(recibo.getByText(/Domicilio: Carrera 7 # 12-34, Bogotá/)).toBeVisible()
  const consecutivo = await consecutivoDelRecibo(page)

  await page.goto('/caja/domicilios')
  await page.getByRole('button', { name: `Marcar entregado ${consecutivo}` }).click()
  await expect(page.getByRole('button', { name: `Marcar entregado ${consecutivo}` })).toHaveCount(0)
  await page.getByRole('tab', { name: 'Por cobrar' }).click()
  await page.getByRole('button', { name: `Registrar cobro ${consecutivo}` }).click()
  const total = Math.round(precioDe(productos[0].costo) * 1.19)
  await agregarPago(page, { medio: 'Efectivo', recibido: total })
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click()
  await expect(page.getByRole('button', { name: `Registrar cobro ${consecutivo}` })).toHaveCount(0)
})

test('domicilio sin factura: se vende a Consumidor final, se paga y se entrega a quien recibe', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  const resumen = page.getByRole('region', { name: 'Resumen de la venta' })
  // Junto a «Cobrar» se ve a quién se vende, sin bajar hasta el bloque del cliente.
  await expect(resumen.getByText('Cliente: Consumidor final')).toBeVisible()
  await escanear(page, productos[0])
  await page.getByRole('checkbox', { name: 'Domicilio' }).check()
  await expect(page.getByText('Sin factura: se entrega a nombre de quien recibe.')).toBeVisible()
  await page.getByLabel('Teléfono').fill('3201112233')
  await page.getByLabel('Dirección').fill('Carrera 9 # 45-67')
  await page.getByLabel('Ciudad').fill('Bogotá')
  await page.getByLabel('¿Quién recibe?').fill('Luis Gómez')
  await agregarPago(page, { medio: 'Efectivo' })
  await expect(page.getByRole('button', { name: 'Cobrar', exact: true })).toBeEnabled()
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click()
  const registrada = page.getByRole('heading', { name: 'Venta registrada' })
  await autorizarSiLaPide(page, registrada)
  await expect(registrada).toBeVisible()
  const recibo = page.getByRole('article', { name: 'Recibo de venta' })
  await expect(recibo.getByText('Cliente: Consumidor final')).toBeVisible()
  await expect(recibo.getByText(/Recibe: Luis Gómez/)).toBeVisible()
  const consecutivo = await consecutivoDelRecibo(page)

  await page.goto('/caja/domicilios')
  const fila = page.getByRole('row').filter({ hasText: consecutivo })
  await expect(fila).toContainText('Consumidor final')
  await expect(fila).toContainText('Recibe Luis Gómez')
  // Se entrega como cualquier otro: sale de «Por despachar».
  await page.getByRole('button', { name: `Marcar entregado ${consecutivo}` }).click()
  await expect(page.getByRole('button', { name: `Marcar entregado ${consecutivo}` })).toHaveCount(0)
})

/** Crea una cotización en pantalla, abre turno y la carga en la caja. Devuelve el total cotizado. */
async function cargarCotizacionNueva({ page, api, prefijo, entrar }) {
  const { productos } = await api.surtido(prefijo, 2)
  const cliente = await crearCliente(api, prefijo)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion, '/cotizaciones/nueva')
  await expect(page.getByRole('heading', { level: 1, name: 'Nueva cotización' })).toBeVisible()
  await identificarCliente(page, cliente)
  for (const producto of productos) {
    const buscador = page.getByLabel('Buscar producto o escanear código')
    await buscador.fill(producto.codigo)
    await buscador.press('Enter')
    await expect(page.getByRole('table', { name: 'Productos de la cotización' }).getByText(producto.nombre)).toBeVisible()
  }
  const total = Math.round(productos.reduce((s, p) => s + precioDe(p.costo), 0) * 1.19)
  await expect(page.getByTestId('total-cotizacion')).toHaveText(pesos(total))
  await page.getByRole('button', { name: 'Guardar cotización' }).click()
  const titulo = page.getByRole('heading', { level: 1, name: /^Cotización / })
  await expect(titulo).toBeVisible()
  const numero = (await titulo.innerText()).replace(/^Cotización\s+/, '').trim()

  await abrirTurno(page)
  await page.getByRole('button', { name: 'Cargar cotización' }).click()
  await page.getByLabel('Número de la cotización').fill(numero)
  await page.getByRole('button', { name: 'Cargar', exact: true }).click()
  return { productos, cliente, total }
}

test('cotización: se crea con su cliente y la caja la carga y la cobra', async ({ page, api, prefijo, entrar }) => {
  const { productos, cliente, total } = await cargarCotizacionNueva({ page, api, prefijo, entrar })
  // Las líneas llegan al carrito. Se cuentan en la página y no por lo que se ve: ver H-1.
  await expect(page.locator('table[aria-label="Productos de la venta"] tbody tr')).toHaveCount(productos.length)
  await expect(page.getByRole('region', { name: 'Cliente' })).toContainText(cliente.nombre)
  await expect(totalACobrar(page)).toHaveText(pesos(total))
  await agregarPago(page, { medio: 'Tarjeta', monto: total, referencia: '4321' })
  await cobrar(page)
  const recibo = page.getByRole('article', { name: 'Recibo de venta' })
  await expect(recibo).toContainText(`Cliente: ${cliente.nombre}`)
  for (const producto of productos) await expect(recibo.getByText(producto.nombre)).toBeVisible()
})

test('cotización cargada: el cajero ve las líneas en el carrito', async ({ page, api, prefijo, entrar }, info) => {
  // H-1: al cargar la cotización la tarjeta «Productos» quedaba en blanco: Chromium dejaba sin caja (0 × 0) el
  // contenido de la tarjeta contenedora, hija directa del <fieldset>, porque «Cliente» se volvía a montar a la vez.
  // Se mide lo que se pinta (toBeVisible pide una caja con tamaño), sin capturas de página completa: cambiar el
  // tamaño de la ventana obliga a maquetar otra vez y escondería el fallo.
  const { productos } = await cargarCotizacionNueva({ page, api, prefijo, entrar })
  await page.locator('table[aria-label="Productos de la venta"] tbody tr').first().waitFor({ state: 'attached' })
  if (!(await filaDe(page, productos[0]).isVisible())) await capturarHallazgo(page, info, 'H-1-caja-cotizacion-cargada-en-blanco')
  await expect(filaDe(page, productos[0]), 'H-1').toBeVisible()
  await expect(filaDe(page, productos[1])).toBeVisible()
  await expect(page.getByRole('button', { name: 'Quitar cotización' })).toBeVisible()
  await expect(page.getByLabel('Buscar producto o escanear código')).toBeVisible()
})

test('encargo: se vende lo que no hay y queda pendiente para el administrador', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1, { existencia: 1 })
  const cliente = await crearCliente(api, prefijo)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await identificarCliente(page, cliente)
  await escanear(page, productos[0])
  await filaDe(page, productos[0]).getByRole('textbox', { name: /^Cantidad de/ }).fill('3')
  await expect(page.getByText('Hay 1 en existencia; faltan 2.')).toBeVisible()
  await page.getByRole('button', { name: 'Vender como encargo' }).click()
  const entrega = new Date(Date.now() + 3 * 86400000).toLocaleDateString('en-CA', { timeZone: 'America/Bogota' })
  await page.getByLabel(`Entrega estimada de ${productos[0].nombre}`).fill(entrega)
  await page.getByLabel('Motivo del encargo').fill('El cliente se lleva tres')
  const total = Math.round(precioDe(productos[0].costo) * 3 * 1.19)
  await expect(totalACobrar(page)).toHaveText(pesos(total))
  await agregarPago(page, { medio: 'Efectivo', recibido: total })
  await cobrar(page)
  await expect(page.getByRole('article', { name: 'Recibo de venta' })).toContainText('Encargo — entrega estimada')

  const admin = await api.crearUsuario(`${prefijo}A`, 'ADMINISTRADOR')
  await entrar(page, admin.sesion, '/caja/encargos')
  await expect(page.getByRole('heading', { level: 1, name: 'Encargos' })).toBeVisible()
  await expect(page.locator('main')).toContainText(productos[0].nombre)
})

test('devolución en efectivo del vendedor con turno, autorizada con PIN', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await escanear(page, productos[0])
  const total = Math.round(precioDe(productos[0].costo) * 1.19)
  await agregarPago(page, { medio: 'Efectivo', recibido: total })
  const consecutivo = await cobrar(page)

  await page.goto('/caja/devoluciones')
  await page.getByLabel('Consecutivo de la venta').fill(consecutivo)
  await page.getByRole('button', { name: 'Buscar venta' }).click()
  await page.getByLabel(`Cantidad a devolver de ${productos[0].nombre}`).fill('1')
  await page.getByLabel('Motivo de la devolución').fill('Producto con falla')
  await page.getByLabel('Efectivo', { exact: true }).fill(String(total))
  await page.getByRole('button', { name: 'Confirmar devolución' }).click()
  const devuelta = page.getByRole('heading', { name: 'Devolución registrada' })
  await autorizarSiLaPide(page, devuelta)
  await expect(devuelta).toBeVisible()
  await expect(page.locator('main')).toContainText(`Se devolvieron`)
  // La unidad devuelta vuelve a la existencia.
  expect((await api.get(`/productos/${productos[0].productoId}`)).existencia).toBe(productos[0].existencia)
})

test('el administrador sin turno devuelve, pero nunca en efectivo', async ({ page, api, prefijo, entrar }) => {
  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await escanear(page, productos[0])
  const total = Math.round(precioDe(productos[0].costo) * 1.19)
  await agregarPago(page, { medio: 'Transferencia', monto: total, referencia: `T${prefijo}` })
  const consecutivo = await cobrar(page)

  const admin = await api.crearUsuario(`${prefijo}A`, 'ADMINISTRADOR')
  await entrar(page, admin.sesion, '/caja/devoluciones')
  await page.getByLabel('Consecutivo de la venta').fill(consecutivo)
  await page.getByRole('button', { name: 'Buscar venta' }).click()
  await page.getByLabel(`Cantidad a devolver de ${productos[0].nombre}`).fill('1')
  await page.getByLabel('Motivo de la devolución').fill('Cambio de opinión')
  await expect(page.getByLabel('Efectivo', { exact: true })).toBeDisabled()
  await expect(page.getByText('Para devolver efectivo, abre un turno de caja.')).toBeVisible()
  await page.getByLabel('Por Transferencia').fill(String(total))
  const referencia = page.getByRole('textbox', { name: /referencia|comprobante/i })
  if (await referencia.count()) await referencia.first().fill(`D${prefijo}`)
  await page.getByRole('button', { name: 'Confirmar devolución' }).click()
  const devuelta = page.getByRole('heading', { name: 'Devolución registrada' })
  await autorizarSiLaPide(page, devuelta)
  await expect(devuelta).toBeVisible()
})

// PNG de 8 x 8 píxeles, válido para el servidor (que lo decodifica y lo normaliza).
const LOGO_PRUEBA = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAgAAAAICAIAAABLbSncAAAAEUlEQVR4nGM4ISeHFTEMLQkAkL9BAbKfPiIAAAAASUVORK5CYII=',
  'base64',
)

test('el recibo muestra el logo que subió el administrador (RF-64)', async ({ page, api, prefijo, entrar, request }, info) => {
  // Cambia un dato de toda la empresa y no hay ruta para borrar el logo: queda subido en la empresa de e2e
  // (ninguna otra prueba depende de que no lo tenga). Solo en escritorio, para no subirlo dos veces a la vez.
  test.skip(esMovil(info), 'Cambia un dato compartido; corre solo en escritorio')

  const sesionAdmin = await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave)
  await entrar(page, sesionAdmin, '/empresa')
  await page.locator('input[type="file"]').setInputFiles({ name: 'logo.png', mimeType: 'image/png', buffer: LOGO_PRUEBA })
  await expect(page.getByRole('status').filter({ hasText: 'Logo actualizado.' })).toBeVisible()

  const { productos } = await api.surtido(prefijo, 1)
  const vendedor = await api.crearUsuario(prefijo)
  // Sesión nueva del vendedor: la caja trae el logo de la empresa al abrirse.
  await entrar(page, vendedor.sesion)
  await abrirTurno(page)
  await escanear(page, productos[0])
  const total = Math.round(precioDe(productos[0].costo) * 1.19)
  await agregarPago(page, { medio: 'Efectivo', recibido: total })
  await cobrar(page)

  const logo = page.getByRole('article', { name: 'Recibo de venta' }).locator('.recibo-logo')
  await expect(logo).toBeVisible()
  // La caja del logo mide lo mismo cargada o no: se espera a que el blob termine de llegar.
  await expect.poll(() => logo.evaluate((img) => img.naturalWidth)).toBeGreaterThan(0)
})

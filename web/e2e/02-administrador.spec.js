import { test, expect, esMovil, pesos } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'

/**
 * Grupo 2 · Administrador. Todo se hace sobre datos de la prueba (su categoría,
 * su proveedor, sus productos, sus usuarios). Lo único compartido es «Mi
 * empresa», y esa prueba deja los datos como los encontró.
 */

async function comoAdministrador(page, entrar, request, ruta) {
  const sesion = await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave)
  await entrar(page, sesion, ruta)
}

test('crea un producto en el catálogo y lo ve en el catálogo y en el inventario', async ({ page, entrar, request, api, prefijo }) => {
  const categoria = await api.crearCategoria(prefijo)
  const proveedor = await api.proveedorDeLaMuestra()
  await comoAdministrador(page, entrar, request, '/catalogo')
  await page.getByRole('button', { name: 'Nuevo producto' }).click()
  // Dentro del diálogo: los filtros del catálogo también se llaman «Categoría» y «Proveedor» (O-4).
  const formulario = page.getByRole('dialog')
  await formulario.getByLabel('Código', { exact: true }).fill(`${prefijo}-N`)
  await formulario.getByLabel('Nombre', { exact: true }).fill(`Nuevo ${prefijo}`)
  await formulario.getByLabel('Categoría', { exact: true }).selectOption({ label: categoria.nombre })
  await formulario.getByLabel('Proveedor', { exact: true }).selectOption({ label: proveedor.razonSocial })
  await formulario.getByLabel('Costo', { exact: true }).fill('50000')
  await formulario.getByLabel('Existencia inicial').fill('7')
  await formulario.getByLabel('Existencia mínima').fill('2')
  await formulario.getByLabel('% de ganancia de contado').fill('30')
  await formulario.getByRole('button', { name: 'Crear producto' }).click()
  // Se espera a que termine de guardar («Guardando…») antes de buscarlo.
  await expect(page.getByRole('dialog')).toHaveCount(0)

  // Precio de contado: 50.000 + 30 % = 65.000 (sin IVA).
  const creado = (await api.get(`/productos?busqueda=${prefijo}-N`))[0]
  expect(creado).toMatchObject({ nombre: `Nuevo ${prefijo}`, costo: 50000, existencia: 7, precioContado: 65000 })

  await page.goto('/catalogo')
  await page.getByLabel('Buscar por nombre, código o SKU').fill(`Nuevo ${prefijo}`)
  const fila = page.getByRole('row').filter({ hasText: `Nuevo ${prefijo}` })
  await expect(fila).toBeVisible()
  await expect(fila).toContainText(pesos(65000))

  await page.goto('/inventario')
  await expect(page.getByRole('heading', { level: 1, name: 'Inventario' })).toBeVisible()
  const principal = page.getByRole('main')
  const buscador = principal.getByRole('textbox', { name: /buscar|producto/i }).or(principal.getByRole('searchbox')).first()
  await buscador.fill(`${prefijo}-N`)
  await buscador.press('Enter')
  await expect(page.locator('main')).toContainText(`Nuevo ${prefijo}`)
})

test('regla de ganancia por categoría: se crea y queda vigente', async ({ page, entrar, request, api, prefijo }) => {
  const categoria = await api.crearCategoria(prefijo)
  await comoAdministrador(page, entrar, request, '/precios')
  await page.getByRole('link', { name: 'Nueva regla' }).click()
  await page.getByLabel('Categoría', { exact: true }).selectOption({ label: categoria.nombre })
  await page.getByLabel('Porcentaje de ganancia').fill('35')
  await page.getByRole('button', { name: 'Guardar regla' }).click()
  await expect(page).toHaveURL(/\/precios$/)
  await expect(page.getByRole('table', { name: 'Reglas de ganancia' }).getByRole('row').filter({ hasText: categoria.nombre })).toBeVisible()
})

test('impuestos: una regla de IVA para la categoría cambia la tarifa de sus productos', async ({ page, entrar, request, api, prefijo }) => {
  const { categoria, productos } = await api.surtido(prefijo, 1)
  expect(productos[0].tarifaContado).toBe(0.19)
  await comoAdministrador(page, entrar, request, '/impuestos')
  await page.getByRole('region', { name: 'Reglas de impuestos' }).getByRole('link', { name: 'Nueva regla' }).click()
  await page.getByRole('radio', { name: /^Una categoría/ }).check()
  await page.getByLabel('Categoría', { exact: true }).selectOption({ label: categoria.nombre })
  const impuesto = page.getByLabel('Impuesto', { exact: true })
  const opciones = await impuesto.locator('option').allInnerTexts()
  const cinco = opciones.find((o) => /5\s?%/.test(o))
  test.skip(!cinco, `La plataforma no publica un IVA del 5 % (hay: ${opciones.join(' | ')})`)
  await impuesto.selectOption({ label: cinco })
  await page.getByRole('button', { name: 'Guardar regla' }).click()
  await expect(page).toHaveURL(/\/impuestos$/)
  await expect(page.getByRole('table', { name: 'Reglas de impuestos' }).getByRole('row').filter({ hasText: categoria.nombre })).toBeVisible()
  expect((await api.get(`/productos/${productos[0].productoId}`)).tarifaContado).toBe(0.05)
})

test('proveedor nuevo: se guarda y aparece en la lista', async ({ page, entrar, request, prefijo }) => {
  await comoAdministrador(page, entrar, request, '/proveedores')
  await page.getByRole('link', { name: 'Nuevo proveedor' }).click()
  await page.getByLabel('Razón social').fill(`Proveedor ${prefijo} SAS`)
  await page.getByLabel('NIT').fill(String(800000000 + Math.floor(Math.random() * 99999999)))
  await page.getByLabel('Plazo de pago en días').fill('30')
  await page.getByLabel('Correo (opcional)').fill(`ventas-${prefijo.toLowerCase()}@e2e.prueba.co`)
  await page.getByRole('button', { name: 'Guardar proveedor' }).click()
  await expect(page).toHaveURL(/\/proveedores\/\d+$/)
  await expect(page.getByRole('heading', { level: 1 })).toContainText(`Proveedor ${prefijo} SAS`)
  await page.goto('/proveedores')
  await expect(page.getByRole('link', { name: `Proveedor ${prefijo} SAS` })).toBeVisible()
})

test('orden de compra y su recepción suben la existencia', async ({ page, entrar, request, api, prefijo }) => {
  const { proveedor, productos } = await api.surtido(prefijo, 1, { existencia: 4, proveedorPropio: true })
  const producto = productos[0]
  await comoAdministrador(page, entrar, request, '/compras/nueva')
  await page.getByLabel('Proveedor', { exact: true }).selectOption({ label: proveedor.razonSocial })
  await page.getByLabel('Número de la orden').fill(`OC-${prefijo}`)
  await page.getByLabel('Buscar producto por nombre o código').fill(producto.codigo)
  await page.getByRole('button', { name: 'Buscar', exact: true }).click()
  await page.getByRole('button', { name: `Agregar ${producto.nombre}` }).click()
  await page.getByLabel(`Cantidad de ${producto.nombre}`).fill('6')
  await page.getByLabel(`Costo unitario de ${producto.nombre}`).fill('9500')
  await page.getByRole('button', { name: 'Guardar orden' }).click()
  await expect(page).toHaveURL(/\/compras\/\d+$/)
  await expect(page.getByText('Orden creada.', { exact: false })).toBeVisible()
  expect((await api.get(`/productos/${producto.productoId}`)).existencia).toBe(4)

  await page.getByLabel(`Llegan ahora: ${producto.nombre}`).fill('6')
  await page.getByLabel('Documento del proveedor (opcional)').fill(`FAC-${prefijo}`)
  await page.getByRole('button', { name: 'Revisar recepción' }).click()
  await page.getByRole('button', { name: 'Confirmar recepción' }).click()
  await expect(page.getByText(/Recepción registrada\. La orden quedó: /)).toBeVisible()
  expect((await api.get(`/productos/${producto.productoId}`)).existencia).toBe(10)
})

test('cliente nuevo desde la pantalla de clientes', async ({ page, entrar, request, prefijo }) => {
  await comoAdministrador(page, entrar, request, '/clientes')
  await page.getByRole('button', { name: 'Nuevo cliente' }).click()
  await page.getByLabel('Tipo de documento').selectOption('CC')
  const documento = String(1000000000 + Math.floor(Math.random() * 899999999))
  await page.getByLabel('Número de documento').fill(documento)
  await page.getByLabel('Nombre completo').fill(`Cliente ${prefijo}`)
  await page.getByLabel('Correo electrónico').fill(`${prefijo.toLowerCase()}@cliente.e2e.co`)
  await page.getByLabel('Ciudad').fill('Medellín')
  await page.getByRole('checkbox').filter({ hasText: /autoriz/i }).or(page.getByLabel(/autoriz/i)).first().check()
  await page.getByRole('button', { name: 'Guardar cliente' }).click()
  await page.getByRole('searchbox', { name: 'Buscar cliente' }).fill(documento)
  await page.getByRole('button', { name: 'Buscar', exact: true }).click()
  await expect(page.getByRole('table', { name: 'Clientes' })).toContainText(`Cliente ${prefijo}`)
})

test('usuarios: crea un vendedor y lo desactiva; ya no puede entrar', async ({ page, entrar, request, prefijo }) => {
  const correo = `${prefijo.toLowerCase()}-nuevo@e2e.prueba.co`
  const clave = `Inicial-${prefijo}-9z`
  await comoAdministrador(page, entrar, request, '/usuarios')
  await page.getByRole('link', { name: 'Nuevo usuario' }).click()
  await page.getByLabel('Nombre', { exact: true }).fill(`Vendedor ${prefijo}`)
  await page.getByLabel('Correo', { exact: true }).fill(correo)
  await page.getByLabel('Rol').selectOption('VENDEDOR')
  await page.getByLabel('Contraseña inicial', { exact: true }).fill(clave)
  await page.getByLabel('Repite la contraseña', { exact: true }).fill(clave)
  await page.getByRole('button', { name: 'Crear usuario' }).click()
  await expect(page).toHaveURL(/\/usuarios\/\d+$/)
  expect((await request.post('/api/v1/auth/login', { data: { correo, clave } })).status()).toBe(200)

  // La desactivación se retrasa a propósito: así la prueba solo pasa si espera la respuesta del
  // servidor antes de intentar entrar. Sin `exact`, «Activar» también encaja con «Sí, desactivar»
  // (subcadena, sin mayúsculas), y la espera se cumplía antes de que la cuenta quedara inactiva.
  await page.route('**/api/v1/usuarios/*/desactivar', async (ruta) => {
    await new Promise((listo) => setTimeout(listo, 300))
    await ruta.continue()
  })
  await page.getByRole('button', { name: 'Desactivar', exact: true }).click()
  await page.getByRole('button', { name: 'Sí, desactivar' }).click()
  await expect(page.getByRole('status').filter({ hasText: 'Cuenta desactivada.' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Activar', exact: true })).toBeVisible()
  expect((await request.post('/api/v1/auth/login', { data: { correo, clave } })).status()).toBe(401)
})

test('Mi empresa: edita el teléfono del recibo y lo deja como estaba', async ({ page, entrar, request, api }, info) => {
  // Toca datos de toda la empresa: una sola vez por corrida, para que dos proyectos no se pisen al restaurar.
  test.skip(esMovil(info), 'Cambia un dato compartido; corre solo en escritorio')
  const antes = await api.get('/empresa')
  const telefono = `60${String(Date.now()).slice(-8)}`
  try {
    await comoAdministrador(page, entrar, request, '/empresa')
    const datos = page.getByRole('region', { name: 'Datos de contacto' })
    await datos.getByLabel('Teléfono', { exact: true }).fill(telefono)
    await datos.getByRole('button', { name: 'Guardar cambios' }).click()
    await expect(page.getByRole('status').filter({ hasText: 'Datos guardados.' })).toBeVisible()
    expect((await api.get('/empresa')).telefono).toBe(telefono)
  } finally {
    await api.put('/empresa', {
      nombreComercial: antes.nombreComercial, direccion: antes.direccion, ciudad: antes.ciudad,
      telefono: antes.telefono, correoContacto: antes.correoContacto,
    })
  }
})

// Bytes UTF-8 leídos como CP437/CP850 («ó» → «├│») o como Latin-1 («ó» → «Ã³»).
const MOJIBAKE = /[├┬┼│┤]|Ã[\u0080-\u00BF]|Â[\u0080-\u00BF]/

test('Impuestos lista los impuestos disponibles de la empresa', async ({ page, entrar, request, api }) => {
  const impuestos = await api.get('/empresa/tributacion/impuestos')
  expect(impuestos.length).toBeGreaterThan(0)
  await comoAdministrador(page, entrar, request, '/impuestos')
  const tabla = page.getByRole('table', { name: 'Impuestos disponibles' })
  await expect(tabla).toBeVisible()
  // Uno con el nombre sano: los rotos son H-2 y tienen su propia prueba.
  const sano = impuestos.find((i) => !MOJIBAKE.test(i.nombre))
  await expect(tabla.getByRole('row').filter({ hasText: sano.nombre }).first()).toBeVisible()
})

test('los textos de impuestos se leen bien (sin caracteres rotos)', async ({ page, entrar, request, api }, info) => {
  // H-2 (arreglado en fix/codificacion-aplicar): los nombres de impuestos llegaban con la codificación rota
  // («M├│viles»). Una muestra creada antes de ese arreglo conserva el texto roto: hay que recrearla.
  const impuestos = await api.get('/empresa/tributacion/impuestos')
  const rotos = impuestos.filter((i) => MOJIBAKE.test(`${i.nombre} ${i.fundamento ?? ''}`)).map((i) => i.nombre)
  if (rotos.length) {
    await comoAdministrador(page, entrar, request, '/impuestos')
    await page.getByRole('table', { name: 'Impuestos disponibles' }).waitFor()
    const { capturarHallazgo } = await import('./soporte/pantalla.js')
    await capturarHallazgo(page, info, 'H-2-impuestos-texto-roto')
  }
  expect(rotos, 'impuestos con texto roto').toEqual([])
})

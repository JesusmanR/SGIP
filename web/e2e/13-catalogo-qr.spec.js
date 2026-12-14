import { test, expect, esMovil } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'

/**
 * Grupo 13 · Catálogo QR. Usa SU PROPIA empresa, creada desde la plataforma (como el grupo 12): la empresa
 * nueva está en prueba y rige como Pro; al activarla se acaba la prueba y rige su plan guardado.
 * La página pública se abre en un contexto de navegador SIN sesión.
 */

// PNG de 8 x 8 píxeles, válido para el servidor (que lo decodifica y lo normaliza).
const PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAgAAAAICAIAAABLbSncAAAAEUlEQVR4nGM4ISeHFTEMLQkAkL9BAbKfPiIAAAAASUVORK5CYII=',
  'base64',
)

/** La plataforma da de alta una empresa; devuelve su administrador (ya con su contraseña definitiva) y la ruta de su ficha. */
async function crearEmpresa({ page, entrar, request, prefijo }) {
  const correo = `${prefijo.toLowerCase()}-dueno@e2e.prueba.co`
  const inicial = `Inicial-${prefijo}-7q`
  const clave = `Definitiva-${prefijo}-8w`
  await entrar(page, await Api.entrar(request, CUENTAS.plataforma.correo, CUENTAS.plataforma.clave), '/plataforma/empresas/nueva')
  await page.getByLabel('Tipo de documento').selectOption('NIT')
  await page.getByLabel('Número', { exact: true }).fill(String(800000000 + Math.floor(Math.random() * 99999999)))
  await page.getByLabel('Razón social').fill(`Tienda ${prefijo} SAS`)
  await page.getByLabel('Nombre del administrador').fill(`Dueño ${prefijo}`)
  await page.getByLabel('Correo del administrador').fill(correo)
  await page.getByLabel('Contraseña inicial', { exact: true }).fill(inicial)
  await page.getByLabel('Repite la contraseña', { exact: true }).fill(inicial)
  await page.getByRole('button', { name: 'Dar de alta' }).click()
  await expect(page).toHaveURL(/\/plataforma\/empresas\/\d+$/)
  await expect(page.locator('main')).toContainText('En prueba')
  const ficha = new URL(page.url()).pathname

  const primera = await Api.entrar(request, correo, inicial)
  await new Api(request, primera.token).post('/auth/clave', { claveActual: inicial, claveNueva: clave })
  return { ficha, sesion: await Api.entrar(request, correo, clave) }
}

/** Deja en la empresa lo mínimo para que su catálogo público exista: un logo y un producto con imagen. */
async function prepararCatalogo(request, sesion, prefijo) {
  const api = new Api(request, sesion.token)
  const cabecera = { Authorization: `Bearer ${sesion.token}` }
  const subir = async (ruta) => {
    const r = await request.post(`/api/v1${ruta}`, {
      headers: cabecera, multipart: { archivo: { name: 'imagen.png', mimeType: 'image/png', buffer: PNG } },
    })
    if (!r.ok()) throw new Error(`POST ${ruta} respondió ${r.status()}: ${await r.text()}`)
  }
  await subir('/empresa/logo')
  const categoria = await api.crearCategoria(prefijo)
  const proveedor = await api.crearProveedor(prefijo)
  const nombres = [`Tornillo ${prefijo}`, `Tuerca ${prefijo}`, `Arandela${prefijo}${'X'.repeat(60 - prefijo.length - 8)}`]
  for (const [i, nombre] of nombres.entries()) {
    const producto = await api.crearProducto({
      categoriaId: categoria.id, proveedorId: proveedor.id, codigo: `${prefijo}-Q${i + 1}`, nombre,
    })
    await subir(`/productos/${producto.productoId}/imagenes`)
  }
  return { nombre: nombres[0], nombreLargo: nombres[2] }
}

/** Publica desde la pantalla del administrador y devuelve el enlace que muestra. */
async function publicar(page) {
  await page.goto('/catalogo-qr')
  await page.getByRole('button', { name: 'Publicar catálogo' }).click()
  const enlace = page.locator('.catalogo-qr-enlace')
  await expect(enlace).toContainText('/c/')
  return (await enlace.textContent()).trim()
}

/** Contexto de navegador sin sesión (sin cookie ni sessionStorage de nadie). */
function sinSesion(browser, baseURL, extra = {}) {
  return browser.newContext({ baseURL, locale: 'es-CO', ...extra })
}

test('el administrador publica su catálogo, un cliente lo abre sin sesión (también en 390 px) y el enlace nuevo reemplaza al viejo', async ({
  page, browser, baseURL, entrar, request, prefijo,
}, info) => {
  test.skip(esMovil(info), 'El flujo de plataforma se recorre en escritorio')
  const { sesion } = await crearEmpresa({ page, entrar, request, prefijo })
  const { nombre, nombreLargo } = await prepararCatalogo(request, sesion, prefijo)

  // 1. La empresa en prueba rige como Pro: su administrador publica.
  await entrar(page, sesion, '/panel')
  const enlace = await publicar(page)
  await expect(page.getByRole('button', { name: 'Dejar de publicar' })).toBeVisible()

  // 2. Un cliente abre el enlace sin sesión y ve el producto.
  const cliente = await sinSesion(browser, baseURL)
  try {
    const publica = await cliente.newPage()
    await publica.goto(enlace)
    await expect(publica.getByRole('heading', { level: 1, name: `Tienda ${prefijo} SAS` })).toBeVisible()
    const tarjeta = publica.getByText(nombre)
    await expect(tarjeta).toBeVisible()
    await expect(publica.getByText('Disponible', { exact: true }).first()).toBeVisible()
    await expect(publica.getByText('Catálogo hecho con SGIP')).toBeVisible()

    // 3. Al cambiar el enlace, el viejo ya no está disponible y el nuevo funciona.
    await page.getByRole('button', { name: 'Cambiar enlace' }).click()
    await page.getByRole('button', { name: 'Sí, cambiar el enlace' }).click()
    await expect(page.locator('.catalogo-qr-enlace')).not.toHaveText(enlace)
    const nuevo = (await page.locator('.catalogo-qr-enlace').textContent()).trim()
    expect(nuevo).not.toBe(enlace)

    await publica.goto(enlace)
    await expect(publica.getByText('Este catálogo no está disponible')).toBeVisible()
    await publica.goto(nuevo)
    await expect(publica.getByText(nombre)).toBeVisible()

    // Un teléfono de 390 px: tres productos, uno con un nombre largo sin espacios, sin desborde horizontal.
    const telefono = await sinSesion(browser, baseURL, {
      viewport: { width: 390, height: 844 }, deviceScaleFactor: 3, isMobile: true, hasTouch: true,
    })
    try {
      const movil = await telefono.newPage()
      await movil.goto(nuevo)
      await expect(movil.getByText(nombreLargo)).toBeVisible()
      await expect(movil.getByText(nombre)).toBeVisible()
      const { ancho, visible } = await movil.evaluate(() => ({
        ancho: document.documentElement.scrollWidth, visible: window.innerWidth,
      }))
      expect(ancho, `scrollWidth ${ancho} contra ${visible}`).toBeLessThanOrEqual(visible)
    } finally {
      await telefono.close()
    }
  } finally {
    await cliente.close()
  }
})

test('al terminar la prueba y bajar a Crece, el catálogo público deja de estar disponible', async ({
  page, browser, baseURL, entrar, request, prefijo,
}, info) => {
  test.skip(esMovil(info), 'El flujo de plataforma se recorre en escritorio')
  const { ficha, sesion } = await crearEmpresa({ page, entrar, request, prefijo })
  const { nombre } = await prepararCatalogo(request, sesion, prefijo)
  await entrar(page, sesion, '/panel')
  const enlace = await publicar(page)

  const cliente = await sinSesion(browser, baseURL)
  try {
    const publica = await cliente.newPage()
    await publica.goto(enlace)
    await expect(publica.getByText(nombre)).toBeVisible()

    // 4. La plataforma desactiva y activa la empresa (termina la prueba) y le asigna Crece.
    await entrar(page, await Api.entrar(request, CUENTAS.plataforma.correo, CUENTAS.plataforma.clave), ficha)
    const activar = page.getByRole('button', { name: 'Activar', exact: true })
    if (!(await activar.isVisible())) {
      await page.getByRole('button', { name: 'Desactivar', exact: true }).click()
      await page.getByRole('button', { name: 'Sí, desactivar' }).click()
      await expect(page.getByText('Empresa desactivada.')).toBeVisible()
    }
    await activar.click()
    await page.getByRole('button', { name: 'Sí, activar' }).click()
    await expect(page.getByText('Empresa activada.')).toBeVisible()
    await page.getByLabel('Plan nuevo').selectOption({ label: 'Crece' })
    await page.getByRole('button', { name: 'Cambiar plan' }).click()
    await expect(page.getByText('Plan cambiado a Crece.')).toBeVisible()

    // El catálogo público ya no está disponible y el administrador ve la pantalla del plan.
    await publica.goto(enlace)
    await expect(publica.getByText('Este catálogo no está disponible')).toBeVisible()
    await entrar(page, await Api.entrar(request, `${prefijo.toLowerCase()}-dueno@e2e.prueba.co`, `Definitiva-${prefijo}-8w`), '/catalogo-qr')
    await expect(page.getByRole('heading', { level: 1, name: 'Disponible en el plan Pro' })).toBeVisible()
  } finally {
    await cliente.close()
  }
})

test('el código QR del cartel codifica el enlace del catálogo', async ({ page, entrar, request, prefijo }, info) => {
  test.skip(esMovil(info), 'El flujo de plataforma se recorre en escritorio')
  // Solo Chrome con BarcodeDetector (no está en Chrome de Windows): Vitest ya cubre el contenido del QR.
  await page.goto('/acceso')
  const hay = await page.evaluate(() => 'BarcodeDetector' in window)
  if (!hay) {
    info.annotations.push({ type: 'omitido', description: 'BarcodeDetector no existe en este navegador; el contenido del QR lo cubre Vitest' })
    test.skip(true, 'BarcodeDetector no existe en este navegador')
  }
  const { sesion } = await crearEmpresa({ page, entrar, request, prefijo })
  await entrar(page, sesion, '/panel')
  const enlace = await publicar(page)
  const leido = await page.evaluate(async () => {
    const original = document.querySelector('svg.codigo-qr')
    // Un SVG suelto no hereda las hojas de estilo ni resuelve var(--qr-*): se copia el relleno ya calculado.
    const svg = original.cloneNode(true)
    for (const sel of ['.codigo-qr-fondo', '.codigo-qr-tinta']) {
      svg.querySelector(sel).setAttribute('fill', getComputedStyle(original.querySelector(sel)).fill)
    }
    const url = URL.createObjectURL(new Blob([new XMLSerializer().serializeToString(svg)], { type: 'image/svg+xml' }))
    const img = new Image()
    img.src = url
    await img.decode()
    const lienzo = new OffscreenCanvas(560, 560)
    const ctx = lienzo.getContext('2d')
    ctx.fillStyle = '#fff'
    ctx.fillRect(0, 0, 560, 560)
    ctx.drawImage(img, 0, 0, 560, 560)
    const codigos = await new window.BarcodeDetector({ formats: ['qr_code'] }).detect(await createImageBitmap(lienzo))
    return codigos[0]?.rawValue ?? null
  })
  expect(leido).toBe(enlace)
})

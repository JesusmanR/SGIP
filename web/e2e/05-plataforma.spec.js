import { test, expect } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'

/**
 * Grupo 5 · Plataforma. Solo se cambia el estado de la empresa que crea la
 * propia prueba; la UVT no se toca (un valor fijado no se puede borrar y
 * cambiaría los topes de IVA de todas las tiendas): se recorre su pantalla y
 * su validación sin guardar.
 */

async function comoPlataforma(page, entrar, request, ruta) {
  await entrar(page, await Api.entrar(request, CUENTAS.plataforma.correo, CUENTAS.plataforma.clave), ruta)
}

test('alta de empresa, su acceso, desactivarla y activarla', async ({ page, entrar, request, prefijo }) => {
  const razonSocial = `Tienda ${prefijo} SAS`
  const nit = String(800000000 + Math.floor(Math.random() * 99999999))
  const correo = `${prefijo.toLowerCase()}-dueno@e2e.prueba.co`
  const clave = `Inicial-${prefijo}-7q`
  await comoPlataforma(page, entrar, request, '/plataforma/empresas')
  await page.getByRole('link', { name: /Nueva empresa|Dar de alta/ }).first().click()
  await expect(page.getByRole('heading', { level: 1, name: 'Nueva empresa' })).toBeVisible()
  await page.getByLabel('Tipo de documento').selectOption('NIT')
  await page.getByLabel('Número', { exact: true }).fill(nit)
  await page.getByLabel('Razón social').fill(razonSocial)
  await page.getByLabel('Ciudad (opcional)').fill('Cali')
  await page.getByLabel('Nombre del administrador').fill(`Dueño ${prefijo}`)
  await page.getByLabel('Correo del administrador').fill(correo)
  await page.getByLabel('Contraseña inicial', { exact: true }).fill(clave)
  await page.getByLabel('Repite la contraseña', { exact: true }).fill(clave)
  await page.getByRole('button', { name: 'Dar de alta' }).click()

  await expect(page).toHaveURL(/\/plataforma\/empresas\/\d+$/)
  await expect(page.getByRole('heading', { level: 1 })).toContainText(razonSocial)
  await expect(page.locator('main')).toContainText('En prueba')
  await expect(page.getByRole('table', { name: 'Usuarios de la empresa' })).toContainText(correo)

  // Su administrador entra y lo primero es cambiar la contraseña inicial.
  const primera = await Api.entrar(request, correo, clave)
  expect(primera.debeCambiarClave).toBe(true)

  await page.getByRole('button', { name: 'Desactivar', exact: true }).click()
  await page.getByRole('button', { name: 'Sí, desactivar' }).click()
  await expect(page.getByText('Empresa desactivada.')).toBeVisible()
  await expect(page.locator('main')).toContainText('Desactivada')
  // Desactivada, su gente entra pero solo consulta.
  const dueno = await Api.entrar(request, correo, clave)
  const nuevo = `Definitiva-${prefijo}-8w`
  await new Api(request, dueno.token).post('/auth/clave', { claveActual: clave, claveNueva: nuevo })
  const sesion = await Api.entrar(request, correo, nuevo)
  const r = await request.post('/api/v1/categorias', {
    headers: { Authorization: `Bearer ${sesion.token}` }, data: { nombre: `Cat ${prefijo}`, descripcion: 'x' },
  })
  expect(r.status(), 'una empresa desactivada no registra cambios').toBe(403)

  await page.getByRole('button', { name: 'Activar', exact: true }).click()
  await page.getByRole('button', { name: 'Sí, activar' }).click()
  await expect(page.getByText('Empresa activada.')).toBeVisible()
  const r2 = await request.post('/api/v1/categorias', {
    headers: { Authorization: `Bearer ${sesion.token}` }, data: { nombre: `Cat ${prefijo}`, descripcion: 'x' },
  })
  expect(r2.status()).toBe(201)
})

test('datos tributarios: la UVT del año está y el formulario valida sin guardar', async ({ page, entrar, request }) => {
  await comoPlataforma(page, entrar, request, '/plataforma/tributario')
  await expect(page.getByRole('heading', { level: 1, name: 'Datos tributarios' })).toBeVisible()
  const anio = new Date().toLocaleDateString('en-CA', { timeZone: 'America/Bogota' }).slice(0, 4)
  const tabla = page.getByRole('table', { name: 'UVT por año' })
  await expect(tabla).toBeVisible()
  await expect(tabla.getByRole('row').filter({ hasText: anio })).toBeVisible()

  const formulario = page.getByRole('form', { name: 'Fijar la UVT de un año' })
    .or(page.getByRole('region', { name: 'Fijar la UVT de un año' })).or(page.locator('[aria-label="Fijar la UVT de un año"]')).first()
  if (!(await formulario.isVisible())) await page.getByRole('button', { name: /Fijar|Nueva UVT|Agregar/ }).first().click()
  await formulario.getByLabel('Valor de la UVT (en pesos)').fill('-5')
  await formulario.getByRole('button', { name: /Guardar|Fijar/ }).first().click()
  // El valor negativo no se acepta y la tabla sigue igual.
  await expect(formulario.locator('[aria-invalid="true"]').or(page.locator('.aviso-estado--peligro')).first()).toBeVisible()
})

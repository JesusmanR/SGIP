import { test, expect, esMovil } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'

/**
 * Grupo 12 · Planes y límites. Usa SU PROPIA empresa (nunca la de la muestra: otras pruebas corren a la
 * vez con ella y cambiarle el plan las rompería). Se da de alta en la plataforma y se activa para que
 * termine la prueba (una empresa en prueba usa todo el plan Pro): así rige el plan guardado.
 */
test('la plataforma baja una empresa a Emprende; su administrador ve lo cerrado y pide Crece', async ({ page, entrar, request, prefijo }, info) => {
  test.skip(esMovil(info), 'El flujo de plataforma se recorre en escritorio')
  const razonSocial = `Tienda ${prefijo} SAS`
  const nit = String(800000000 + Math.floor(Math.random() * 99999999))
  const correo = `${prefijo.toLowerCase()}-dueno@e2e.prueba.co`
  const inicial = `Inicial-${prefijo}-7q`
  const clave = `Definitiva-${prefijo}-8w`

  // 1. La plataforma da de alta la empresa y la activa (termina la prueba).
  await entrar(page, await Api.entrar(request, CUENTAS.plataforma.correo, CUENTAS.plataforma.clave), '/plataforma/empresas/nueva')
  await page.getByLabel('Tipo de documento').selectOption('NIT')
  await page.getByLabel('Número', { exact: true }).fill(nit)
  await page.getByLabel('Razón social').fill(razonSocial)
  await page.getByLabel('Nombre del administrador').fill(`Dueño ${prefijo}`)
  await page.getByLabel('Correo del administrador').fill(correo)
  await page.getByLabel('Contraseña inicial', { exact: true }).fill(inicial)
  await page.getByLabel('Repite la contraseña', { exact: true }).fill(inicial)
  await page.getByRole('button', { name: 'Dar de alta' }).click()
  await expect(page).toHaveURL(/\/plataforma\/empresas\/\d+$/)
  await expect(page.locator('main')).toContainText('En prueba')

  // Activarla exige haberla desactivado antes: la acción «Activar» solo aparece si no está activa.
  const activar = page.getByRole('button', { name: 'Activar', exact: true })
  if (!(await activar.isVisible())) {
    await page.getByRole('button', { name: 'Desactivar', exact: true }).click()
    await page.getByRole('button', { name: 'Sí, desactivar' }).click()
    await expect(page.getByText('Empresa desactivada.')).toBeVisible()
  }
  await activar.click()
  // Con qué plan queda, a la vista antes de confirmar: el que tiene, porque la empresa no pidió ninguno.
  await expect(page.getByRole('combobox', { name: 'Plan', exact: true })).toHaveValue('EMPRENDE')
  await page.getByRole('button', { name: 'Sí, activar' }).click()
  await expect(page.getByText('Empresa activada.')).toBeVisible()

  // 2. Le cambia el plan con su motivo. Una empresa nueva ya nace en Emprende y el formulario no deja
  // «cambiar» al mismo plan: primero Crece y luego Emprende (así se ven los dos cambios).
  await page.getByLabel('Plan nuevo').selectOption({ label: 'Crece' })
  await page.getByRole('button', { name: 'Cambiar plan' }).click()
  await expect(page.getByText('Plan cambiado a Crece.')).toBeVisible()
  await page.getByLabel('Plan nuevo').selectOption({ label: 'Emprende' })
  await page.getByLabel('Motivo del cambio (opcional)').fill('Prueba e2e de planes')
  await page.getByRole('button', { name: 'Cambiar plan' }).click()
  await expect(page.getByText('Plan cambiado a Emprende.')).toBeVisible()

  // 3. Su administrador (con la contraseña ya definitiva) ve lo que Emprende no incluye.
  const primera = await Api.entrar(request, correo, inicial)
  await new Api(request, primera.token).post('/auth/clave', { claveActual: inicial, claveNueva: clave })
  await entrar(page, await Api.entrar(request, correo, clave), '/panel')

  await expect(page.getByText('Plan Emprende')).toBeVisible()
  const menu = page.getByRole('navigation', { name: 'Principal' })
  await expect(menu.getByRole('link', { name: /Importar precios/ })).toContainText('no incluida en tu plan')
  await menu.getByRole('link', { name: /Importar precios/ }).click()
  await expect(page).toHaveURL(/\/importar/)
  await expect(page.getByRole('heading', { level: 1, name: 'Disponible en el plan Crece' })).toBeVisible()

  // 4. Mi plan: plan actual y solicitud de Crece.
  await page.goto('/mi-plan')
  await expect(page.getByText('Tu plan actual es Emprende.')).toBeVisible()
  await page.getByRole('button', { name: 'Solicitar este plan (plan Crece)' }).click()
  await expect(page.getByText(/Solicitaste el plan Crece/)).toBeVisible()

  // 5. La plataforma ve la solicitud en la lista de empresas.
  await entrar(page, await Api.entrar(request, CUENTAS.plataforma.correo, CUENTAS.plataforma.clave), '/plataforma/empresas')
  const fila = page.getByRole('row').filter({ hasText: razonSocial })
  await expect(fila).toContainText('Solicitó Crece')
})

import { test, expect } from './soporte/fixtures.js'
import { CUENTAS } from './soporte/cuentas.js'
import { abrirMenu } from './soporte/pantalla.js'

/** Grupo 1 · Acceso: entrar con cada rol, clave mala, salir y recuperar la contraseña. */

async function entrarPorFormulario(page, correo, clave) {
  await page.goto('/acceso')
  await page.getByLabel('Correo').fill(correo)
  await page.getByLabel('Contraseña', { exact: true }).fill(clave)
  await page.getByRole('button', { name: 'Iniciar sesión' }).click()
}

const ROLES = [
  { rol: 'administrador', inicio: '/panel', titulo: /^Buen(os días|as tardes|as noches)/ },
  { rol: 'vendedor', inicio: '/caja', titulo: 'Caja' },
  { rol: 'plataforma', inicio: '/plataforma/empresas', titulo: /Empresas/ },
]

for (const { rol, inicio, titulo } of ROLES) {
  test(`entra como ${rol} y llega a su pantalla de inicio`, async ({ page }) => {
    await entrarPorFormulario(page, CUENTAS[rol].correo, CUENTAS[rol].clave)
    await expect(page).toHaveURL(new RegExp(`${inicio}$`))
    await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible()
  })
}

test('con la clave mala no entra y lo dice sin revelar si el correo existe', async ({ page, api, prefijo }) => {
  // Con un usuario propio: equivocarse con las cuentas de la muestra podría bloquearlas para el resto.
  const usuario = await api.crearUsuario(prefijo)
  await entrarPorFormulario(page, usuario.correo, 'Clave-Equivocada-99')
  const aviso = page.getByRole('alert').or(page.locator('.aviso-estado--peligro'))
  await expect(aviso.first()).toBeVisible()
  const conCorreoReal = await aviso.first().innerText()

  await entrarPorFormulario(page, `nadie-${prefijo.toLowerCase()}@e2e.prueba.co`, 'Clave-Equivocada-99')
  await expect(aviso.first()).toBeVisible()
  expect(await aviso.first().innerText()).toBe(conCorreoReal)
  await expect(page).toHaveURL(/\/acceso$/)
})

test('salir cierra la sesión y las pantallas vuelven a pedir acceso', async ({ page }) => {
  await entrarPorFormulario(page, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
  await expect(page).toHaveURL(/\/caja$/)
  await abrirMenu(page)
  await page.getByRole('button', { name: 'Salir' }).click()
  await expect(page).toHaveURL(/\/acceso$/)
  await page.goto('/caja')
  await expect(page).toHaveURL(/\/acceso$/)
})

test('tras entrar por la pantalla el token no está al alcance de la página: va en una cookie httpOnly', async ({ page, context }) => {
  await entrarPorFormulario(page, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
  await expect(page).toHaveURL(/\/caja$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Caja' })).toBeVisible()

  const cookie = (await context.cookies()).find((c) => c.name === 'sgip_sesion')
  expect(cookie, 'el ingreso deja la cookie de sesión').toBeDefined()
  expect(cookie.httpOnly).toBe(true)
  expect(cookie.sameSite).toBe('Strict')
  expect(cookie.path).toBe('/api')

  const guardada = await page.evaluate(() => sessionStorage.getItem('sgip.sesion'))
  expect(guardada).not.toBeNull()
  expect(Object.keys(JSON.parse(guardada))).not.toContain('token')
  expect(guardada).not.toContain(cookie.value)
  expect(await page.evaluate(() => document.cookie)).not.toContain('sgip_sesion')
})

test('salir y volver «atrás» no deja ver datos de la sesión cerrada', async ({ page, context }) => {
  await entrarPorFormulario(page, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
  await expect(page).toHaveURL(/\/caja$/)
  await abrirMenu(page)
  await page.getByRole('button', { name: 'Salir' }).click()
  await expect(page).toHaveURL(/\/acceso$/)
  // El servidor borró la cookie al salir.
  expect((await context.cookies()).some((c) => c.name === 'sgip_sesion' && c.value !== '')).toBe(false)

  // «Atrás» no muestra la Caja (salir reemplaza la entrada del historial), y volver a pedirla lleva al acceso.
  await page.goBack()
  await expect(page.getByRole('heading', { level: 1, name: 'Caja' })).toHaveCount(0)
  await page.goto('/caja')
  await expect(page).toHaveURL(/\/acceso$/)
})

test('un segundo ingreso en otra pestaña del mismo navegador saca a la primera al acceso en su siguiente acción', async ({ page, context, api, prefijo }) => {
  const otro = await api.crearUsuario(prefijo)
  await entrarPorFormulario(page, CUENTAS.vendedor.correo, CUENTAS.vendedor.clave)
  await expect(page).toHaveURL(/\/caja$/)

  // Misma cookie para las dos pestañas: el último ingreso manda.
  const segunda = await context.newPage()
  await entrarPorFormulario(segunda, otro.correo, otro.clave)
  await expect(segunda).toHaveURL(/\/caja$/)

  // La primera aún guarda al usuario anterior: su siguiente petición lleva otro X-SGIP-Usuario que la cookie y recibe 401.
  // Como con una sesión vencida, la pantalla lo dice, borra la sesión local y el siguiente paso lleva al acceso.
  await page.reload()
  await expect(page.getByText('La sesión expiró. Vuelve a entrar.')).toBeVisible()
  expect(await page.evaluate(() => sessionStorage.getItem('sgip.sesion'))).toBeNull()
  await page.goto('/catalogo')
  await expect(page).toHaveURL(/\/acceso$/)
})

test('«¿Olvidaste tu contraseña?» pide el código y llega al paso de la contraseña nueva', async ({ page, api, prefijo }) => {
  const usuario = await api.crearUsuario(prefijo)
  await page.goto('/acceso')
  await page.getByRole('link', { name: '¿Olvidaste tu contraseña?' }).click()
  await expect(page.getByRole('heading', { name: 'Recupera tu contraseña' })).toBeVisible()
  await page.getByLabel('Correo').fill(usuario.correo)
  await page.getByRole('button', { name: 'Enviar código' }).click()
  // Sin correo real el código no llega; hasta aquí se puede recorrer.
  await expect(page.getByRole('heading', { name: 'Elige tu contraseña nueva' })).toBeVisible()
  await page.getByLabel('Código de 6 dígitos').fill('000000')
  await page.getByLabel('Contraseña nueva', { exact: true }).fill('Otra-Clave-Larga-2026')
  await page.getByLabel('Repite la contraseña nueva').fill('Otra-Clave-Larga-2026')
  await page.getByRole('button', { name: 'Cambiar contraseña' }).click()
  // Un código inventado se rechaza con un mensaje y la contraseña de antes sigue sirviendo.
  await expect(page.locator('.aviso-estado--peligro').first()).toBeVisible()
  await entrarPorFormulario(page, usuario.correo, usuario.clave)
  await expect(page).toHaveURL(/\/caja$/)
})

test('cinco claves malas bloquean la cuenta; el administrador la desbloquea', async ({ page, api, prefijo, request }) => {
  const usuario = await api.crearUsuario(prefijo)
  for (let i = 0; i < 5; i += 1) {
    await request.post('/api/v1/auth/login', { data: { correo: usuario.correo, clave: `Mala-${i}-xxxxxxxx` } })
  }
  // Bloqueada, ni con la clave buena entra; el mensaje es el mismo de siempre (no confirma nada).
  await entrarPorFormulario(page, usuario.correo, usuario.clave)
  await expect(page.locator('.aviso-estado--peligro').first()).toBeVisible()
  await expect(page).toHaveURL(/\/acceso$/)
  expect((await api.get(`/usuarios/${usuario.usuarioId}`)).bloqueado).toBe(true)

  await api.post(`/usuarios/${usuario.usuarioId}/desbloquear`)
  await entrarPorFormulario(page, usuario.correo, usuario.clave)
  await expect(page).toHaveURL(/\/caja$/)
})

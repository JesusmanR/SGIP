import { test, expect, esMovil } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { sinDesbordeHorizontal } from './soporte/pantalla.js'

/**
 * Grupo 14 · El registro propio: una persona crea la cuenta de su negocio desde la landing y queda en su panel.
 *
 * El servidor admite 10 registros por hora y por dirección, y toda la suite sale de la misma: en cada corrida
 * llega UN solo registro, el del recorrido de escritorio. Por eso cada prueba cuenta los que manda y no se
 * reintenta, aunque la suite se lance con reintentos.
 */
test.describe.configure({ retries: 0 })

const REGISTRO = '/api/v1/auth/registro'
const esRegistro = (peticion) => peticion.method() === 'POST' && new URL(peticion.url()).pathname === REGISTRO

/** Los registros que la página manda al servidor desde ahora. */
function contarRegistros(page) {
  const enviados = []
  page.on('request', (peticion) => { if (esRegistro(peticion)) enviados.push(peticion) })
  return enviados
}

test('desde la landing: crea su cuenta, llega al panel, crea a su vendedor y elige plan', async ({ page, request, prefijo }, info) => {
  test.skip(esMovil(info), 'Un solo registro por corrida: el recorrido completo va en escritorio')
  const registros = contarRegistros(page)
  const clave = `Propia-${prefijo}-5t`
  const negocio = {
    // Catorce dígitos: los documentos de las demás pruebas y de la semilla tienen nueve.
    nit: `7${Date.now()}`,
    correo: `${prefijo.toLowerCase()}-registro@e2e.prueba.co`,
  }
  const vendedor = { correo: `${prefijo.toLowerCase()}-registro-ven@e2e.prueba.co`, clave: `Inicial-${prefijo}-6y` }

  // 1. De la landing al registro.
  await page.goto('/')
  await page.getByRole('link', { name: /^Comenzar gratis/ }).first().click()
  await expect(page).toHaveURL(/\/registro$/)
  await expect(page.getByRole('heading', { level: 1, name: 'Crea tu cuenta gratis' })).toBeVisible()

  // 2. Los datos del negocio y de la cuenta. Ciudad y teléfono son opcionales: el teléfono queda en blanco.
  await page.getByLabel('Nombre del negocio').fill(`Tienda ${prefijo}`)
  await page.getByLabel('Documento', { exact: true }).selectOption('NIT')
  await page.getByLabel('Número', { exact: true }).fill(negocio.nit)
  await page.getByLabel('Ciudad (opcional)').fill('Cali')
  await page.getByLabel('Tu nombre').fill(`Dueño ${prefijo}`)
  await page.getByLabel('Correo', { exact: true }).fill(negocio.correo)
  await page.getByLabel('Contraseña', { exact: true }).fill(clave)
  await page.getByLabel('Repite la contraseña', { exact: true }).fill(clave)
  await page.getByRole('checkbox', { name: /^Acepto los términos de uso/ }).check()
  const llegada = page.waitForResponse((r) => esRegistro(r.request()))
  await page.getByRole('button', { name: 'Crear mi cuenta' }).click()
  // El código a la vista: un 429 (la suite se corrió muchas veces en la última hora) no se confunde con otra falla.
  expect((await llegada).status()).toBe(201)

  // 3. Queda dentro de su panel, con la bienvenida y sus dos primeros pasos.
  await expect(page).toHaveURL(/\/panel$/)
  const bienvenida = page.getByRole('region', { name: 'Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.' })
  await expect(bienvenida).toBeVisible()
  await bienvenida.getByRole('link', { name: 'Crea a tus vendedores' }).click()

  // 4. Crea a su vendedor, que entra y tiene la contraseña inicial por cambiar.
  await expect(page).toHaveURL(/\/usuarios$/)
  await page.getByRole('link', { name: 'Nuevo usuario' }).click()
  await page.getByLabel('Nombre', { exact: true }).fill(`Vendedor ${prefijo}`)
  await page.getByLabel('Correo', { exact: true }).fill(vendedor.correo)
  await page.getByLabel('Rol').selectOption('VENDEDOR')
  await page.getByLabel('Contraseña inicial', { exact: true }).fill(vendedor.clave)
  await page.getByLabel('Repite la contraseña', { exact: true }).fill(vendedor.clave)
  await page.getByRole('button', { name: 'Crear usuario' }).click()
  await expect(page).toHaveURL(/\/usuarios\/\d+$/)
  expect((await Api.entrar(request, vendedor.correo, vendedor.clave)).debeCambiarClave).toBe(true)

  // 5. La insignia de la prueba lo lleva a «Mi plan». Nació con Emprende guardado y aun así puede elegirlo.
  await page.getByRole('link', { name: /Elige tu plan/ }).click()
  await expect(page).toHaveURL(/\/mi-plan$/)
  await page.getByRole('button', { name: 'Elegir este plan (plan Emprende)' }).click()
  await expect(page.getByText(/Elegiste el plan Emprende el .+\. Te escribiremos para el pago y activarlo\./)).toBeVisible()
  // Al recargar, lo que se ve es lo que guardó el servidor; y la sesión sigue: vive en su cookie.
  await page.reload()
  await expect(page.getByRole('article', { name: 'Plan Emprende' })).toContainText('Plan elegido')

  expect(registros).toHaveLength(1)
})

test('en el celular: el formulario vacío lleva al primer error, sin desbordarse ni llamar al servidor', async ({ page }, info) => {
  test.skip(!esMovil(info), 'Es la revisión en pantalla de teléfono')
  const registros = contarRegistros(page)
  await page.goto('/registro')
  await expect(page.getByRole('heading', { level: 1, name: 'Crea tu cuenta gratis' })).toBeVisible()
  await sinDesbordeHorizontal(page)

  await page.getByRole('button', { name: 'Crear mi cuenta' }).click()
  const primero = page.getByLabel('Nombre del negocio')
  await expect(primero).toBeFocused()
  await expect(primero).toHaveAttribute('aria-invalid', 'true')
  await expect(page.getByText('Escribe el nombre del negocio.')).toBeInViewport()
  await expect(page.getByText('Para crear tu cuenta tienes que aceptar los términos.')).toBeVisible()
  // Otra vez con todos los errores a la vista, que es cuando el formulario más ocupa.
  await sinDesbordeHorizontal(page)
  expect(registros).toHaveLength(0)
})

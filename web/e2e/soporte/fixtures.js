import { test as base, expect } from '@playwright/test'
import { Api } from './api.js'

let contador = 0

/**
 * - `prefijo`: único por prueba y corrida (letras y números, corto: va en
 *   códigos, correos y nombres). Todo lo que la prueba crea lo lleva.
 * - `api`: el administrador de la muestra hablando con el backend, para preparar datos.
 * - `entrar(page, sesion)`: deja la pestaña con esa sesión sin pasar por el
 *   formulario de acceso (el acceso tiene sus propias pruebas).
 */
export const test = base.extend({
  // eslint-disable-next-line no-empty-pattern
  prefijo: async ({}, usar, info) => {
    contador += 1
    const sello = `${Date.now().toString(36)}${info.workerIndex.toString(36)}${contador.toString(36)}`
    await usar(`E${sello}`.toUpperCase())
  },
  api: async ({ request }, usar) => {
    await usar(await Api.comoAdministrador(request))
  },
  // eslint-disable-next-line no-empty-pattern
  entrar: async ({}, usar) => {
    await usar(async (page, sesion, ruta) => {
      await page.goto('/acceso')
      await page.evaluate((s) => sessionStorage.setItem('sgip.sesion', s), JSON.stringify(sesion))
      if (ruta) await page.goto(ruta)
    })
  },
})

export { expect }

/** Pesos colombianos como los escribe la pantalla («$ 14.280»), sin depender del espacio que use Intl. */
export function pesos(valor) {
  return new RegExp(`\\$\\s?${Math.round(valor).toLocaleString('es-CO').replace(/\./g, '\\.')}(?!\\d)`)
}

/** Si la prueba corre en el proyecto de pantalla de teléfono. */
export function esMovil(info) {
  return info.project.name.endsWith('-movil')
}

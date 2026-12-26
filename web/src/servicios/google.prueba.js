/**
 * La configuración de Google y la carga de su script. Lo que se cuida: que se pida una sola vez por carga, que sin
 * ID de cliente no se toque nada de Google y que un fallo nunca rompa la pantalla.
 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const SCRIPT = 'https://accounts.google.com/gsi/client'
const scripts = () => document.querySelectorAll(`script[src="${SCRIPT}"]`)

let google
beforeEach(async () => {
  // El estado vive en el módulo: cada prueba parte de una carga nueva.
  vi.resetModules()
  google = await import('./google.js')
  global.fetch = vi.fn()
  delete window.google
  scripts().forEach((s) => s.remove())
})
afterEach(() => {
  delete window.google
  scripts().forEach((s) => s.remove())
})

const responder = (cuerpo, estado = 200) => global.fetch.mockResolvedValue({
  ok: estado >= 200 && estado < 300, status: estado, json: async () => cuerpo,
})

describe('clienteGoogle', () => {
  it('pide la configuración una sola vez por carga', async () => {
    responder({ clienteId: 'id-de-prueba' })
    await expect(google.clienteGoogle()).resolves.toBe('id-de-prueba')
    await expect(google.clienteGoogle()).resolves.toBe('id-de-prueba')
    expect(global.fetch).toHaveBeenCalledTimes(1)
    expect(global.fetch.mock.calls[0][0]).toBe('/api/v1/auth/google')
  })

  it.each([[null], [''], ['   '], [undefined]])('con clienteId %j responde null', async (clienteId) => {
    responder({ clienteId })
    await expect(google.clienteGoogle()).resolves.toBeNull()
  })

  it('si la configuración no llega responde null, sin lanzar, y la próxima vez lo vuelve a intentar', async () => {
    global.fetch.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    await expect(google.clienteGoogle()).resolves.toBeNull()
    responder({ clienteId: 'id-de-prueba' })
    await expect(google.clienteGoogle()).resolves.toBe('id-de-prueba')
    expect(global.fetch).toHaveBeenCalledTimes(2)
  })

  it('un error del servidor también da null', async () => {
    responder({ detail: 'x' }, 500)
    await expect(google.clienteGoogle()).resolves.toBeNull()
  })
})

describe('cargarGoogle', () => {
  it('inyecta el script oficial una sola vez y resuelve cuando carga', async () => {
    const primera = google.cargarGoogle()
    const segunda = google.cargarGoogle()
    expect(scripts()).toHaveLength(1)
    expect(scripts()[0].async).toBe(true)
    window.google = { accounts: { id: {} } }
    scripts()[0].dispatchEvent(new Event('load'))
    await expect(primera).resolves.toBeUndefined()
    await expect(segunda).resolves.toBeUndefined()
    await google.cargarGoogle()
    expect(scripts()).toHaveLength(1)
  })

  it('si Google ya está en la página no inyecta nada', async () => {
    window.google = { accounts: { id: {} } }
    await expect(google.cargarGoogle()).resolves.toBeUndefined()
    expect(scripts()).toHaveLength(0)
  })

  it('rechaza si el script falla, lo quita y deja intentarlo otra vez', async () => {
    const carga = google.cargarGoogle()
    scripts()[0].dispatchEvent(new Event('error'))
    await expect(carga).rejects.toThrow()
    expect(scripts()).toHaveLength(0)
    google.cargarGoogle()
    expect(scripts()).toHaveLength(1)
  })

  it('rechaza si el script carga pero no trae google.accounts.id', async () => {
    const carga = google.cargarGoogle()
    scripts()[0].dispatchEvent(new Event('load'))
    await expect(carga).rejects.toThrow()
  })
})

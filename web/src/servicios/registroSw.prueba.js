/**
 * Registro del service worker: si el navegador lo admite, registra /sw.js para todo el sitio; si no lo
 * admite o el registro falla, la web sigue igual (solo deja un aviso en la consola).
 */
import { afterEach, describe, expect, it, vi } from 'vitest'
import { registrarServiceWorker } from './registroSw.js'

afterEach(() => vi.restoreAllMocks())

describe('registrarServiceWorker', () => {
  it('registra /sw.js con alcance /', async () => {
    const register = vi.fn().mockResolvedValue({})
    await registrarServiceWorker({ serviceWorker: { register } })
    expect(register).toHaveBeenCalledWith('/sw.js', { scope: '/' })
  })

  it('no hace nada sin serviceWorker', async () => {
    await expect(registrarServiceWorker({})).resolves.toBeUndefined()
  })

  it('un fallo al registrar no lanza', async () => {
    const aviso = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const rechaza = vi.fn().mockRejectedValue(new Error('SecurityError'))
    await expect(registrarServiceWorker({ serviceWorker: { register: rechaza } })).resolves.toBeUndefined()
    const lanza = vi.fn(() => {
      throw new Error('InvalidStateError')
    })
    await expect(registrarServiceWorker({ serviceWorker: { register: lanza } })).resolves.toBeUndefined()
    expect(aviso).toHaveBeenCalledTimes(2)
  })
})

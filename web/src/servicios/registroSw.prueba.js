/**
 * Registro del service worker: si el navegador lo admite, registra /sw.js para todo el sitio; si no lo
 * admite o el registro falla, la web sigue igual (solo deja un aviso en la consola).
 */
import { readFileSync } from 'node:fs'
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
    const aviso = vi.spyOn(console, 'warn').mockImplementation(() => {})
    await expect(registrarServiceWorker({})).resolves.toBeUndefined()
    await expect(registrarServiceWorker(null)).resolves.toBeUndefined()
    // Un navegador sin service worker no es un fallo: la consola queda limpia.
    expect(aviso).not.toHaveBeenCalled()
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

  it('main.jsx lo registra cuando la página ya cargó, después de pintar React', () => {
    // A propósito después de createRoot y al evento load: el registro no compite con la primera carga.
    const main = readFileSync('src/main.jsx', 'utf8')
    const pintar = main.indexOf('createRoot(')
    expect(pintar).toBeGreaterThan(-1)
    const yaCargo = main.match(/if \(document\.readyState === 'complete'\) registrarServiceWorker\(\)/)
    const alCargar = main.match(/addEventListener\('load', \(\) => registrarServiceWorker\(\), \{ once: true \}\)/)
    expect(yaCargo, 'si la página ya cargó, registra en el acto').not.toBeNull()
    expect(alCargar, 'si no, registra una sola vez al cargar').not.toBeNull()
    expect(yaCargo.index).toBeGreaterThan(pintar)
  })
})

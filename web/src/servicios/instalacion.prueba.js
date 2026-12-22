import { readFileSync } from 'node:fs'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { capturarInstalacion, instalar, puedeInstalar, suscribirInstalacion } from './instalacion.js'

/** Un `beforeinstallprompt` como el de Chrome: cancelable, con `prompt()` y `userChoice`. */
function eventoInstalar(outcome = 'accepted') {
  const e = new Event('beforeinstallprompt', { cancelable: true })
  e.prompt = vi.fn().mockResolvedValue(undefined)
  e.userChoice = Promise.resolve({ outcome, platform: 'web' })
  return e
}

describe('instalación de la web (beforeinstallprompt)', () => {
  const matchMediaOriginal = window.matchMedia

  beforeEach(() => {
    capturarInstalacion()
    window.dispatchEvent(new Event('appinstalled'))
  })
  afterEach(() => {
    window.matchMedia = matchMediaOriginal
    vi.restoreAllMocks()
  })

  it('guarda el evento y evita el aviso del navegador', () => {
    expect(puedeInstalar()).toBe(false)
    const e = eventoInstalar()
    const evitar = vi.spyOn(e, 'preventDefault')
    window.dispatchEvent(e)
    expect(evitar).toHaveBeenCalled()
    expect(e.defaultPrevented).toBe(true)
    expect(puedeInstalar()).toBe(true)
  })

  it('capturar dos veces no duplica los oyentes', () => {
    capturarInstalacion()
    capturarInstalacion(window)
    const fn = vi.fn()
    const quitar = suscribirInstalacion(fn)
    window.dispatchEvent(eventoInstalar())
    expect(fn).toHaveBeenCalledTimes(1)
    quitar()
  })

  it('instalar usa el evento una sola vez', async () => {
    const e = eventoInstalar('accepted')
    window.dispatchEvent(e)
    const primera = instalar()
    // El evento se descarta antes del primer await: un doble clic no vuelve a llamar prompt().
    expect(puedeInstalar()).toBe(false)
    const segunda = instalar()
    expect(await primera).toBe('accepted')
    expect(await segunda).toBeNull()
    expect(e.prompt).toHaveBeenCalledTimes(1)
  })

  it('devuelve «dismissed» si la persona cierra el diálogo', async () => {
    window.dispatchEvent(eventoInstalar('dismissed'))
    expect(await instalar()).toBe('dismissed')
  })

  it('sin evento guardado, instalar devuelve null', async () => {
    expect(await instalar()).toBeNull()
  })

  it('si prompt() falla, instalar devuelve null y no lanza', async () => {
    const e = eventoInstalar()
    e.prompt = vi.fn().mockRejectedValue(new Error('ya usado'))
    window.dispatchEvent(e)
    expect(await instalar()).toBeNull()
  })

  it('al instalarse descarta el evento', () => {
    window.dispatchEvent(eventoInstalar())
    expect(puedeInstalar()).toBe(true)
    window.dispatchEvent(new Event('appinstalled'))
    expect(puedeInstalar()).toBe(false)
  })

  it('dentro de la app instalada no se ofrece', () => {
    window.dispatchEvent(eventoInstalar())
    window.matchMedia = vi.fn().mockImplementation((consulta) => ({
      matches: consulta === '(display-mode: standalone)',
      media: consulta,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    }))
    expect(puedeInstalar()).toBe(false)
  })

  it('avisa a los suscriptores', async () => {
    const fn = vi.fn()
    const quitar = suscribirInstalacion(fn)
    window.dispatchEvent(eventoInstalar())
    expect(fn).toHaveBeenCalledTimes(1)
    await instalar()
    expect(fn).toHaveBeenCalledTimes(2)
    window.dispatchEvent(new Event('appinstalled'))
    expect(fn).toHaveBeenCalledTimes(3)
    quitar()
    window.dispatchEvent(eventoInstalar())
    expect(fn).toHaveBeenCalledTimes(3)
  })

  it('main.jsx captura el evento antes de pintar React', () => {
    const main = readFileSync('src/main.jsx', 'utf8')
    expect(main.indexOf('capturarInstalacion()')).toBeGreaterThan(-1)
    expect(main.indexOf('capturarInstalacion()')).toBeLessThan(main.indexOf('createRoot('))
  })
})

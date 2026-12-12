import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./api.js', () => ({ imagenAutenticada: vi.fn() }))

import { imagenAutenticada } from './api.js'
import { obtenerLogo } from './logo.js'
import { estadoDelLogo, vaciarLogo } from './logoEnMemoria.js'
import { guardarSesion } from './sesion.js'

const RUTA = '/api/v1/empresa/logo'

/** Una petición que el test resuelve o rechaza cuando quiere. */
function peticionControlada() {
  let resolver
  let rechazar
  const promesa = new Promise((res, rej) => { resolver = res; rechazar = rej })
  imagenAutenticada.mockReturnValueOnce(promesa)
  return { resolver, rechazar }
}

describe('obtenerLogo', () => {
  beforeEach(() => {
    sessionStorage.clear()
    vaciarLogo()
    vi.restoreAllMocks()
    imagenAutenticada.mockReset()
    guardarSesion({ token: 't', usuarioId: 1 })
  })

  it('sin ruta devuelve null y no pide nada', async () => {
    expect(await obtenerLogo(null)).toBeNull()
    expect(imagenAutenticada).not.toHaveBeenCalled()
  })

  it('dos llamadas seguidas hacen una sola petición y dan la misma URL', async () => {
    const p = peticionControlada()
    const a = obtenerLogo(RUTA)
    const b = obtenerLogo(RUTA)
    p.resolver('blob:uno')
    expect(await a).toBe('blob:uno')
    expect(await b).toBe('blob:uno')
    expect(await obtenerLogo(RUTA)).toBe('blob:uno')
    expect(imagenAutenticada).toHaveBeenCalledTimes(1)
  })

  it('un fallo devuelve null y no se guarda: la siguiente llamada vuelve a pedir', async () => {
    const p = peticionControlada()
    const a = obtenerLogo(RUTA)
    p.rechazar(new Error('red'))
    expect(await a).toBeNull()
    expect(estadoDelLogo().promesa).toBeNull()
    imagenAutenticada.mockResolvedValueOnce('blob:dos')
    expect(await obtenerLogo(RUTA)).toBe('blob:dos')
    expect(imagenAutenticada).toHaveBeenCalledTimes(2)
  })

  it('vaciar con la petición en vuelo: resuelve null, revoca la URL tardía y la caché queda vacía', async () => {
    const revocar = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    const p = peticionControlada()
    const a = obtenerLogo(RUTA)
    vaciarLogo()
    p.resolver('blob:tarde')
    expect(await a).toBeNull()
    expect(revocar).toHaveBeenCalledWith('blob:tarde')
    expect(estadoDelLogo()).toMatchObject({ promesa: null, url: null })
  })

  it('con otro usuario en la sesión pide de nuevo y no devuelve la URL anterior', async () => {
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    imagenAutenticada.mockResolvedValueOnce('blob:de-uno')
    expect(await obtenerLogo(RUTA)).toBe('blob:de-uno')
    guardarSesion({ token: 't2', usuarioId: 2 })
    imagenAutenticada.mockResolvedValueOnce('blob:de-dos')
    expect(await obtenerLogo(RUTA)).toBe('blob:de-dos')
    expect(imagenAutenticada).toHaveBeenCalledTimes(2)
  })
})

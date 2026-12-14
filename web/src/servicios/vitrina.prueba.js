/** Cliente de la vitrina pública: fetch propio, sin credenciales ni cabeceras de sesión. */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { CatalogoNoDisponible, portada, productos } from './vitrina.js'
import { guardarSesion, leerSesion } from './sesion.js'

const CLAVE = 'A'.repeat(32)
const json = (cuerpo, estado = 200) => ({ ok: estado < 400, status: estado, json: async () => cuerpo })

describe('cliente de la vitrina', () => {
  beforeEach(() => {
    sessionStorage.clear()
    guardarSesion({ usuarioId: 7, rol: 'ADMINISTRADOR', empresaId: 1 })
    vi.stubGlobal('fetch', vi.fn())
  })
  afterEach(() => vi.unstubAllGlobals())

  it('la portada va sin credenciales ni X-SGIP-Usuario, aun con sesión guardada', async () => {
    fetch.mockResolvedValue(json({ negocio: 'BSP', tieneLogo: false, categorias: [] }))
    await expect(portada(CLAVE)).resolves.toMatchObject({ negocio: 'BSP' })
    const [url, opciones] = fetch.mock.calls[0]
    expect(url).toBe(`/api/v1/publico/catalogos/${CLAVE}`)
    expect(opciones.credentials).toBe('omit')
    const cabeceras = Object.keys(opciones.headers ?? {}).map((c) => c.toLowerCase())
    expect(cabeceras).not.toContain('x-sgip-usuario')
    expect(cabeceras).not.toContain('authorization')
  })

  it('los productos mandan solo los filtros que hay', async () => {
    fetch.mockResolvedValue(json({ elementos: [], total: 0, pagina: 1, tamano: 24 }))
    await productos(CLAVE, { busqueda: 'tubo & cia', categoria: 3, pagina: 2 })
    const url = fetch.mock.calls[0][0]
    expect(url).toContain(`/api/v1/publico/catalogos/${CLAVE}/productos?`)
    expect(url).toContain('busqueda=tubo+%26+cia')
    expect(url).toContain('categoria=3')
    expect(url).toContain('pagina=2')
    expect(fetch.mock.calls[0][1].credentials).toBe('omit')
    await productos(CLAVE, {})
    expect(fetch.mock.calls[1][0]).not.toContain('busqueda')
    expect(fetch.mock.calls[1][0]).not.toContain('categoria')
  })

  it('un 404 lanza CatalogoNoDisponible y no borra la sesión', async () => {
    fetch.mockResolvedValue(json({ title: 'x' }, 404))
    await expect(portada(CLAVE)).rejects.toBeInstanceOf(CatalogoNoDisponible)
    expect(leerSesion()).toMatchObject({ usuarioId: 7 })
  })

  it('un 401 tampoco borra la sesión', async () => {
    fetch.mockResolvedValue(json({}, 401))
    await expect(portada(CLAVE)).rejects.toThrow()
    expect(leerSesion()).toMatchObject({ usuarioId: 7 })
  })

  it('un fallo de red se dice en español y no es «no disponible»', async () => {
    fetch.mockRejectedValue(new TypeError('Failed to fetch'))
    const error = await portada(CLAVE).catch((e) => e)
    expect(error).not.toBeInstanceOf(CatalogoNoDisponible)
    expect(error.message).toBe('No se pudo cargar el catálogo. Intenta de nuevo.')
  })

  it('otro error no es «no disponible»', async () => {
    fetch.mockResolvedValue(json({}, 500))
    const error = await portada(CLAVE).catch((e) => e)
    expect(error).not.toBeInstanceOf(CatalogoNoDisponible)
  })

  it('un 200 con cuerpo que no es JSON se dice en español', async () => {
    fetch.mockResolvedValue({ ok: true, status: 200, json: async () => { throw new SyntaxError('Unexpected token < in JSON') } })
    const error = await portada(CLAVE).catch((e) => e)
    expect(error).not.toBeInstanceOf(CatalogoNoDisponible)
    expect(error.message).toBe('No se pudo cargar el catálogo. Intenta de nuevo.')
  })
})

import { beforeEach, describe, expect, it, vi } from 'vitest'

import { pedir } from './api.js'
import { cambiarActivo, cambiarClave, enlaceDelCatalogo, esOrigenLocal, estadoCatalogo } from './catalogoPublico.js'

vi.mock('./api.js', () => ({ pedir: vi.fn() }))

beforeEach(() => {
  vi.mocked(pedir).mockReset()
  vi.mocked(pedir).mockResolvedValue({ activo: true, clave: 'abc' })
})

describe('servicios/catalogoPublico', () => {
  it('estadoCatalogo hace GET', async () => {
    expect(await estadoCatalogo()).toEqual({ activo: true, clave: 'abc' })
    expect(pedir).toHaveBeenLastCalledWith('/empresa/catalogo-publico')
  })

  it('cambiarActivo hace PUT con {activo}', async () => {
    await cambiarActivo(false)
    expect(pedir).toHaveBeenLastCalledWith('/empresa/catalogo-publico', { method: 'PUT', body: { activo: false } })
  })

  it('cambiarClave hace POST a /clave', async () => {
    await cambiarClave()
    expect(pedir).toHaveBeenLastCalledWith('/empresa/catalogo-publico/clave', { method: 'POST' })
  })

  it('enlaceDelCatalogo arma origen/c/clave', () => {
    expect(enlaceDelCatalogo('k1', 'https://tienda.example')).toBe('https://tienda.example/c/k1')
    expect(enlaceDelCatalogo('k1')).toBe(`${window.location.origin}/c/k1`)
  })

  it.each([
    ['http://localhost:5173', true], ['http://127.0.0.1:5173', true], ['http://[::1]:5173', true],
    ['https://tienda.example', false], ['https://localhost.example.com', false],
  ])('esOrigenLocal(%s) = %s', (origen, esperado) => {
    expect(esOrigenLocal(origen)).toBe(esperado)
  })
})

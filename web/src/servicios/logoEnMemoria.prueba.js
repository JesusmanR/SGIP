import { beforeEach, describe, expect, it, vi } from 'vitest'
import { estadoDelLogo, guardarLogo, vaciarLogo } from './logoEnMemoria.js'

describe('logo en memoria', () => {
  beforeEach(() => { vaciarLogo(); vi.restoreAllMocks() })

  it('guarda y entrega lo guardado', () => {
    const promesa = Promise.resolve('blob:a')
    guardarLogo({ usuarioId: 3, promesa, url: 'blob:a' })
    expect(estadoDelLogo()).toMatchObject({ usuarioId: 3, promesa, url: 'blob:a' })
  })

  it('vaciar sube la generación, revoca la URL guardada y deja la caché vacía', () => {
    const revocar = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    const antes = estadoDelLogo().generacion
    guardarLogo({ usuarioId: 3, promesa: Promise.resolve('blob:a'), url: 'blob:a' })
    vaciarLogo()
    expect(revocar).toHaveBeenCalledWith('blob:a')
    expect(estadoDelLogo()).toMatchObject({ usuarioId: null, promesa: null, url: null })
    expect(estadoDelLogo().generacion).toBe(antes + 1)
  })

  it('vaciar sin URL guardada no revoca nada', () => {
    const revocar = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    vaciarLogo()
    expect(revocar).not.toHaveBeenCalled()
  })
})

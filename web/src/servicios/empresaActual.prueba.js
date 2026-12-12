import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./api.js', () => ({ api: { empresa: vi.fn() } }))

import { api } from './api.js'
import { obtenerEmpresaActual, vaciarEmpresaActual } from './empresaActual.js'
import { borrarSesion } from './sesion.js'

describe('caché de la empresa actual', () => {
  beforeEach(() => {
    vaciarEmpresaActual()
    api.empresa.mockReset()
    api.empresa.mockResolvedValue({ nombreComercial: 'Tornillos SA', razonSocial: 'Tornillos SA S.A.S.', plan: null })
  })

  it('pide /empresa una sola vez por usuario aunque se llame varias veces', async () => {
    const [a, b] = await Promise.all([obtenerEmpresaActual(7), obtenerEmpresaActual(7)])
    await obtenerEmpresaActual(7)
    expect(api.empresa).toHaveBeenCalledTimes(1)
    expect(a).toBe(b)
  })

  it('otro usuario no recibe la empresa del anterior', async () => {
    await obtenerEmpresaActual(7)
    await obtenerEmpresaActual(8)
    expect(api.empresa).toHaveBeenCalledTimes(2)
  })

  it('vaciar obliga a pedir de nuevo', async () => {
    await obtenerEmpresaActual(7)
    vaciarEmpresaActual()
    await obtenerEmpresaActual(7)
    expect(api.empresa).toHaveBeenCalledTimes(2)
  })

  it('un fallo no se guarda: la próxima llamada reintenta', async () => {
    api.empresa.mockRejectedValueOnce(new Error('sin red'))
    await expect(obtenerEmpresaActual(7)).rejects.toThrow('sin red')
    await expect(obtenerEmpresaActual(7)).resolves.toMatchObject({ nombreComercial: 'Tornillos SA' })
    expect(api.empresa).toHaveBeenCalledTimes(2)
  })

  it('cerrar la sesión vacía la caché', async () => {
    await obtenerEmpresaActual(7)
    borrarSesion()
    await obtenerEmpresaActual(7)
    expect(api.empresa).toHaveBeenCalledTimes(2)
  })
})

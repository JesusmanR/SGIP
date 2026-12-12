import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({ api: { empresa: vi.fn() } }))

import { api } from '../servicios/api.js'
import { invalidarEmpresaActual, vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { guardarSesion } from '../servicios/sesion.js'
import { useEmpresaActual } from './useEmpresaActual.js'

describe('useEmpresaActual', () => {
  beforeEach(() => {
    vaciarEmpresaActual()
    sessionStorage.clear()
    guardarSesion({ usuarioId: 3, rol: 'ADMINISTRADOR' })
    api.empresa.mockReset()
    api.empresa.mockResolvedValue({ nombreComercial: 'Tornillos SA', razonSocial: 'Tornillos SA S.A.S.', logoUrl: null, plan: 'Crece' })
  })

  it('entrega la empresa y pide una sola vez aunque se monte dos veces o se remonte', async () => {
    const a = renderHook(() => useEmpresaActual('ADMINISTRADOR'))
    const b = renderHook(() => useEmpresaActual('ADMINISTRADOR'))
    expect(a.result.current.cargando).toBe(true)
    await waitFor(() => expect(a.result.current.empresa?.nombreComercial).toBe('Tornillos SA'))
    await waitFor(() => expect(b.result.current.empresa?.plan).toBe('Crece'))
    a.unmount()
    const c = renderHook(() => useEmpresaActual('ADMINISTRADOR'))
    await waitFor(() => expect(c.result.current.empresa).not.toBeNull())
    expect(api.empresa).toHaveBeenCalledTimes(1)
  })

  it('no pide nada para SUPER_ADMIN', () => {
    const { result } = renderHook(() => useEmpresaActual('SUPER_ADMIN'))
    expect(result.current).toMatchObject({ empresa: null, cargando: false, error: null })
    expect(api.empresa).not.toHaveBeenCalled()
  })

  it('si /empresa falla, devuelve el error y no rompe', async () => {
    api.empresa.mockRejectedValue(new Error('sin red'))
    const { result } = renderHook(() => useEmpresaActual('ADMINISTRADOR'))
    await waitFor(() => expect(result.current.error).toBeTruthy())
    expect(result.current.empresa).toBeNull()
    expect(result.current.cargando).toBe(false)
  })

  it('al refrescar tras un cambio conserva la empresa anterior mientras llega la nueva', async () => {
    const { result } = renderHook(() => useEmpresaActual('ADMINISTRADOR'))
    await waitFor(() => expect(result.current.empresa?.nombreComercial).toBe('Tornillos SA'))
    let entregar
    api.empresa.mockReturnValue(new Promise((r) => { entregar = r }))
    act(() => invalidarEmpresaActual())
    expect(result.current.empresa?.nombreComercial).toBe('Tornillos SA')
    await act(async () => entregar({ nombreComercial: 'Nuevo', razonSocial: 'N', logoUrl: null, plan: null }))
    expect(result.current.empresa?.nombreComercial).toBe('Nuevo')
  })
})

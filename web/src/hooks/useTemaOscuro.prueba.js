import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { useTemaOscuro } from './useTemaOscuro.js'

const raiz = document.documentElement

afterEach(() => {
  raiz.removeAttribute('data-tema')
  vi.restoreAllMocks()
})

describe('useTemaOscuro', () => {
  it('parte del `data-tema` de <html> y lo sigue cuando cambia', async () => {
    raiz.setAttribute('data-tema', 'claro')
    const { result } = renderHook(() => useTemaOscuro())
    expect(result.current).toBe(false)
    act(() => raiz.setAttribute('data-tema', 'oscuro'))
    await waitFor(() => expect(result.current).toBe(true))
    act(() => raiz.setAttribute('data-tema', 'claro'))
    await waitFor(() => expect(result.current).toBe(false))
  })

  it('al desmontar deja de observar', () => {
    const desconectar = vi.spyOn(MutationObserver.prototype, 'disconnect')
    const { unmount } = renderHook(() => useTemaOscuro())
    expect(desconectar).not.toHaveBeenCalled()
    unmount()
    expect(desconectar).toHaveBeenCalled()
  })
})

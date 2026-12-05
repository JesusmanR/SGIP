import { describe, it, expect, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Link, Routes, Route, useLocation, useSearchParams } from 'react-router'

function Ubicacion() {
  const ubicacion = useLocation()
  const [params] = useSearchParams()
  return <p data-testid="donde">{ubicacion.pathname}|{params.get('q') ?? ''}</p>
}

describe('router: enlaces con barra invertida y parámetros de búsqueda', () => {
  it('un destino con barra invertida se rechaza como navegación externa en vez de redirigir fuera', () => {
    const silencio = vi.spyOn(console, 'error').mockImplementation(() => {})
    const destino = '/' + String.fromCharCode(92) + 'evil.example'
    expect(() =>
      render(
        <MemoryRouter initialEntries={['/inicio']}>
          <Link to={destino}>salir</Link>
        </MemoryRouter>,
      ),
    ).toThrow(/External navigation is not allowed/)
    silencio.mockRestore()
  })

  it('useSearchParams lee la consulta de la URL', async () => {
    render(
      <MemoryRouter initialEntries={['/lista?q=tornillo']}>
        <Routes>
          <Route path="/lista" element={<Ubicacion />} />
        </Routes>
      </MemoryRouter>,
    )
    expect((await screen.findByTestId('donde')).textContent).toBe('/lista|tornillo')
  })
})

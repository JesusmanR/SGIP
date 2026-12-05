import { describe, it, expect } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Link, Routes, Route, useLocation, useSearchParams } from 'react-router-dom'

function Ubicacion() {
  const ubicacion = useLocation()
  const [params] = useSearchParams()
  return <p data-testid="donde">{ubicacion.pathname}|{params.get('q') ?? ''}</p>
}

describe('router: enlaces con barra invertida y parámetros de búsqueda', () => {
  it('un enlace con barra invertida no se trata como URL externa y navega dentro de la app', async () => {
    render(
      <MemoryRouter initialEntries={['/inicio']}>
        <Link to={'/\evil.example'}>salir</Link>
        <Routes>
          <Route path="*" element={<Ubicacion />} />
        </Routes>
      </MemoryRouter>,
    )
    const enlace = screen.getByRole('link', { name: 'salir' })
    expect(enlace.getAttribute('href')).not.toMatch(/^(https?:)?\/\//)
    await userEvent.click(enlace)
    expect((await screen.findByTestId('donde')).textContent).toMatch(/^\//)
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

import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, useNavigate } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ArribaAlNavegar from './ArribaAlNavegar.jsx'

const ARRIBA = { top: 0, left: 0, behavior: 'instant' }

function Botones() {
  const navegar = useNavigate()
  return (
    <>
      <button onClick={() => navegar('/registro')}>push</button>
      <button onClick={() => navegar('/acceso', { replace: true })}>replace</button>
      <button onClick={() => navegar('/', { replace: true, state: null })}>misma ruta</button>
      <button onClick={() => navegar('/#planes')}>ancla</button>
      <button onClick={() => navegar(-1)}>atrás</button>
      <button onClick={() => navegar(1)}>adelante</button>
    </>
  )
}

const pulsar = (nombre) => fireEvent.click(screen.getByRole('button', { name: nombre }))

describe('ArribaAlNavegar', () => {
  let subir

  beforeEach(() => {
    subir = vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
    render(<MemoryRouter><ArribaAlNavegar /><Botones /></MemoryRouter>)
  })

  afterEach(() => subir.mockRestore())

  it('no mueve nada en la primera carga', () => {
    expect(subir).not.toHaveBeenCalled()
  })

  it('al ir a otra ruta (PUSH) empieza arriba, sin animación', () => {
    pulsar('push')
    expect(subir).toHaveBeenCalledTimes(1)
    expect(subir).toHaveBeenCalledWith(ARRIBA)
  })

  it('al reemplazar por otra ruta (REPLACE) también empieza arriba', () => {
    pulsar('replace')
    expect(subir).toHaveBeenCalledWith(ARRIBA)
  })

  it('con atrás y adelante (POP) no toca el desplazamiento', () => {
    pulsar('push')
    subir.mockClear()
    pulsar('atrás')
    pulsar('adelante')
    expect(subir).not.toHaveBeenCalled()
  })

  it('un cambio solo de ancla no toca el desplazamiento', () => {
    pulsar('ancla')
    expect(subir).not.toHaveBeenCalled()
  })

  it('reemplazar la misma ruta no toca el desplazamiento', () => {
    pulsar('misma ruta')
    expect(subir).not.toHaveBeenCalled()
  })
})

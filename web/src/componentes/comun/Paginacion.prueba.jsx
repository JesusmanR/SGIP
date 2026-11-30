import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import BarraFiltros from './BarraFiltros.jsx'
import Paginacion from './Paginacion.jsx'

const propiedades = { etiqueta: 'Páginas de clientes', singular: 'cliente', plural: 'clientes' }

describe('Paginacion', () => {
  it('paginacionAnteriorYSiguiente: pagina base 0, anuncia el total y navega', async () => {
    const alCambiar = vi.fn()
    render(<Paginacion {...propiedades} pagina={1} total={45} tamano={10} alCambiar={alCambiar} />)
    expect(screen.getByRole('status')).toHaveTextContent('45 clientes')
    expect(screen.getByRole('navigation', { name: 'Páginas de clientes' })).toBeInTheDocument()
    expect(screen.getByText('Página 2 de 5')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Anterior' }))
    expect(alCambiar).toHaveBeenLastCalledWith(0)
    await userEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(alCambiar).toHaveBeenLastCalledWith(2)
  })

  it('deshabilita Anterior en la primera y Siguiente en la última', () => {
    const { rerender } = render(<Paginacion {...propiedades} pagina={0} total={45} tamano={10} alCambiar={() => {}} />)
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeEnabled()
    rerender(<Paginacion {...propiedades} pagina={4} total={45} tamano={10} alCambiar={() => {}} />)
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeDisabled()
  })

  it('paginacionUnaPaginaSoloTotal: con una sola página no hay nav y el total va en singular', () => {
    render(<Paginacion {...propiedades} pagina={0} total={1} tamano={10} alCambiar={() => {}} />)
    expect(screen.getByRole('status')).toHaveTextContent(/^1 cliente$/)
    expect(screen.queryByRole('navigation')).toBeNull()
    expect(screen.queryByRole('button')).toBeNull()
  })
})

describe('BarraFiltros', () => {
  it('barraFiltrosConBusquedaTieneRoleSearch', () => {
    render(<BarraFiltros busqueda><label>Buscar<input /></label></BarraFiltros>)
    expect(screen.getByRole('search')).toBeInTheDocument()
  })

  it('solo la barra con busqueda agranda el primer campo (clase de búsqueda)', () => {
    const { container, rerender } = render(<BarraFiltros busqueda><input /></BarraFiltros>)
    expect(container.firstChild).toHaveClass('barra-filtros--busqueda')
    rerender(<BarraFiltros><input /></BarraFiltros>)
    expect(container.firstChild).not.toHaveClass('barra-filtros--busqueda')
  })

  it('sin busqueda no es una región de búsqueda', () => {
    render(<BarraFiltros><label>Estado<select /></label></BarraFiltros>)
    expect(screen.queryByRole('search')).toBeNull()
  })

  it('barraFiltrosLimpiarLlamaAlLimpiar', async () => {
    const alLimpiar = vi.fn()
    render(<BarraFiltros alLimpiar={alLimpiar}><input aria-label="x" /></BarraFiltros>)
    await userEvent.click(screen.getByRole('button', { name: 'Limpiar' }))
    expect(alLimpiar).toHaveBeenCalledTimes(1)
  })

  it('sin alLimpiar no hay botón y un form recibe su onSubmit', async () => {
    const enviar = vi.fn((e) => e.preventDefault())
    render(<BarraFiltros as="form" busqueda onSubmit={enviar}><button type="submit">Buscar</button></BarraFiltros>)
    expect(screen.queryByRole('button', { name: 'Limpiar' })).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Buscar' }))
    expect(enviar).toHaveBeenCalled()
  })
})

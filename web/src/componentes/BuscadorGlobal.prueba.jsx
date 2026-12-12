import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'

import BuscadorGlobal from './BuscadorGlobal.jsx'

let ubicacion
function Espia() {
  ubicacion = useLocation()
  return null
}

function dibujar(rol = 'ADMINISTRADOR') {
  ubicacion = null
  return render(
    <MemoryRouter initialEntries={['/panel']}>
      <BuscadorGlobal rol={rol} />
      <Espia />
    </MemoryRouter>,
  )
}

const campo = () => screen.getByRole('searchbox', { name: 'Buscar productos' })

describe('buscador de productos de la barra superior', () => {
  it('es una región de búsqueda con un campo etiquetado', () => {
    dibujar()
    expect(screen.getByRole('search')).toBeInTheDocument()
    expect(campo()).toBeInTheDocument()
  })

  it('la región de búsqueda tiene nombre propio', () => {
    dibujar()
    expect(screen.getByRole('search', { name: 'Buscar en todo el sistema' })).toBeInTheDocument()
  })

  it('con el campo abierto, el botón dice «Cerrar búsqueda»', async () => {
    dibujar()
    await userEvent.click(screen.getByRole('button', { name: 'Buscar productos' }))
    expect(screen.getByRole('button', { name: 'Cerrar búsqueda' })).toHaveAttribute('aria-expanded', 'true')
    expect(screen.queryByRole('button', { name: 'Buscar productos' })).toBeNull()
  })

  it('Enter con el texto recortado abre el catálogo filtrado', async () => {
    dibujar()
    await userEvent.type(campo(), '  taladro {Enter}')
    expect(ubicacion.pathname).toBe('/catalogo')
    expect(ubicacion.search).toBe('?busqueda=taladro')
  })

  it('un texto con caracteres especiales viaja codificado', async () => {
    dibujar()
    await userEvent.type(campo(), 'tuerca & perno{Enter}')
    expect(new URLSearchParams(ubicacion.search).get('busqueda')).toBe('tuerca & perno')
  })

  it('en blanco no navega', async () => {
    dibujar()
    await userEvent.type(campo(), '   {Enter}')
    expect(ubicacion.pathname).toBe('/panel')
  })

  it('corta el texto a 100 caracteres', async () => {
    dibujar()
    await userEvent.click(campo())
    await userEvent.paste('a'.repeat(150))
    await userEvent.keyboard('{Enter}')
    expect(new URLSearchParams(ubicacion.search).get('busqueda')).toBe('a'.repeat(100))
  })

  it('el botón de ícono (celular) tiene nombre y despliega el campo', async () => {
    dibujar()
    const boton = screen.getByRole('button', { name: 'Buscar productos' })
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(boton)
    expect(boton).toHaveAttribute('aria-expanded', 'true')
    expect(campo()).toHaveFocus()
  })

  it('Escape cierra el campo desplegado y devuelve el foco al botón', async () => {
    dibujar()
    const boton = screen.getByRole('button', { name: 'Buscar productos' })
    await userEvent.click(boton)
    await userEvent.keyboard('{Escape}')
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    expect(boton).toHaveFocus()
  })

  it('Escape cierra el campo también con el foco en el botón', async () => {
    dibujar()
    const boton = screen.getByRole('button', { name: 'Buscar productos' })
    await userEvent.click(boton)
    await userEvent.tab()
    expect(boton).toHaveFocus()
    await userEvent.keyboard('{Escape}')
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    expect(boton).toHaveFocus()
  })

  it('al buscar con el campo desplegado el foco vuelve al botón', async () => {
    dibujar()
    const boton = screen.getByRole('button', { name: 'Buscar productos' })
    await userEvent.click(boton)
    await userEvent.type(campo(), 'perno{Enter}')
    expect(boton).toHaveAttribute('aria-expanded', 'false')
    expect(boton).toHaveFocus()
  })

  it('el campo va antes que el botón en el orden del teclado', () => {
    dibujar()
    const boton = screen.getByRole('button', { name: 'Buscar productos' })
    expect(campo().compareDocumentPosition(boton) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it.each(['SUPER_ADMIN'])('no se dibuja para %s', (rol) => {
    const { container } = dibujar(rol)
    expect(container).toBeEmptyDOMElement()
  })
})

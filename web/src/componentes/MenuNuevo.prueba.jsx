import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router'
import { describe, expect, it } from 'vitest'

import MenuNuevo from './MenuNuevo.jsx'

let ubicacion
function Espia() {
  ubicacion = useLocation()
  return null
}

function dibujar(rol) {
  ubicacion = null
  return render(
    <MemoryRouter initialEntries={['/panel']}>
      <MenuNuevo rol={rol} />
      <Espia />
    </MemoryRouter>,
  )
}

const boton = () => screen.getByRole('button', { name: 'Nuevo' })
const opciones = () => screen.getAllByRole('menuitem').map((o) => o.textContent)

describe('botón «Nuevo»', () => {
  it('el administrador ve las cuatro acciones', async () => {
    dibujar('ADMINISTRADOR')
    expect(boton()).toHaveAttribute('aria-haspopup', 'menu')
    expect(boton()).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(boton())
    expect(boton()).toHaveAttribute('aria-expanded', 'true')
    expect(opciones()).toEqual(['Nueva venta', 'Nueva cotización', 'Nuevo producto', 'Nuevo cliente'])
  })

  it('el vendedor ve venta, cotización y cliente, pero no producto', async () => {
    dibujar('VENDEDOR')
    await userEvent.click(boton())
    expect(opciones()).toEqual(['Nueva venta', 'Nueva cotización', 'Nuevo cliente'])
  })

  it.each(['CLIENTE', 'SUPER_ADMIN', undefined])('el rol %s no tiene botón', (rol) => {
    dibujar(rol)
    expect(screen.queryByRole('button', { name: 'Nuevo' })).toBeNull()
  })

  it.each([
    ['Nueva venta', '/caja', ''],
    ['Nueva cotización', '/cotizaciones/nueva', ''],
    ['Nuevo producto', '/catalogo', '?nuevo=1'],
    ['Nuevo cliente', '/clientes', '?nuevo=1'],
  ])('«%s» navega a %s y cierra el menú', async (texto, ruta, busqueda) => {
    dibujar('ADMINISTRADOR')
    await userEvent.click(boton())
    await userEvent.click(screen.getByRole('menuitem', { name: texto }))
    expect(ubicacion.pathname).toBe(ruta)
    expect(ubicacion.search).toBe(busqueda)
    expect(screen.queryByRole('menu')).toBeNull()
    expect(boton()).toHaveAttribute('aria-expanded', 'false')
  })

  it('Enter y Espacio abren y enfocan la primera opción', async () => {
    dibujar('ADMINISTRADOR')
    boton().focus()
    await userEvent.keyboard('{Enter}')
    expect(screen.getByRole('menuitem', { name: 'Nueva venta' })).toHaveFocus()
    await userEvent.keyboard('{Escape}')
    expect(boton()).toHaveFocus()
    await userEvent.keyboard(' ')
    expect(screen.getByRole('menuitem', { name: 'Nueva venta' })).toHaveFocus()
  })

  it('las flechas recorren las opciones dando la vuelta; Inicio y Fin saltan a los extremos', async () => {
    dibujar('VENDEDOR')
    boton().focus()
    await userEvent.keyboard('{Enter}')
    await userEvent.keyboard('{ArrowDown}')
    expect(screen.getByRole('menuitem', { name: 'Nueva cotización' })).toHaveFocus()
    await userEvent.keyboard('{ArrowDown}{ArrowDown}')
    expect(screen.getByRole('menuitem', { name: 'Nueva venta' })).toHaveFocus()
    await userEvent.keyboard('{ArrowUp}')
    expect(screen.getByRole('menuitem', { name: 'Nuevo cliente' })).toHaveFocus()
    await userEvent.keyboard('{Home}')
    expect(screen.getByRole('menuitem', { name: 'Nueva venta' })).toHaveFocus()
    await userEvent.keyboard('{End}')
    expect(screen.getByRole('menuitem', { name: 'Nuevo cliente' })).toHaveFocus()
  })

  it('Esc cierra y el foco vuelve al botón', async () => {
    dibujar('ADMINISTRADOR')
    await userEvent.click(boton())
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('menu')).toBeNull()
    expect(boton()).toHaveFocus()
  })

  it('un clic fuera cierra el menú', async () => {
    dibujar('ADMINISTRADOR')
    await userEvent.click(boton())
    await userEvent.click(document.body)
    expect(screen.queryByRole('menu')).toBeNull()
  })

  it('el botón conserva el nombre «Nuevo» aunque en el celular solo se vea el ícono', () => {
    dibujar('ADMINISTRADOR')
    expect(boton()).toHaveAttribute('aria-label', 'Nuevo')
  })

  it('abierto con el ratón, ArrowDown, Enter o Espacio en el botón enfocan la primera opción', async () => {
    dibujar('ADMINISTRADOR')
    for (const tecla of ['{ArrowDown}', '{Enter}', ' ']) {
      await userEvent.click(boton())
      expect(boton()).toHaveFocus()
      await userEvent.keyboard(tecla)
      expect(screen.getByRole('menuitem', { name: 'Nueva venta' })).toHaveFocus()
      await userEvent.keyboard('{Escape}')
    }
  })

  it('Tab cierra el menú', async () => {
    dibujar('ADMINISTRADOR')
    await userEvent.click(boton())
    await userEvent.keyboard('{ArrowDown}{Tab}')
    expect(screen.queryByRole('menu')).toBeNull()
  })

  it('aria-controls apunta al menú mientras está abierto y el menú se nombra con el botón', async () => {
    dibujar('ADMINISTRADOR')
    expect(boton()).not.toHaveAttribute('aria-controls')
    await userEvent.click(boton())
    const menu = screen.getByRole('menu', { name: 'Nuevo' })
    expect(boton()).toHaveAttribute('aria-controls', menu.id)
    expect(menu).toHaveAttribute('aria-labelledby', boton().id)
  })

  it('elegir una opción de la misma ruta devuelve el foco al botón', async () => {
    render(
      <MemoryRouter initialEntries={['/caja']}>
        <MenuNuevo rol="ADMINISTRADOR" />
      </MemoryRouter>,
    )
    await userEvent.click(boton())
    await userEvent.click(screen.getByRole('menuitem', { name: 'Nueva venta' }))
    expect(boton()).toHaveFocus()
  })
})

import { act, fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({ api: { empresa: vi.fn() } }))
vi.mock('../servicios/logo.js', () => ({ obtenerLogo: vi.fn() }))

import MenuLateral from './MenuLateral.jsx'
import { api } from '../servicios/api.js'
import { obtenerLogo } from '../servicios/logo.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { capturarInstalacion } from '../servicios/instalacion.js'
import { guardarSesion } from '../servicios/sesion.js'

/** Un `beforeinstallprompt` como el de Chrome: cancelable, con `prompt()` y `userChoice`. */
function eventoInstalar() {
  const e = new Event('beforeinstallprompt', { cancelable: true })
  e.prompt = vi.fn().mockResolvedValue(undefined)
  e.userChoice = Promise.resolve({ outcome: 'accepted', platform: 'web' })
  return e
}

function dibujar(props = {}) {
  return render(
    <MemoryRouter>
      <MenuLateral id="m" rol="ADMINISTRADOR" abierto nombre="Ana Pérez" alSalir={() => {}} {...props} />
    </MemoryRouter>,
  )
}

const MARCA = 'SGIP, ir a la página principal'

/** Los enlaces a las secciones: los de la `nav`, sin el de la marca. */
function enlacesDeSecciones() {
  return within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link')
}

describe('menú lateral', () => {
  beforeEach(() => {
    vaciarEmpresaActual()
    api.empresa.mockReset()
    api.empresa.mockResolvedValue({ nombreComercial: 'Tornillos del Sur', razonSocial: 'Tornillos del Sur S.A.S.', logoUrl: null, plan: null })
    obtenerLogo.mockReset()
    obtenerLogo.mockResolvedValue(null)
    capturarInstalacion()
    window.dispatchEvent(new Event('appinstalled'))
  })

  it('cada grupo es un grupo con nombre, con su lista de enlaces', async () => {
    dibujar()
    await screen.findByText('Tornillos del Sur')
    const grupos = screen.getAllByRole('group')
    expect(grupos.length).toBeGreaterThan(1)
    for (const g of grupos) {
      expect(g).toHaveAccessibleName()
      expect(within(g).getAllByRole('link').length).toBeGreaterThan(0)
    }
  })

  it('cada enlace lleva un ícono decorativo', async () => {
    dibujar()
    await screen.findByText('Tornillos del Sur')
    const enlaces = enlacesDeSecciones()
    expect(enlaces.length).toBeGreaterThan(5)
    for (const a of enlaces) {
      const svg = a.querySelector('svg')
      expect(svg, a.textContent).not.toBeNull()
      expect(svg).toHaveAttribute('aria-hidden', 'true')
    }
  })

  it('la marca es la «S» de SGIP, decorativa, con el nombre a la vista', async () => {
    const { container } = dibujar()
    await screen.findByText('Tornillos del Sur')
    const s = container.querySelector('.menu-cabeza img[src="/marca/sgip-s.svg"]')
    expect(s).not.toBeNull()
    expect(s).toHaveAttribute('alt', '')
    expect(within(container.querySelector('.menu-cabeza')).getByText('SGIP')).toBeVisible()
    expect(container.querySelector('.marca-sello')).toBeNull()
  })

  it('plegado conserva la «S» y deja el nombre para el lector de pantalla', async () => {
    const { container } = dibujar({ plegado: true })
    await screen.findByText('Tornillos del Sur')
    expect(container.querySelector('.menu-cabeza img[src="/marca/sgip-s.svg"]')).not.toBeNull()
    expect(within(container.querySelector('.menu-cabeza')).getByText('SGIP')).toHaveClass('menu-rotulo')
  })

  it.each([
    ['ADMINISTRADOR', '/panel'], ['VENDEDOR', '/caja'], ['CLIENTE', '/catalogo'], ['SUPER_ADMIN', '/plataforma/empresas'],
  ])('con sesión de %s la marca lleva directo a %s, sin pasar por «/»', async (rol, inicio) => {
    guardarSesion({ nombre: 'Ana', rol })
    dibujar({ rol })
    const marca = screen.getByRole('link', { name: MARCA })
    expect(marca).toHaveAttribute('href', inicio)
    expect(marca).not.toHaveAttribute('title')
  })

  it('plegado, el enlace de la marca conserva el nombre accesible y lo lleva de title', async () => {
    guardarSesion({ nombre: 'Ana', rol: 'ADMINISTRADOR' })
    dibujar({ plegado: true, alPlegar: () => {} })
    await screen.findByText('Tornillos del Sur')
    expect(screen.getByRole('link', { name: MARCA })).toHaveAttribute('title', MARCA)
  })

  it('muestra la tarjeta del negocio, salvo para SUPER_ADMIN', async () => {
    const { unmount } = dibujar()
    expect(await screen.findByText('NEGOCIO ACTUAL')).toBeInTheDocument()
    unmount()
    dibujar({ rol: 'SUPER_ADMIN' })
    expect(screen.queryByText('NEGOCIO ACTUAL')).toBeNull()
  })

  it('el pie muestra avatar, nombre, rol y un botón «Salir» que sale', async () => {
    const alSalir = vi.fn()
    dibujar({ alSalir })
    await screen.findByText('Tornillos del Sur')
    const pie = screen.getByRole('region', { name: 'Tu perfil' })
    expect(within(pie).getByText('AP')).toBeInTheDocument()
    expect(within(pie).getByText('Ana Pérez')).toBeInTheDocument()
    expect(within(pie).getByText('Administrador')).toBeInTheDocument()
    await userEvent.click(within(pie).getByRole('button', { name: 'Salir' }))
    expect(alSalir).toHaveBeenCalledTimes(1)
  })
  describe('botón «Instalar SGIP»', () => {
    it('sin evento no hay botón', async () => {
      dibujar()
      await screen.findByText('Tornillos del Sur')
      expect(screen.queryByRole('button', { name: 'Instalar SGIP' })).toBeNull()
    })

    it('el evento que llegó antes de montar el botón lo muestra', async () => {
      // Llega en «/acceso», antes de que exista el menú: main.jsx ya lo capturó.
      window.dispatchEvent(eventoInstalar())
      dibujar()
      await screen.findByText('Tornillos del Sur')
      const boton = screen.getByRole('button', { name: 'Instalar SGIP' })
      expect(boton.querySelector('svg')).toHaveAttribute('aria-hidden', 'true')
      // Fila propia justo antes del pie de perfil.
      expect(boton.nextElementSibling).toHaveClass('menu-perfil')
    })

    it('aparece si el evento llega con el menú ya montado', async () => {
      dibujar()
      await screen.findByText('Tornillos del Sur')
      act(() => { window.dispatchEvent(eventoInstalar()) })
      expect(screen.getByRole('button', { name: 'Instalar SGIP' })).toBeInTheDocument()
    })

    it('al pulsarlo abre el diálogo del navegador y desaparece', async () => {
      const e = eventoInstalar()
      window.dispatchEvent(e)
      dibujar()
      await screen.findByText('Tornillos del Sur')
      await userEvent.click(screen.getByRole('button', { name: 'Instalar SGIP' }))
      expect(e.prompt).toHaveBeenCalledTimes(1)
      expect(screen.queryByRole('button', { name: 'Instalar SGIP' })).toBeNull()
    })

    it('al desaparecer tras pulsarlo, el foco pasa al menú, que no hace nada al pulsarlo (con el ratón o con el teclado)', async () => {
      // Sin esto el foco quedaría en un botón que ya no existe y el teclado volvería al principio de la página.
      // No va a «Salir»: cierra la sesión sin confirmar, y un Enter mantenido o el Enter o Espacio que siguen
      // a cancelar el diálogo de instalación la cerrarían.
      for (const pulsar of [(b) => userEvent.click(b), async (b) => { b.focus(); await userEvent.keyboard('{Enter}') }]) {
        const alSalir = vi.fn()
        window.dispatchEvent(eventoInstalar())
        const { container, unmount } = dibujar({ alSalir })
        await screen.findByText('Tornillos del Sur')
        await pulsar(screen.getByRole('button', { name: 'Instalar SGIP' }))
        expect(screen.queryByRole('button', { name: 'Instalar SGIP' })).toBeNull()
        const menu = container.querySelector('aside.menu-lateral')
        expect(document.activeElement).toBe(menu)
        expect(menu).toHaveAttribute('tabindex', '-1')
        // Otro Enter y otro Espacio con el foco ahí no hacen nada.
        await userEvent.keyboard('{Enter}')
        await userEvent.keyboard(' ')
        expect(alSalir).not.toHaveBeenCalled()
        unmount()
      }
    })

    it('desplegado muestra el texto y no lleva title', async () => {
      window.dispatchEvent(eventoInstalar())
      dibujar({ plegado: false, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      const boton = screen.getByRole('button', { name: 'Instalar SGIP' })
      expect(boton.querySelector('.menu-rotulo')).toHaveTextContent('Instalar SGIP')
      expect(boton).not.toHaveAttribute('title')
    })

    it('plegado muestra solo el ícono con nombre accesible', async () => {
      window.dispatchEvent(eventoInstalar())
      dibujar({ plegado: true, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      const boton = screen.getByRole('button', { name: 'Instalar SGIP' })
      expect(boton).toHaveAttribute('aria-label', 'Instalar SGIP')
      expect(boton).toHaveAttribute('title', 'Instalar SGIP')
      // jsdom no aplica CSS: basta con que el texto vaya en .menu-rotulo, que el plegado oculta a la vista.
      expect(boton.querySelector('.menu-rotulo')).toHaveTextContent('Instalar SGIP')
    })
  })

  describe('plegado en escritorio', () => {
    it('el botón junto a la marca dice «Contraer menú» desplegado y controla el nav', async () => {
      dibujar({ plegado: false, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      const boton = screen.getByRole('button', { name: 'Contraer menú' })
      expect(boton).toHaveAttribute('aria-expanded', 'true')
      expect(boton.querySelector('svg')).toHaveAttribute('aria-hidden', 'true')
      const nav = screen.getByRole('navigation', { name: 'Principal' })
      expect(nav.id).not.toBe('')
      expect(boton).toHaveAttribute('aria-controls', nav.id)
    })

    it('plegado, el botón dice «Expandir menú», aria-expanded false y el menú lleva la clase plegado', async () => {
      const { container } = dibujar({ plegado: true, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      expect(screen.getByRole('button', { name: 'Expandir menú' })).toHaveAttribute('aria-expanded', 'false')
      expect(container.querySelector('aside')).toHaveClass('plegado')
    })

    it('desplegado no lleva la clase plegado ni title en los enlaces', async () => {
      const { container } = dibujar({ plegado: false, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      expect(container.querySelector('aside')).not.toHaveClass('plegado')
      for (const a of enlacesDeSecciones()) expect(a).not.toHaveAttribute('title')
    })

    it('el botón avisa con alPlegar', async () => {
      const alPlegar = vi.fn()
      dibujar({ plegado: false, alPlegar })
      await screen.findByText('Tornillos del Sur')
      await userEvent.click(screen.getByRole('button', { name: 'Contraer menú' }))
      expect(alPlegar).toHaveBeenCalledTimes(1)
    })

    it('plegado, cada enlace conserva su nombre accesible y lleva un title con el rótulo', async () => {
      dibujar({ plegado: true, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      const enlaces = enlacesDeSecciones()
      expect(enlaces.length).toBeGreaterThan(5)
      for (const a of enlaces) {
        const rotulo = a.textContent.trim()
        expect(rotulo).not.toBe('')
        expect(a).toHaveAccessibleName(rotulo)
        expect(a).toHaveAttribute('title', rotulo)
      }
    })

    it('plegado, los grupos y el perfil conservan su nombre accesible', async () => {
      dibujar({ plegado: true, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      for (const g of screen.getAllByRole('group')) expect(g).toHaveAccessibleName()
      expect(within(screen.getByRole('region', { name: 'Tu perfil' })).getByText('Ana Pérez')).toBeInTheDocument()
    })
    it('plegado, los botones del perfil llevan title (el de salir también)', async () => {
      dibujar({ plegado: true, alPlegar: () => {} })
      await screen.findByText('Tornillos del Sur')
      expect(screen.getByRole('button', { name: 'Salir' })).toHaveAttribute('title', 'Salir')
    })

    describe('trampa de foco del cajón en el celular', () => {
      afterEach(() => vi.restoreAllMocks())

      it('el enlace de la marca es el primero del ciclo: Tab desde «Salir» va a él y Shift+Tab vuelve', async () => {
        dibujar()
        await screen.findByText('Tornillos del Sur')
        const marca = screen.getByRole('link', { name: MARCA })
        const salir = screen.getByRole('button', { name: 'Salir' })
        salir.focus()
        fireEvent.keyDown(salir, { key: 'Tab' })
        expect(marca).toHaveFocus()
        fireEvent.keyDown(marca, { key: 'Tab', shiftKey: true })
        expect(salir).toHaveFocus()
      })

      it('con el foco en el propio menú (tras instalar), Tab va al primero y Shift+Tab al último', async () => {
        const { container } = dibujar()
        await screen.findByText('Tornillos del Sur')
        const menu = container.querySelector('aside.menu-lateral')
        const primero = screen.getByRole('link', { name: MARCA })
        const salir = screen.getByRole('button', { name: 'Salir' })
        menu.focus()
        fireEvent.keyDown(menu, { key: 'Tab', shiftKey: true })
        expect(salir).toHaveFocus()
        menu.focus()
        fireEvent.keyDown(menu, { key: 'Tab' })
        expect(primero).toHaveFocus()
      })

      // Se oculta también la marca para que «Cerrar» quede de extremo; el ciclo con la marca se prueba arriba.
      it('el botón de plegar oculto (display:none) no cuenta: Tab no se detiene en él al dar la vuelta', async () => {
        const real = window.getComputedStyle
        vi.spyOn(window, 'getComputedStyle').mockImplementation((el, ...r) => {
          const estilo = real(el, ...r)
          return el.matches?.('.menu-plegar, .menu-cabeza a') ? { ...estilo, display: 'none', getPropertyValue: () => 'none' } : estilo
        })
        dibujar({ plegado: false, alPlegar: () => {} })
        await screen.findByText('Tornillos del Sur')
        const cerrar = screen.getByRole('button', { name: 'Cerrar navegación' })
        const salir = screen.getByRole('button', { name: 'Salir' })
        cerrar.focus()
        fireEvent.keyDown(cerrar, { key: 'Tab', shiftKey: true })
        expect(salir).toHaveFocus()
        fireEvent.keyDown(salir, { key: 'Tab' })
        expect(cerrar).toHaveFocus()
      })
    })
  })
})

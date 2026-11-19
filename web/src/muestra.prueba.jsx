/**
 * La copia de la muestra (rama demo/muestra-2026-11-21): lo que el backend o la pantalla aún no
 * tienen no se alcanza ni por el menú ni por una ruta ni por un botón. Aquí se fija el estado de
 * la muestra con las banderas reales de `muestra.js`; las pruebas de cada pantalla encienden las
 * banderas para seguir probando lo que está escondido.
 */
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import Armazon from './componentes/Armazon.jsx'
import { MUESTRA } from './muestra.js'
import BuscadorProducto from './paginas/caja/BuscadorProducto.jsx'
import Caja from './paginas/caja/Caja.jsx'
import Rutas from './paginas/caja/Rutas.jsx'
import { ANA, prepararApi } from './paginas/caja/ayuda.js'
import { saldoDeCliente, turnoActual } from './servicios/api/caja.js'
import { guardarSesion } from './servicios/sesion.js'

vi.mock('./servicios/api.js', () => ({ api: { salir: vi.fn() }, ErrorApi: class extends Error {} }))
vi.mock('./servicios/api/caja.js')
vi.mock('./paginas/caja/CierreTurno.jsx', () => ({ default: () => <p>pagina:cierre</p> }))
vi.mock('./paginas/caja/Turnos.jsx', () => ({ default: () => <p>pagina:turnos</p> }))

const MENU = {
  ADMINISTRADOR: [
    'Caja', 'Panel', 'Catálogo', 'Importar precios', 'Proveedores', 'Órdenes de compra', 'Inventario',
    'Reglas de ganancia', 'Impuestos', 'Usuarios', 'Mi empresa',
  ],
  VENDEDOR: ['Caja', 'Catálogo', 'Mi empresa'],
  CLIENTE: ['Catálogo', 'Mi empresa'],
  SUPER_ADMIN: ['Empresas', 'Datos tributarios'],
}

beforeEach(() => {
  vi.resetAllMocks()
  sessionStorage.clear()
})

describe('muestra: las banderas', () => {
  it('todo lo inacabado está apagado', () => {
    expect(MUESTRA).toEqual({ productoNuevo: false, cierreDeTurno: false, saldoDelCliente: false })
  })
})

describe('muestra: el menú por rol', () => {
  it.each(Object.entries(MENU))('%s ve solo lo que funciona', (rol, esperado) => {
    guardarSesion({ token: 't', nombre: 'Ana', rol })
    render(
      <MemoryRouter initialEntries={['/x']}>
        <Routes><Route element={<Armazon />}><Route path="/x" element={<h1>x</h1>} /></Route></Routes>
      </MemoryRouter>,
    )
    const menu = within(screen.getByRole('navigation', { name: 'Principal' }))
    expect(menu.getAllByRole('link').map((a) => a.textContent)).toEqual(esperado)
  })

  it('ningún rol ve turnos de caja, devoluciones, domicilios, medios de pago ni encargos', () => {
    for (const rol of Object.keys(MENU)) {
      guardarSesion({ token: 't', nombre: 'Ana', rol })
      const { unmount } = render(
        <MemoryRouter initialEntries={['/x']}>
          <Routes><Route element={<Armazon />}><Route path="/x" element={<h1>x</h1>} /></Route></Routes>
        </MemoryRouter>,
      )
      const texto = screen.getByRole('navigation', { name: 'Principal' }).textContent
      expect(texto).not.toMatch(/turnos de caja|devoluci|domicilio|medios de pago|encargo/i)
      unmount()
    }
  })
})

describe('muestra: la caja', () => {
  function ir(ruta) {
    return render(<MemoryRouter initialEntries={[ruta]}><Rutas /></MemoryRouter>)
  }

  it.each(['/cierre', '/mis-cierres'])('%s no abre la pantalla de cierre: cae en la caja', async (ruta) => {
    prepararApi()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
    ir(ruta)
    expect(await screen.findByRole('heading', { name: 'Caja' })).toBeInTheDocument()
    expect(screen.queryByText(/pagina:(cierre|turnos)/)).not.toBeInTheDocument()
  })

  it('con turno abierto no hay enlaces a «Cerrar turno» ni «Mis cierres»', async () => {
    prepararApi()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
    render(<MemoryRouter><Caja /></MemoryRouter>)
    await screen.findByLabelText(/buscar producto/i)
    expect(screen.queryByRole('link', { name: /cerrar turno|mis cierres/i })).not.toBeInTheDocument()
  })

  it('al elegir cliente no se consulta un saldo que el servidor aún no sirve', async () => {
    prepararApi()
    guardarSesion({ token: 't', nombre: 'Ana', rol: 'VENDEDOR' })
    render(<MemoryRouter><Caja /></MemoryRouter>)
    await screen.findByLabelText(/buscar producto/i)
    await userEvent.click(screen.getByRole('button', { name: /identificar cliente/i }))
    await userEvent.type(screen.getByLabelText(/^identificación/i), ANA.identificacion)
    await userEvent.click(screen.getByRole('button', { name: /buscar cliente/i }))
    await userEvent.click(await screen.findByRole('button', { name: /usar este cliente/i }))
    expect(turnoActual).toHaveBeenCalled()
    expect(saldoDeCliente).not.toHaveBeenCalled()
  })

  it('un código desconocido no ofrece crear un producto nuevo', async () => {
    prepararApi()
    const { productoPorCodigo } = await import('./servicios/api/caja.js')
    productoPorCodigo.mockResolvedValue(null)
    render(<BuscadorProducto alAgregar={vi.fn()} alCrearProducto={vi.fn()} />)
    await userEvent.type(screen.getByLabelText(/buscar producto/i), '000{Enter}')
    await screen.findByText(/no encontramos ese código/i)
    expect(screen.getByRole('button', { name: /buscar por nombre/i })).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('button', { name: /crear producto/i })).not.toBeInTheDocument())
  })
})

/**
 * Alta de producto y el plan: el 409 LIMITE_PLAN lleva a «Mi plan» y un alta con éxito vuelve a pedir el plan.
 */
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import FormularioProducto from './FormularioProducto.jsx'
import { api } from '../servicios/api.js'
import { invalidarEmpresaActual } from '../servicios/empresaActual.js'
import { CATEGORIAS, PC, PROVEEDORES } from '../prueba/productos.js'

vi.mock('../servicios/api.js', () => ({
  api: { editarProducto: vi.fn(), crearProducto: vi.fn(), producto: vi.fn() },
  ErrorApi: class extends Error {},
}))
vi.mock('../servicios/empresaActual.js', () => ({ invalidarEmpresaActual: vi.fn() }))

const LIMITE = 'Tu plan Emprende permite 1.000 productos. Mejora tu plan para crear más.'
const campo = (nombre) => screen.getByLabelText(nombre)

async function crearUno() {
  const teclado = userEvent.setup()
  render(
    <MemoryRouter>
      <FormularioProducto modo="crear" categorias={CATEGORIAS} proveedores={PROVEEDORES} onCerrar={vi.fn()} onGuardado={vi.fn()} />
    </MemoryRouter>,
  )
  await teclado.type(campo('Nombre'), 'Mouse óptico')
  await teclado.selectOptions(campo('Categoría'), '2')
  await teclado.selectOptions(campo('Proveedor'), '1')
  await teclado.type(campo('Código'), 'MOU-1')
  await teclado.type(campo('Costo'), '1000')
  await teclado.type(campo('% de ganancia de contado'), '20')
  await teclado.click(screen.getByRole('button', { name: /crear producto/i }))
}

beforeEach(() => {
  vi.mocked(invalidarEmpresaActual).mockReset()
  api.crearProducto.mockReset()
})

describe('alta de producto y el plan', () => {
  it('el 409 LIMITE_PLAN dice el mensaje del servidor y ofrece ir a Mi plan, con el foco en el aviso', async () => {
    api.crearProducto.mockRejectedValue(Object.assign(new Error(LIMITE), { estado: 409, codigo: 'LIMITE_PLAN' }))
    await crearUno()
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent(LIMITE)
    expect(screen.getByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
    await waitFor(() => expect(alerta).toHaveFocus())
    expect(invalidarEmpresaActual).not.toHaveBeenCalled()
  })

  it('otro error no ofrece ir a Mi plan', async () => {
    api.crearProducto.mockRejectedValue(Object.assign(new Error('El código MOU-1 ya existe.'), { estado: 409 }))
    await crearUno()
    expect(await screen.findByRole('alert')).toHaveTextContent('El código MOU-1 ya existe.')
    expect(screen.queryByRole('link', { name: 'Ver planes' })).not.toBeInTheDocument()
  })

  it('un alta con éxito vuelve a pedir el plan, porque el uso cambió', async () => {
    api.crearProducto.mockResolvedValue(PC)
    await crearUno()
    await waitFor(() => expect(invalidarEmpresaActual).toHaveBeenCalledTimes(1))
  })
})

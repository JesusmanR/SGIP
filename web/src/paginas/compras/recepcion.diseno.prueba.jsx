/** La recepción de una orden con el diseño nuevo: cada paso en su TarjetaSeccion. */
import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { recibirOrden, verOrden } from '../../servicios/api/compras.js'
import { ORDEN, montar } from './ayuda.jsx'

vi.mock('../../servicios/api/compras.js', () => ({
  listarOrdenes: vi.fn(async () => []), verOrden: vi.fn(), crearOrden: vi.fn(),
  recibirOrden: vi.fn(), buscarProductos: vi.fn(), PRODUCTOS_POR_BUSQUEDA: 8,
}))
vi.mock('../../servicios/api/proveedores.js', () => ({ listarProveedores: vi.fn(async () => []) }))

beforeEach(() => vi.resetAllMocks())

async function abrir() {
  verOrden.mockResolvedValue(ORDEN)
  montar(`/compras/${ORDEN.ordenId}`)
  await screen.findByRole('heading', { level: 1, name: /OC-0012/ })
}

describe('recepción de una orden', () => {
  it('el formulario es una TarjetaSeccion; la página sigue con un solo h1 (el de la cabecera común)', async () => {
    await abrir()
    const tarjeta = screen.getByRole('region', { name: /registrar una recepción/i })
    expect(tarjeta).toHaveClass('tarjeta-seccion')
    expect(tarjeta.closest('form')).not.toBeNull()
    expect(within(tarjeta).getByLabelText('Llegan ahora: Tornillo M6')).toBeInTheDocument()
    expect(within(tarjeta).getByRole('button', { name: /revisar recepción/i })).toBeInTheDocument()
    expect(within(tarjeta).getByText(/escribe solo lo que llegó/i)).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    expect(document.querySelector('.encabezado-pagina h1')).toHaveTextContent(/OC-0012/)
  })

  // El foco va a la región entera (TarjetaSeccion acepta ref y tabIndex): el lector anuncia su nombre.
  it('la revisión también es una TarjetaSeccion y el foco va a ella', async () => {
    await abrir()
    await userEvent.type(screen.getByLabelText('Llegan ahora: Tornillo M6'), '8')
    await userEvent.click(screen.getByRole('button', { name: /revisar recepción/i }))
    const tarjeta = screen.getByRole('region', { name: /confirma la recepción/i })
    expect(tarjeta).toHaveClass('tarjeta-seccion')
    expect(within(tarjeta).getByRole('button', { name: /confirmar recepción/i })).toBeInTheDocument()
    expect(within(tarjeta).getByRole('button', { name: /volver a editar/i })).toBeInTheDocument()
    expect(tarjeta).toHaveFocus()
    expect(tarjeta).toHaveAttribute('tabindex', '-1')
    expect(recibirOrden).not.toHaveBeenCalled()
  })
})

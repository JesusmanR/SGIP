/** Lo que se cambia en «Mi empresa» se ve al instante en la tarjeta del negocio de la barra lateral. */
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({
  api: { empresa: vi.fn(), guardarEmpresa: vi.fn(), subirLogo: vi.fn(), estadoPin: vi.fn() },
  imagenAutenticada: vi.fn().mockResolvedValue('blob:logo'),
  ErrorApi: class extends Error {},
}))
vi.mock('../servicios/logo.js', () => ({ obtenerLogo: vi.fn(async (url) => (url ? `blob:${url}` : null)) }))
vi.mock('../servicios/imagenes.js', () => ({ FORMATOS_ACEPTADOS: 'image/png', prepararImagen: vi.fn(async (a) => a) }))

import MenuLateral from '../componentes/MenuLateral.jsx'
import Empresa from './Empresa.jsx'
import { api } from '../servicios/api.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { guardarSesion } from '../servicios/sesion.js'

let servidor
const base = {
  id: 1, nit: '9', razonSocial: 'Comercial Andina S.A.S.', logoUrl: null, tipoDocumento: 'NIT',
  nombre: 'Andina Repuestos', nombreComercial: 'Andina Repuestos', direccion: 'Calle 1', ciudad: 'Cali',
  telefono: '300', correoContacto: 'a@b.co', plan: 'Crece',
}

function montar() {
  return render(
    <MemoryRouter>
      <MenuLateral id="m" rol="ADMINISTRADOR" abierto nombre="Ana" alSalir={() => {}} />
      <Empresa />
    </MemoryRouter>,
  )
}

describe('la barra lateral refleja Mi empresa', () => {
  beforeEach(() => {
    vaciarEmpresaActual()
    sessionStorage.clear()
    guardarSesion({ usuarioId: 1, nombre: 'Ana', rol: 'ADMINISTRADOR' })
    servidor = { ...base }
    api.empresa.mockImplementation(async () => ({ ...servidor }))
    api.estadoPin.mockResolvedValue({ configurado: false })
  })

  it('tras guardar un nombre nuevo, la tarjeta lo muestra', async () => {
    const teclado = userEvent.setup()
    // El PUT responde con plan null: la tarjeta no puede quedarse con esa respuesta.
    api.guardarEmpresa.mockImplementation(async (d) => {
      servidor = { ...servidor, nombre: d.nombreComercial, nombreComercial: d.nombreComercial }
      return { ...servidor, plan: null }
    })
    montar()
    await screen.findByText('Comercial Andina S.A.S.')
    const tarjeta = () => document.querySelector('.menu-negocio-texto strong')
    await waitFor(() => expect(tarjeta()).toHaveTextContent('Andina Repuestos'))
    const campo = screen.getByLabelText('Nombre comercial')
    await teclado.clear(campo)
    await teclado.type(campo, 'Nuevo Nombre')
    await teclado.click(screen.getByRole('button', { name: 'Guardar cambios' }))
    await waitFor(() => expect(tarjeta()).toHaveTextContent('Nuevo Nombre'))
  })

  it('tras subir un logo, la tarjeta dibuja la imagen', async () => {
    const teclado = userEvent.setup()
    api.subirLogo.mockImplementation(async () => {
      servidor = { ...servidor, logoUrl: '/api/v1/empresa/logo' }
      return { ...servidor, plan: null }
    })
    const { container } = montar()
    await screen.findByText('Comercial Andina S.A.S.')
    expect(container.querySelector('.menu-negocio img')).toBeNull()
    await teclado.upload(document.querySelector('input[type="file"]'), new File(['x'], 'l.png', { type: 'image/png' }))
    await waitFor(() => expect(container.querySelector('.menu-negocio img')).toHaveAttribute('src', 'blob:/api/v1/empresa/logo'))
  })
})

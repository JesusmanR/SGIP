/**
 * Usuarios y el plan: la línea de uso («3 de 5 usuarios de tu plan») y el rechazo 409 LIMITE_PLAN con su enlace a «Mi plan».
 */
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ErrorApi } from '../../servicios/api.js'
import { apiUsuarios } from '../../servicios/api/usuarios.js'
import { useMiPlan } from '../../hooks/useMiPlan.js'
import { invalidarEmpresaActual } from '../../servicios/empresaActual.js'
import Usuarios from './index.jsx'

vi.mock('../../servicios/api/usuarios.js', () => ({
  apiUsuarios: {
    listar: vi.fn(), ver: vi.fn(), crear: vi.fn(), editar: vi.fn(),
    activar: vi.fn(), desactivar: vi.fn(), desbloquear: vi.fn(),
  },
}))
vi.mock('../../hooks/useMiPlan.js', () => ({ useMiPlan: vi.fn() }))
vi.mock('../../servicios/empresaActual.js', () => ({ invalidarEmpresaActual: vi.fn() }))

const ANA = {
  usuarioId: 7, nombre: 'Ana Pérez', correo: 'ana@tienda.co', rol: 'VENDEDOR',
  activo: true, bloqueado: false, cambioClaveRequerido: false, creadoEn: '2026-09-18T09:14:00',
}
const INACTIVA = { ...ANA, usuarioId: 9, nombre: 'Marta Ríos', activo: false }
const PLAN = (usuarios, limite) => ({ efectivo: 'CRECE', limites: { usuarios: limite, productos: 5000 }, uso: { usuarios, productos: 48 } })
const LIMITE = 'Tu plan Emprende permite 2 usuarios activos. Desactiva uno o mejora tu plan.'

function montar(ruta = '/usuarios') {
  return render(
    <MemoryRouter initialEntries={[ruta]}>
      <Routes>
        <Route path="/usuarios/*" element={<Usuarios />} />
        <Route path="/mi-plan" element={<p>pagina:/mi-plan</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  Object.values(apiUsuarios).forEach((f) => f.mockReset())
  vi.mocked(useMiPlan).mockReset()
  vi.mocked(useMiPlan).mockReturnValue(null)
  vi.mocked(invalidarEmpresaActual).mockReset()
})

describe('línea de uso en la lista', () => {
  it('dice cuántos usuarios activos lleva frente al límite del plan', async () => {
    vi.mocked(useMiPlan).mockReturnValue(PLAN(3, 5))
    apiUsuarios.listar.mockResolvedValue([ANA])
    montar()
    expect(await screen.findByText('3 de 5 usuarios de tu plan')).toBeInTheDocument()
  })

  it('sin datos del plan no pinta la línea', async () => {
    apiUsuarios.listar.mockResolvedValue([ANA])
    montar()
    await screen.findByRole('table', { name: /usuarios/i })
    expect(screen.queryByText(/de tu plan/i)).not.toBeInTheDocument()
  })
})

describe('el límite del plan al crear y activar', () => {
  it('crear: el 409 LIMITE_PLAN va como aviso con el foco y enlace a Mi plan, no bajo el correo', async () => {
    apiUsuarios.crear.mockRejectedValue(new ErrorApi(409, LIMITE, undefined, undefined, 'LIMITE_PLAN'))
    montar('/usuarios/nuevo')
    const u = userEvent.setup()
    await u.type(screen.getByLabelText('Nombre'), 'Nora Díaz')
    await u.type(screen.getByLabelText('Correo'), 'nora@tienda.co')
    await u.selectOptions(screen.getByLabelText('Rol'), 'VENDEDOR')
    await u.type(screen.getByLabelText('Contraseña inicial'), 'inicial123')
    await u.type(screen.getByLabelText('Repite la contraseña'), 'inicial123')
    await u.click(screen.getByRole('button', { name: 'Crear usuario' }))
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent(LIMITE)
    expect(screen.getByLabelText('Correo')).not.toBeInvalid()
    await waitFor(() => expect(alerta.closest('[tabindex="-1"]')).toHaveFocus())
    expect(screen.getByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
  })

  it('crear: un 409 de correo repetido sigue yendo bajo el correo, sin enlace a planes', async () => {
    apiUsuarios.crear.mockRejectedValue(new ErrorApi(409, 'El correo ya existe.'))
    montar('/usuarios/nuevo')
    const u = userEvent.setup()
    await u.type(screen.getByLabelText('Nombre'), 'Nora Díaz')
    await u.type(screen.getByLabelText('Correo'), 'nora@tienda.co')
    await u.selectOptions(screen.getByLabelText('Rol'), 'VENDEDOR')
    await u.type(screen.getByLabelText('Contraseña inicial'), 'inicial123')
    await u.type(screen.getByLabelText('Repite la contraseña'), 'inicial123')
    await u.click(screen.getByRole('button', { name: 'Crear usuario' }))
    await waitFor(() => expect(screen.getByLabelText('Correo')).toBeInvalid())
    expect(screen.queryByRole('link', { name: 'Ver planes' })).not.toBeInTheDocument()
  })

  it('crear con éxito vuelve a pedir el plan, porque el uso cambió', async () => {
    apiUsuarios.crear.mockResolvedValue({ ...ANA, usuarioId: 11 })
    apiUsuarios.ver.mockResolvedValue({ ...ANA, usuarioId: 11 })
    montar('/usuarios/nuevo')
    const u = userEvent.setup()
    await u.type(screen.getByLabelText('Nombre'), 'Nora Díaz')
    await u.type(screen.getByLabelText('Correo'), 'nora@tienda.co')
    await u.selectOptions(screen.getByLabelText('Rol'), 'VENDEDOR')
    await u.type(screen.getByLabelText('Contraseña inicial'), 'inicial123')
    await u.type(screen.getByLabelText('Repite la contraseña'), 'inicial123')
    await u.click(screen.getByRole('button', { name: 'Crear usuario' }))
    await waitFor(() => expect(invalidarEmpresaActual).toHaveBeenCalledTimes(1))
  })

  it('activar: el 409 LIMITE_PLAN muestra su mensaje con el enlace a Mi plan', async () => {
    apiUsuarios.ver.mockResolvedValue(INACTIVA)
    apiUsuarios.activar.mockRejectedValue(new ErrorApi(409, LIMITE, undefined, undefined, 'LIMITE_PLAN'))
    montar('/usuarios/9')
    await userEvent.click(await screen.findByRole('button', { name: 'Activar' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(LIMITE)
    expect(screen.getByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
  })

  it('activar o desactivar con éxito vuelve a pedir el plan', async () => {
    apiUsuarios.ver.mockResolvedValueOnce(INACTIVA).mockResolvedValue({ ...INACTIVA, activo: true })
    apiUsuarios.activar.mockResolvedValue({ ...INACTIVA, activo: true })
    montar('/usuarios/9')
    await userEvent.click(await screen.findByRole('button', { name: 'Activar' }))
    await waitFor(() => expect(invalidarEmpresaActual).toHaveBeenCalledTimes(1))
  })
})

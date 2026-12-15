import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { calcularVistaPrevia } from './calculo.js'
import { PINTURA, TORNILLO, pesos } from './ayuda.js'
import Carrito from './Carrito.jsx'
import { descuentoDe, lineaDeProducto, lineasParaVista } from './venta.js'

const alCambiar = vi.fn()
const alQuitar = vi.fn()
const alCambiarMotivo = vi.fn()
const alCambiarDescuentoTotal = vi.fn()
beforeEach(() => vi.clearAllMocks())

function montar(lineas, extra = {}) {
  const vista = calcularVistaPrevia(lineasParaVista(lineas), descuentoDe(extra.descuentoTotal ?? null))
  return render(
    <Carrito
      lineas={lineas} vista={vista} alCambiar={alCambiar} alQuitar={alQuitar}
      descuentoTotal={{ tipo: 'PORCENTAJE', valor: '' }} alCambiarDescuentoTotal={alCambiarDescuentoTotal}
      motivoEncargo="" alCambiarMotivo={alCambiarMotivo} {...extra}
    />,
  )
}

describe('carrito', () => {
  it('vacío invita a escanear', () => {
    montar([])
    expect(screen.getByText(/escanea o busca un producto/i)).toBeInTheDocument()
  })

  it('muestra el producto, el precio sin impuestos y el total de la línea con impuestos', () => {
    montar([{ ...lineaDeProducto(TORNILLO), cantidad: '2' }])
    const fila = screen.getByRole('row', { name: /tornillo m6/i })
    expect(within(fila).getByText(pesos(10000))).toBeInTheDocument()
    expect(within(fila).getByText(pesos(23800))).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Precio (sin impuestos)' })).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Total con impuestos' })).toBeInTheDocument()
  })

  // En la vista compacta (tarjeta angosta) la fila se reacomoda solo con CSS por estas clases: el DOM, y
  // con él el orden de tabulación, no cambia.
  it('cada celda de la línea lleva su clase y el tabulador va cantidad → descuento → quitar', () => {
    montar([lineaDeProducto(TORNILLO)])
    const fila = screen.getByRole('row', { name: /tornillo m6/i })
    const clases = [...fila.children].map((c) => [...c.classList].find((x) => x.startsWith('caja-linea-')))
    expect(clases).toEqual(['caja-linea-producto', 'caja-linea-cantidad', 'caja-linea-precio', 'caja-linea-descuento', 'caja-linea-total', 'caja-linea-quitar'])
    const orden = [...fila.querySelectorAll('input, select, button')].map((x) => x.getAttribute('aria-label'))
    expect(orden).toEqual(['Cantidad de Tornillo M6', 'Tipo de descuento de Tornillo M6', 'Descuento de Tornillo M6', 'Quitar Tornillo M6'])
  })

  it('cambiar la cantidad y quitar avisan a la pantalla', async () => {
    const [linea] = [lineaDeProducto(TORNILLO)]
    montar([linea])
    await userEvent.type(screen.getByLabelText('Cantidad de Tornillo M6'), '3')
    expect(alCambiar).toHaveBeenCalledWith(linea.clave, { cantidad: '13' })
    await userEvent.click(screen.getByRole('button', { name: 'Quitar Tornillo M6' }))
    expect(alQuitar).toHaveBeenCalledWith(linea.clave)
  })

  it('el descuento de una línea se pide con tipo y valor', async () => {
    const linea = lineaDeProducto(TORNILLO)
    montar([linea])
    await userEvent.selectOptions(screen.getByLabelText('Tipo de descuento de Tornillo M6'), 'PESOS')
    expect(alCambiar).toHaveBeenCalledWith(linea.clave, { descuentoTipo: 'PESOS' })
    await userEvent.type(screen.getByLabelText('Descuento de Tornillo M6'), '5')
    expect(alCambiar).toHaveBeenCalledWith(linea.clave, { descuentoValor: '5' })
  })

  it('si piden más de lo que hay, avisa y ofrece vender como encargo', async () => {
    const linea = { ...lineaDeProducto(PINTURA), cantidad: '5' }
    montar([linea])
    expect(screen.getByText(/hay 3 en existencia; faltan 2/i)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /vender como encargo/i }))
    expect(alCambiar).toHaveBeenCalledWith(linea.clave, { encargo: true })
  })

  it('un encargo pide la fecha de entrega y el motivo', async () => {
    const linea = { ...lineaDeProducto(PINTURA), cantidad: '5', encargo: true }
    montar([linea])
    expect(screen.getByLabelText('Entrega estimada de Pintura blanca')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText(/motivo del encargo/i), 'x')
    expect(alCambiarMotivo).toHaveBeenCalledWith('x')
  })

  it('el descuento de toda la compra tiene su propio campo', async () => {
    montar([lineaDeProducto(TORNILLO)])
    await userEvent.type(screen.getByLabelText('Descuento de toda la compra'), '1')
    expect(alCambiarDescuentoTotal).toHaveBeenCalledWith({ tipo: 'PORCENTAJE', valor: '1' })
  })

  // Decisión del usuario (2026-12-05): el descuento de toda la compra se resta de la base, antes de los impuestos.
  it('el descuento de toda la compra dice, junto al campo, que se resta antes de los impuestos', () => {
    montar([lineaDeProducto(TORNILLO)])
    const nota = screen.getByText('Se descuenta antes de los impuestos.')
    expect(nota.closest('.caja-descuento-total')).not.toBeNull()
    expect(screen.getByLabelText('Descuento de toda la compra')).toHaveAccessibleDescription('Se descuenta antes de los impuestos.')
    expect(screen.getByLabelText('Tipo de descuento de toda la compra')).toHaveAccessibleDescription('Se descuenta antes de los impuestos.')
    // Las líneas no llevan la nota.
    expect(screen.getByLabelText('Descuento de Tornillo M6')).not.toHaveAccessibleDescription()
  })

  it('el tipo y el valor del descuento de una línea van en la misma fila, igual que el de la compra', () => {
    montar([lineaDeProducto(TORNILLO)])
    for (const [tipo, valor] of [['Tipo de descuento de Tornillo M6', 'Descuento de Tornillo M6'], ['Tipo de descuento de toda la compra', 'Descuento de toda la compra']]) {
      const fila = screen.getByLabelText(tipo).closest('.caja-descuento')
      expect(fila).not.toBeNull()
      expect(within(fila).getByLabelText(valor)).toBeInTheDocument()
    }
  })
})

import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { calcularVistaPrevia } from './calculo.js'
import { PINTURA, TORNILLO, pesos } from './ayuda.js'
import TicketVenta from './TicketVenta.jsx'
import { descuentoDe, lineaDeProducto, lineasParaVista } from './venta.js'

// «Lo que lleva»: la lista corta del resumen, como la tirilla de una caja registradora. Se ve junto al
// total y a «Cobrar» aunque la tabla de «01 Productos» quede fuera de la vista.
const alQuitar = vi.fn()
beforeEach(() => vi.clearAllMocks())

const vistaDe = (lineas, descuentoTotal = null) => calcularVistaPrevia(lineasParaVista(lineas), descuentoDe(descuentoTotal))
function elemento(lineas, extra = {}) {
  return <TicketVenta lineas={lineas} vista={extra.vista ?? vistaDe(lineas)} alQuitar={alQuitar} deshabilitado={false} {...extra} />
}
const lista = () => screen.getByRole('list', { name: /lo que lleva/i })
const filaDe = (nombre) => within(lista()).getAllByRole('listitem').find((li) => li.textContent.includes(nombre))

describe('ticket de la venta', () => {
  it('sin productos dice que aún no hay y cuenta cero', () => {
    render(elemento([]))
    expect(screen.getByRole('heading', { name: 'Lo que lleva (0)' })).toBeInTheDocument()
    expect(screen.getByText('Aún no hay productos.')).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: /lo que lleva/i })).not.toBeInTheDocument()
  })

  it('una fila por línea con nombre, cantidad × precio y el total de la línea con impuestos', () => {
    const lineas = [{ ...lineaDeProducto(TORNILLO), cantidad: '2' }, lineaDeProducto(PINTURA)]
    render(elemento(lineas))
    expect(screen.getByRole('heading', { name: 'Lo que lleva (2)' })).toBeInTheDocument()
    expect(within(lista()).getAllByRole('listitem')).toHaveLength(2)
    const tornillo = filaDe('Tornillo M6')
    expect(tornillo).toHaveTextContent(`2 × ${pesos(10000)}`)
    expect(tornillo).toHaveTextContent(pesos(23800))
    expect(filaDe('Pintura blanca')).toHaveTextContent(`1 × ${pesos(20000)}`)
    expect(filaDe('Pintura blanca')).toHaveTextContent(pesos(23800))
  })

  it('las filas van en el orden en que se agregaron, la última abajo', () => {
    // La vista previa las ordena por producto (como el servidor); el ticket no.
    const lineas = [lineaDeProducto(PINTURA), lineaDeProducto(TORNILLO)]
    render(elemento(lineas))
    const nombres = within(lista()).getAllByRole('listitem').map((li) => li.querySelector('.caja-ticket-nombre').textContent)
    expect(nombres).toEqual(['Pintura blanca', 'Tornillo M6'])
  })

  it('«Quitar <producto>» avisa con la clave de esa línea', async () => {
    const lineas = [lineaDeProducto(TORNILLO), lineaDeProducto(PINTURA)]
    render(elemento(lineas))
    await userEvent.click(screen.getByRole('button', { name: 'Quitar Pintura blanca' }))
    expect(alQuitar).toHaveBeenCalledWith(lineas[1].clave)
  })

  it('con la venta quieta (cobrando o con resultado dudoso) no se puede quitar', async () => {
    render(elemento([lineaDeProducto(TORNILLO)], { deshabilitado: true }))
    const quitar = screen.getByRole('button', { name: 'Quitar Tornillo M6' })
    expect(quitar).toBeDisabled()
    await userEvent.click(quitar)
    expect(alQuitar).not.toHaveBeenCalled()
  })

  it('una cantidad a medio escribir no inventa importes', () => {
    render(elemento([{ ...lineaDeProducto(TORNILLO), cantidad: '' }]))
    const fila = filaDe('Tornillo M6')
    expect(fila).toHaveTextContent('Falta la cantidad')
    expect(fila).toHaveTextContent('—')
  })

  it('con un descuento inválido el total de la línea queda en blanco («—»), como en la tabla', () => {
    const lineas = [{ ...lineaDeProducto(TORNILLO), descuentoTipo: 'PESOS', descuentoValor: '999999' }]
    render(elemento(lineas))
    expect(filaDe('Tornillo M6')).toHaveTextContent('—')
  })

  it('la línea recién agregada se resalta; al subir la cantidad de otra, se resalta esa', () => {
    const tornillo = lineaDeProducto(TORNILLO)
    const { rerender } = render(elemento([tornillo]))
    expect(lista().querySelector('.caja-ticket-reciente')).toBeNull()
    const pintura = lineaDeProducto(PINTURA)
    rerender(elemento([tornillo, pintura]))
    expect(filaDe('Pintura blanca')).toHaveClass('caja-ticket-reciente')
    expect(filaDe('Tornillo M6')).not.toHaveClass('caja-ticket-reciente')
    rerender(elemento([{ ...tornillo, cantidad: '2' }, pintura]))
    expect(filaDe('Tornillo M6')).toHaveClass('caja-ticket-reciente')
    expect(filaDe('Pintura blanca')).not.toHaveClass('caja-ticket-reciente')
  })

  it('el nombre de la región es fijo, «Lo que lleva»: la cuenta se ve pero no cambia el nombre', () => {
    const { rerender } = render(elemento([]))
    expect(screen.getByRole('region', { name: 'Lo que lleva' })).toBeInTheDocument()
    rerender(elemento([lineaDeProducto(TORNILLO)]))
    expect(screen.getByRole('region', { name: 'Lo que lleva' })).toHaveTextContent('Lo que lleva (1)')
    expect(screen.getByRole('list', { name: 'Lo que lleva' })).toBeInTheDocument()
  })

  describe('con la lista más alta que su caja', () => {
    // jsdom no mide: se simula una lista que desborda (contenido de 400 px en una caja de 144 px).
    let restaurar
    beforeEach(() => {
      const alto = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'scrollHeight')
      const visible = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'clientHeight')
      Object.defineProperty(HTMLElement.prototype, 'scrollHeight', { configurable: true, get() { return this.classList.contains('caja-ticket-lista') ? 400 : 0 } })
      Object.defineProperty(HTMLElement.prototype, 'clientHeight', { configurable: true, get() { return this.classList.contains('caja-ticket-lista') ? 144 : 0 } })
      restaurar = () => {
        Object.defineProperty(HTMLElement.prototype, 'scrollHeight', alto)
        Object.defineProperty(HTMLElement.prototype, 'clientHeight', visible)
      }
    })
    afterEach(() => restaurar())

    it('se puede desplazar con el teclado: la lista recibe el foco con el tabulador', async () => {
      render(elemento([lineaDeProducto(TORNILLO), lineaDeProducto(PINTURA)]))
      expect(lista()).toHaveAttribute('tabindex', '0')
      await userEvent.tab()
      expect(lista()).toHaveFocus()
    })

    it('también con la venta quieta, cuando los «Quitar» están apagados', () => {
      render(elemento([lineaDeProducto(TORNILLO), lineaDeProducto(PINTURA)], { deshabilitado: true }))
      expect(lista()).toHaveAttribute('tabindex', '0')
    })
  })

  it('si la lista cabe, no suma una parada de tabulador', () => {
    render(elemento([lineaDeProducto(TORNILLO)]))
    expect(lista()).not.toHaveAttribute('tabindex')
  })

  it('quitar una línea no resalta ninguna', () => {
    const tornillo = lineaDeProducto(TORNILLO)
    const pintura = lineaDeProducto(PINTURA)
    const { rerender } = render(elemento([tornillo]))
    rerender(elemento([tornillo, pintura]))
    rerender(elemento([tornillo]))
    expect(lista().querySelector('.caja-ticket-reciente')).toBeNull()
  })
})

import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import TablaOTarjetas from './TablaOTarjetas.jsx'

const columnas = [
  { clave: 'nombre', titulo: 'Producto', principal: true },
  { clave: 'cantidad', titulo: 'Cantidad', numerica: true },
]
const filas = [{ id: 1, nombre: 'Tornillo', cantidad: 3 }, { id: 2, nombre: 'Pintura', cantidad: 1 }]

function pintar() {
  render(<TablaOTarjetas columnas={columnas} filas={filas} claveFila={(f) => f.id} etiqueta="Productos" />)
}

// Cuando el CSS cambia `display` de table/tr/td (celular, carrito compacto), algunos navegadores
// quitan la semántica nativa; los roles explícitos la conservan. Se comprueba el atributo, no solo
// el rol calculado, porque el rol implícito ya existe en jsdom.
describe('TablaOTarjetas: semántica de tabla con roles explícitos', () => {
  it('la tabla, sus grupos y sus filas declaran su rol', () => {
    pintar()
    const tabla = screen.getByRole('table', { name: 'Productos' })
    expect(tabla).toHaveAttribute('role', 'table')
    const grupos = within(tabla).getAllByRole('rowgroup')
    expect(grupos).toHaveLength(2)
    grupos.forEach((g) => expect(g).toHaveAttribute('role', 'rowgroup'))
    const filasDom = within(tabla).getAllByRole('row')
    expect(filasDom).toHaveLength(3)
    filasDom.forEach((f) => expect(f).toHaveAttribute('role', 'row'))
  })

  it('las cabeceras son columnheader, la columna principal es rowheader y el resto cell', () => {
    pintar()
    const cabeceras = screen.getAllByRole('columnheader')
    expect(cabeceras.map((c) => c.textContent)).toEqual(['Producto', 'Cantidad'])
    cabeceras.forEach((c) => expect(c).toHaveAttribute('role', 'columnheader'))
    const principales = screen.getAllByRole('rowheader')
    expect(principales.map((c) => c.textContent)).toEqual(['Tornillo', 'Pintura'])
    principales.forEach((c) => expect(c).toHaveAttribute('role', 'rowheader'))
    const celdas = screen.getAllByRole('cell')
    expect(celdas.map((c) => c.textContent)).toEqual(['3', '1'])
    celdas.forEach((c) => expect(c).toHaveAttribute('role', 'cell'))
  })
})

/** El aviso que recibe quien acaba de crear su cuenta: llega en el estado de la navegación y se ve una sola vez. */
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { BrowserRouter } from 'react-router'
import { afterEach, describe, expect, it } from 'vitest'

import Bienvenida, { useBienvenida } from './Bienvenida.jsx'

const MENSAJE = 'Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.'

function Pagina() {
  const [visible, ocultar] = useBienvenida()
  return <main>{visible && <Bienvenida alCerrar={ocultar} />}<h1>Buenos días, Ana</h1></main>
}

/** Con el historial real del navegador: volver a pintar es lo mismo que recargar la página. */
function pintar() {
  return render(<BrowserRouter><Pagina /></BrowserRouter>)
}
const llegarCon = (estado) => window.history.replaceState({ usr: estado, key: 'k', idx: 0 }, '', '/panel')

afterEach(() => window.history.replaceState(null, '', '/'))

describe('bienvenida', () => {
  it('sin el estado de la navegación no pinta nada', () => {
    llegarCon(null)
    pintar()
    expect(screen.queryByText(MENSAJE)).not.toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('dice que la cuenta quedó lista, ofrece los dos primeros pasos y recibe el foco para que se lea', () => {
    llegarCon({ bienvenida: true })
    pintar()
    const aviso = screen.getByRole('region', { name: MENSAJE })
    expect(within(aviso).getByRole('link', { name: 'Agrega tus productos' })).toHaveAttribute('href', '/catalogo')
    expect(within(aviso).getByRole('link', { name: 'Crea a tus vendedores' })).toHaveAttribute('href', '/usuarios')
    expect(aviso).toHaveFocus()
  })

  it('no aparece al recargar', () => {
    llegarCon({ bienvenida: true })
    const { unmount } = pintar()
    expect(screen.getByText(MENSAJE)).toBeInTheDocument()
    unmount()
    pintar()
    expect(screen.queryByText(MENSAJE)).not.toBeInTheDocument()
  })

  it('«Cerrar aviso» la quita y deja el foco en el título de la página', async () => {
    llegarCon({ bienvenida: true })
    pintar()
    await userEvent.click(screen.getByRole('button', { name: 'Cerrar aviso' }))
    expect(screen.queryByText(MENSAJE)).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus()
  })
})

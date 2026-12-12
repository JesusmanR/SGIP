import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import Icono from './comun/Icono.jsx'
import '../estilos/buscador-global.css'

const MAXIMO = 100

/**
 * Buscador de productos de la barra superior: Enter abre el catálogo ya filtrado
 * (`/catalogo?busqueda=<texto>`). Un texto en blanco no navega y uno largo se corta a 100.
 *
 * En el celular solo se ve un botón de ícono (44 px) que despliega el campo en una fila propia.
 * El administrador de la plataforma no tiene catálogo: no se dibuja.
 */
export default function BuscadorGlobal({ rol }) {
  const navegar = useNavigate()
  const [abierto, setAbierto] = useState(false)
  const [texto, setTexto] = useState('')
  const campo = useRef(null)
  const boton = useRef(null)
  // Quién pidió el foco: abrir el campo lo lleva al campo; cerrarlo con Escape, de vuelta al botón.
  const mover = useRef(null)

  useEffect(() => {
    // Efecto 1: al abrir o cerrar el campo en el celular, el foco sigue al control que corresponde.
    if (mover.current === 'campo') campo.current?.focus()
    else if (mover.current === 'boton') boton.current?.focus()
    mover.current = null
  }, [abierto])

  if (rol === 'SUPER_ADMIN') return null

  function buscar(e) {
    e.preventDefault()
    const limpio = texto.trim().slice(0, MAXIMO).trim()
    if (!limpio) return
    navegar(`/catalogo?${new URLSearchParams({ busqueda: limpio })}`)
    // En el celular el campo se pliega y el foco no puede quedarse en un control que ya no se ve.
    if (abierto) mover.current = 'boton'
    setAbierto(false)
  }

  function alTeclear(e) {
    if (e.key === 'Escape' && abierto) {
      e.stopPropagation()
      mover.current = 'boton'
      setAbierto(false)
    }
  }

  function alternar() {
    mover.current = abierto ? 'boton' : 'campo'
    setAbierto((a) => !a)
  }

  return (
    <form role="search" aria-label="Buscar en todo el sistema" className={`top-search-zona${abierto ? ' top-search-zona--abierta' : ''}`} onSubmit={buscar} onKeyDown={alTeclear}>
      <label className="top-search">
        <Icono nombre="search" tamano={17} />
        <input
          ref={campo}
          type="search"
          aria-label="Buscar productos"
          placeholder="Buscar productos…"
          value={texto}
          autoComplete="off"
          onChange={(e) => setTexto(e.target.value)}
        />
      </label>
      <button
        ref={boton}
        type="button"
        className="top-search-boton"
        aria-label={abierto ? 'Cerrar búsqueda' : 'Buscar productos'}
        aria-expanded={abierto}
        onClick={alternar}
      >
        <Icono nombre={abierto ? 'close' : 'search'} tamano={20} />
      </button>
    </form>
  )
}

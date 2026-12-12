import { useState } from 'react'
import { aplicarTema, guardarTema } from '../servicios/tema.js'
import Icono from './comun/Icono.jsx'

/**
 * Botón de la barra superior que alterna entre modo claro y oscuro. Muestra el ícono de a dónde
 * llevará (luna en claro, sol en oscuro) y su nombre dice lo mismo, para el lector de pantalla.
 * El estado de partida es el que ya puso `iniciarTema()` en la raíz del documento.
 */
export default function BotonTema() {
  const [oscuro, setOscuro] = useState(() => document.documentElement.getAttribute('data-tema') === 'oscuro')

  function alternar() {
    const siguiente = oscuro ? 'claro' : 'oscuro'
    aplicarTema(siguiente)
    guardarTema(siguiente)
    setOscuro(!oscuro)
  }

  return (
    <button
      type="button"
      className="boton-tema"
      aria-label={oscuro ? 'Activar modo claro' : 'Activar modo oscuro'}
      onClick={alternar}
    >
      <Icono nombre={oscuro ? 'sun' : 'moon'} />
    </button>
  )
}

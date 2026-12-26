import { useEffect, useRef, useState } from 'react'
import { cargarGoogle, clienteGoogle } from '../../servicios/google.js'
import '../../estilos/comun.css'

// El ancho lo pide Google en píxeles, entre 200 y 400; sin medida (antes de pintar), el máximo.
const ANCHO_MINIMO = 200
const ANCHO_MAXIMO = 400

const TEXTO = { ingreso: 'signin_with', registro: 'signup_with' }

// Google pide un solo `initialize` por página: se hace una vez por ID de cliente y por carga, y la credencial se
// entrega al botón que esté en pantalla (el del acceso o el del registro) a través de `receptor`.
let inicializadoCon = null
let receptor = null

function inicializar(clienteId) {
  if (inicializadoCon === clienteId) return
  globalThis.google.accounts.id.initialize({
    client_id: clienteId,
    callback: (respuesta) => receptor?.(respuesta?.credential),
  })
  inicializadoCon = clienteId
}

/**
 * El botón oficial de Google («Iniciar sesión con Google» o «Registrarse con Google»), con su divisor «o».
 *
 * Sin ID de cliente, o si el script de Google no carga, no pinta nada y no avisa: un botón que no funciona es peor
 * que ninguno, y el formulario de siempre sigue ahí. El botón lo dibuja Google en su propio marco y no se recolorea
 * (lo exige su guía de marca): SGIP solo elige entre su versión clara y la oscura, según el tema.
 *
 * `alRecibir(credencial)` recibe el ID token que devuelve Google; qué hacer con él lo decide la pantalla.
 * `divisor` dice si la línea «o» va arriba (bajo un formulario) o abajo (sobre él).
 */
export default function BotonGoogle({ accion, alRecibir, divisor = 'arriba' }) {
  const [clienteId, setClienteId] = useState(null)
  const contenedor = useRef(null)
  // Google guarda el callback de `initialize`: con la referencia, siempre llama al `alRecibir` de la última pintada.
  const recibir = useRef(alRecibir)
  useEffect(() => { recibir.current = alRecibir })

  // Efecto: averigua si hay ID y, solo entonces, carga el script. Un fallo deja el botón sin pintar.
  useEffect(() => {
    let vigente = true
    clienteGoogle()
      .then(async (id) => {
        if (!id) return
        await cargarGoogle()
        if (vigente) setClienteId(id)
      })
      .catch(() => {})
    return () => { vigente = false }
  }, [])

  // Efecto: mientras este botón está en pantalla, es él quien recibe la credencial.
  useEffect(() => {
    const propio = (credencial) => recibir.current?.(credencial)
    receptor = propio
    return () => { if (receptor === propio) receptor = null }
  }, [])

  // Efecto: con el contenedor ya en la página, Google dibuja ahí su botón.
  useEffect(() => {
    const destino = contenedor.current
    if (!clienteId || !destino) return
    inicializar(clienteId)
    const id = globalThis.google.accounts.id
    const medido = destino.clientWidth || ANCHO_MAXIMO
    const oscuro = document.documentElement.getAttribute('data-tema') === 'oscuro'
    destino.replaceChildren()
    id.renderButton(destino, {
      type: 'standard',
      theme: oscuro ? 'filled_black' : 'outline',
      size: 'large',
      text: TEXTO[accion] ?? TEXTO.ingreso,
      shape: 'rectangular',
      logo_alignment: 'center',
      locale: 'es',
      width: Math.min(ANCHO_MAXIMO, Math.max(ANCHO_MINIMO, Math.floor(medido))),
    })
  }, [clienteId, accion])

  if (!clienteId) return null
  // Un separador con nombre: el lector dice «separador, o» y no lee una «o» suelta.
  const linea = <div className="google-divisor" role="separator" aria-label="o"><span>o</span></div>
  return (
    <div className={`google--divisor-${divisor}`}>
      {divisor === 'arriba' && linea}
      <div ref={contenedor} className="google-boton" />
      {divisor === 'abajo' && linea}
    </div>
  )
}

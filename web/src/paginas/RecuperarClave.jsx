import { useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import Aviso from '../componentes/comun/Aviso.jsx'
import Campo from '../componentes/comun/Campo.jsx'
import MarcaSgip from '../componentes/comun/MarcaSgip.jsx'
import { api, ErrorApi } from '../servicios/api.js'
import EntradaClave from './acceso/EntradaClave.jsx'
import '../estilos/acceso.css'

const MINIMO = 8
const LARGO_CODIGO = 6
/** Lo que la pantalla hace esperar entre un código y el siguiente, para no empujar a pedir de más. */
const ESPERA_SEGUNDOS = 60
const AVISO_LISTO = 'Listo. Ya puedes entrar con tu contraseña nueva.'

/**
 * Recuperar la contraseña, en dos pasos: el correo y después el código que
 * llegó a ese correo con la contraseña nueva.
 *
 * Es pública: no hay sesión. El servidor responde lo mismo exista o no el
 * correo, así que esta pantalla tampoco dice si el correo está registrado:
 * muestra el mensaje del servidor tal cual. Al terminar no inicia sesión,
 * vuelve al acceso con un aviso.
 */
export default function RecuperarClave() {
  useEffect(() => {
    document.title = 'Recuperar contraseña · SGIP'
    return () => { document.title = 'SGIP' }
  }, [])
  const navegar = useNavigate()
  const [paso, setPaso] = useState(1)
  const [correo, setCorreo] = useState('')
  const [mensaje, setMensaje] = useState(null)
  const [error, setError] = useState(null)
  const [enviando, setEnviando] = useState(false)
  const [espera, setEspera] = useState(0)
  const [codigo, setCodigo] = useState('')
  const [nueva, setNueva] = useState('')
  const [repetida, setRepetida] = useState('')
  const [noCoincide, setNoCoincide] = useState(null)
  const [envios, setEnvios] = useState(0)
  const campoRepetida = useRef(null)
  const campoCodigo = useRef(null)
  const campoCorreo = useRef(null)
  const idMensaje = useId()

  // Cuenta atrás hasta poder pedir otro código; se detiene sola en cero.
  const esperando = espera > 0
  useEffect(() => {
    if (!esperando) return undefined
    const id = setInterval(() => setEspera((s) => Math.max(0, s - 1)), 1000)
    return () => clearInterval(id)
  }, [esperando])

  // Cada paso lleva el foco a su primer campo: el código al avanzar, el correo al volver.
  const primeraVez = useRef(true)
  useEffect(() => {
    if (primeraVez.current) { primeraVez.current = false; return }
    (paso === 2 ? campoCodigo : campoCorreo).current?.focus()
  }, [paso])

  /** Paso 1: pide el código al correo. El servidor responde igual exista o no el correo; se avanza al paso 2 y se inicia la espera. */
  async function pedirCodigo() {
    setError(null)
    setEnviando(true)
    try {
      const respuesta = await api.pedirCodigoRecuperacion(correo.trim())
      setMensaje(respuesta?.mensaje ?? null)
      setEspera(ESPERA_SEGUNDOS)
      setPaso(2)
    } catch (e) {
      setError(e instanceof ErrorApi ? e.message : 'No se pudo conectar con el servidor.')
    } finally {
      setEnviando(false)
    }
  }

  /** Envío del formulario del paso 1. */
  function enviarCorreo(evento) {
    evento.preventDefault()
    pedirCodigo()
  }

  /** Paso 2: comprueba la repetición, manda correo + código + contraseña nueva y, si sale bien, vuelve al acceso con un aviso. */
  async function confirmar(evento) {
    evento.preventDefault()
    setError(null)
    if (nueva !== repetida) {
      setNoCoincide('Las contraseñas no coinciden.')
      campoRepetida.current?.focus()
      return
    }
    setEnvios((n) => n + 1)
    setEnviando(true)
    try {
      const respuesta = await api.confirmarRecuperacion({ correo: correo.trim(), codigo, nueva })
      navegar('/acceso', { replace: true, state: { aviso: respuesta?.mensaje || AVISO_LISTO } })
    } catch (e) {
      // El 400 trae su texto (código malo o vencido, contraseña muy corta): se muestra tal cual.
      setError(e instanceof ErrorApi ? e.message : 'No se pudo conectar con el servidor.')
      setEnviando(false)
    }
  }

  /** Vuelve al paso 1 y borra todo lo escrito del paso 2. */
  function cambiarCorreo() {
    setPaso(1)
    setError(null)
    setMensaje(null)
    setCodigo('')
    setNueva('')
    setRepetida('')
    setNoCoincide(null)
  }

  return (
    <main className="acceso acceso--clave">
      <MarcaSgip variante="acceso" />
      {paso === 1 ? (
        <form className="tarjeta" onSubmit={enviarCorreo}>
          <h1>Recupera tu contraseña</h1>
          <p className="sub">Escribe el correo con el que entras a SGIP.</p>

          {error && <Aviso tipo="peligro">{error}</Aviso>}

          <Campo etiqueta="Correo">
            <input
              ref={campoCorreo}
              type="email"
              value={correo}
              onChange={(e) => setCorreo(e.target.value)}
              autoComplete="username"
              maxLength={254}
              required
            />
          </Campo>

          <div className="acciones-formulario">
            <button className="boton" type="submit" disabled={enviando}>
              {enviando ? 'Enviando…' : 'Enviar código'}
            </button>
          </div>
          <p className="acceso-pie"><Link className="enlace" to="/acceso">Volver a iniciar sesión</Link></p>
        </form>
      ) : (
        <form className="tarjeta" onSubmit={confirmar}>
          <h1>Elige tu contraseña nueva</h1>
          <p className="sub">Escribe el código de 6 dígitos que te llegó y la contraseña nueva.</p>

          {mensaje && <div id={idMensaje}><Aviso tipo="info">{mensaje}</Aviso></div>}
          {error && <Aviso tipo="peligro">{error}</Aviso>}

          <div className="acceso-cuenta acceso-cuenta--correo">
            <span className="acceso-nombre">{correo.trim()}</span>
            <button type="button" className="enlace acceso-cambiar" onClick={cambiarCorreo}>
              Cambiar correo
            </button>
          </div>

          <Campo etiqueta="Código de 6 dígitos">
            <input
              ref={campoCodigo}
              aria-describedby={mensaje ? idMensaje : undefined}
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="[0-9]{6}"
              value={codigo}
              onChange={(e) => setCodigo(e.target.value.replace(/\D/g, '').slice(0, LARGO_CODIGO))}
              required
            />
          </Campo>

          <Campo etiqueta="Contraseña nueva" ayuda={`Al menos ${MINIMO} caracteres.`}>
            <EntradaClave
              nombre="contraseña nueva"
              reinicio={envios}
              maxLength={100}
              value={nueva}
              onChange={(e) => { setNueva(e.target.value); setNoCoincide(null) }}
              autoComplete="new-password"
              minLength={MINIMO}
              required
            />
          </Campo>

          <Campo etiqueta="Repite la contraseña nueva" motivo={noCoincide} rol="alert">
            <EntradaClave
              nombre="repetición de la contraseña nueva"
              reinicio={envios}
              entradaRef={campoRepetida}
              maxLength={100}
              value={repetida}
              onChange={(e) => { setRepetida(e.target.value); setNoCoincide(null) }}
              autoComplete="new-password"
              minLength={MINIMO}
              required
            />
          </Campo>

          <div className="acciones-formulario">
            <button className="boton" type="submit" disabled={enviando}>
              {enviando ? 'Guardando…' : 'Cambiar contraseña'}
            </button>
          </div>

          <p className="acceso-pie">
            ¿No te llegó?{' '}
            <button
              type="button"
              className="enlace"
              disabled={espera > 0 || enviando}
              onClick={pedirCodigo}
            >
              Pedir otro código{espera > 0 ? ` (en ${espera} s)` : ''}
            </button>
          </p>
        </form>
      )}
    </main>
  )
}

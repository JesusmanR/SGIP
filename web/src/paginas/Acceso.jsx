import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import Aviso from '../componentes/comun/Aviso.jsx'
import Campo from '../componentes/comun/Campo.jsx'
import { api, ErrorApi } from '../servicios/api.js'
import { guardarSesion, inicioSegunRol } from '../servicios/sesion.js'
import EntradaClave from './acceso/EntradaClave.jsx'
import '../estilos/acceso.css'

/**
 * Pantalla P-01 · Acceso.
 *
 * El diseño de referencia trae «Crear cuenta», «Continuar con Google»,
 * «Mantener sesión iniciada» y perfiles de demostración. Ninguno existe en
 * el backend (no hay registro público ni otro proveedor, y la sesión muere
 * con la pestaña), así que no se muestran. «¿Olvidaste tu contraseña?» sí:
 * lleva a /recuperar-clave, que al terminar vuelve aquí con un aviso.
 */
export default function Acceso() {
  useEffect(() => {
    // Efecto: pone el título de la pestaña mientras la pantalla está visible.
    document.title = 'Acceso · SGIP'
    // El armazón no pone título en la primera carga: sin esto se quedaría el de acceso.
    return () => { document.title = 'SGIP' }
  }, [])
  const [correo, setCorreo] = useState('')
  const [clave, setClave] = useState('')
  const [error, setError] = useState(null)
  const [enviando, setEnviando] = useState(false)
  const [envios, setEnvios] = useState(0)
  const navegar = useNavigate()
  const location = useLocation()
  // El aviso viaja en el estado de la navegación; se guarda y se limpia para que no reaparezca al recargar.
  const [aviso] = useState(() => location.state?.aviso)
  const limpiado = useRef(false)
  useEffect(() => {
    if (!aviso || limpiado.current) return
    limpiado.current = true
    navegar(location.pathname, { replace: true, state: null })
  }, [aviso, navegar, location.pathname])

  /** Inicia sesión: 1. manda correo y clave a la API, 2. guarda la sesión que responde, 3. navega al inicio según el rol. */
  async function enviar(evento) {
    evento.preventDefault()
    setError(null)
    setEnvios((n) => n + 1)
    setEnviando(true)
    try {
      const sesion = await api.entrar(correo, clave)
      guardarSesion(sesion)
      // El administrador entra al panel y los demás al catálogo. La
      // regla vive en `inicioSegunRol` porque hay tres sitios que la
      // deciden y repetirla sería suficiente para que entrar y recargar
      // llevaran a pantallas distintas.
      navegar(inicioSegunRol(sesion), { replace: true })
    } catch (e) {
      // El backend no distingue entre correo inexistente, clave errada y
      // cuenta bloqueada, y el front tampoco debe hacerlo: decir cuál falló
      // confirma qué correos están registrados. Su texto se muestra tal cual.
      setError(e instanceof ErrorApi ? e.message : 'No se pudo conectar con el servidor.')
    } finally {
      setEnviando(false)
    }
  }

  return (
    <main className="acceso acceso--ingreso">
      <section className="acceso-formulario">
        <p className="acceso-logo">SGIP</p>
        <form onSubmit={enviar}>
          <p className="acceso-rotulo">Bienvenido de nuevo</p>
          <h1>Inicia sesión en tu cuenta</h1>
          <p className="sub">Ingresa tus datos para continuar a tu espacio de trabajo.</p>

          {aviso && !error && <Aviso tipo="exito">{aviso}</Aviso>}
          {error && <Aviso tipo="peligro">{error}</Aviso>}

          <Campo etiqueta="Correo">
            <input
              type="email"
              value={correo}
              onChange={(e) => setCorreo(e.target.value)}
              autoComplete="username"
              required
            />
          </Campo>

          {/* El enlace va tras el campo en el orden de tabulación (correo, contraseña, mostrar, olvidé,
              entrar): quien escribe no se detiene en él. El CSS lo sube a la fila de la etiqueta. */}
          <div className="acceso-campo-clave">
            <Campo etiqueta="Contraseña">
              <EntradaClave
                nombre="contraseña"
                reinicio={envios}
                value={clave}
                onChange={(e) => setClave(e.target.value)}
                autoComplete="current-password"
                required
              />
            </Campo>
            <Link className="enlace acceso-olvido" to="/recuperar-clave">¿Olvidaste tu contraseña?</Link>
          </div>

          <button className="boton" type="submit" disabled={enviando}>
            {enviando ? 'Iniciando sesión…' : 'Iniciar sesión'}
          </button>
        </form>
      </section>

      <aside className="acceso-marca">
        <p className="acceso-logo">SGIP</p>
        <p className="acceso-rotulo">Inventario inteligente</p>
        <p className="acceso-lema">
          Control total.<br />Decisiones más <em>claras.</em>
        </p>
        <p className="acceso-descripcion">Sistema de gestión de inventario y precios.</p>
      </aside>
    </main>
  )
}

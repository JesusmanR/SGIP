import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import Aviso from '../../componentes/comun/Aviso.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import { apiPlataformaEmpresas } from '../../servicios/api/plataforma-empresas.js'
import Campo from '../../componentes/comun/Campo.jsx'
import '../../estilos/plataforma-empresas.css'

// Alta de una empresa con su primer administrador (el estado inicial «en prueba» lo fija el servidor).
const FORMA_DE_CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const VACIO = {
  tipoDocumento: 'NIT', nit: '', razonSocial: '', correoContacto: '', telefono: '', ciudad: '',
  administradorNombre: '', administradorCorreo: '', administradorClave: '', repite: '',
}

/**
 * El servidor responde 409 al NIT repetido y también al correo del administrador
 * repetido, con el mismo título; lo que dice cuál es el `type` del problema
 * (ManejadorErrores). Un 409 con otro tipo, o sin él, cae en el aviso de arriba,
 * que sigue diciendo lo que pasó, y no en un campo equivocado.
 */
// Errores del servidor que corresponden a un campo concreto (por su `type` de ProblemDetail), para marcarlo en su sitio.
const CAMPO_POR_TIPO = {
  'urn:sgip:nit-repetido': 'nit',
  'urn:sgip:empresa:documento-invalido': 'nit',
  'urn:sgip:correo-repetido': 'administradorCorreo',
}

const largo = (texto, max, nombre) => (texto.length > max ? `${nombre} no puede pasar de ${max} caracteres.` : null)

/** Por qué no se puede enviar lo escrito, campo por campo, en el orden de la pantalla. */
/** Validación local de cada campo (guía; el servidor vuelve a validar). */
function motivos(d) {
  const nit = d.nit.trim()
  const razon = d.razonSocial.trim()
  const contacto = d.correoContacto.trim()
  const nombre = d.administradorNombre.trim()
  const correo = d.administradorCorreo.trim()
  return {
    nit: nit === '' ? 'Escribe el número del documento.' : largo(nit, 40, 'El número'),
    razonSocial: razon === '' ? 'Escribe la razón social.' : largo(razon, 160, 'La razón social'),
    correoContacto: contacto !== '' && !FORMA_DE_CORREO.test(contacto)
      ? 'Escribe un correo válido, como contacto@tienda.com.' : largo(contacto, 120, 'El correo'),
    telefono: largo(d.telefono.trim(), 20, 'El teléfono'),
    ciudad: largo(d.ciudad.trim(), 80, 'La ciudad'),
    administradorNombre: nombre === '' ? 'Escribe el nombre del administrador.' : largo(nombre, 120, 'El nombre'),
    administradorCorreo: correo === '' ? 'Escribe el correo del administrador.'
      : !FORMA_DE_CORREO.test(correo) ? 'Escribe un correo válido, como nombre@tienda.com.' : largo(correo, 120, 'El correo'),
    // El DTO exige que no sea solo espacios (@NotBlank): ocho espacios no son una contraseña.
    administradorClave: d.administradorClave.trim() === '' ? 'Escribe la contraseña inicial.'
      : d.administradorClave.length < 8 ? 'La contraseña debe tener al menos 8 caracteres.'
        : largo(d.administradorClave, 100, 'La contraseña'),
    repite: d.administradorClave !== '' && d.repite !== d.administradorClave ? 'No coincide con la contraseña.' : null,
  }
}

/**
 * Pantalla 71 · alta de una empresa con su primer administrador (RF-01).
 * Es una sola operación en el servidor. La empresa nace «en prueba»: el
 * estado no se elige aquí. La contraseña inicial se vacía de la memoria del
 * formulario antes de salir y nada la vuelve a mostrar.
 */
export default function FormularioEmpresa() {
  const navegar = useNavigate()
  const [datos, setDatos] = useState(VACIO)
  const [intentos, setIntentos] = useState(0)
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState(null)
  const [conflictos, setConflictos] = useState({})
  const formulario = useRef(null)
  const aviso = useRef(null)
  const enCurso = useRef(false)

  const fallos = motivos(datos)
  // Lo que dijo el servidor va primero: es lo que impide enviar, y se quita al editar su campo.
  // Se muestra primero el conflicto que dijo el servidor y, tras el primer intento de enviar, el error local del campo.
  const ver = (campo) => conflictos[campo] ?? (intentos > 0 ? fallos[campo] : null)

  // Solo al enviar, no al limpiar un conflicto: si no, corregir un campo le quitaría el foco.
  useEffect(() => {
    if (intentos > 0) formulario.current?.querySelector('[aria-invalid="true"]')?.focus()
  }, [intentos])

  useEffect(() => {
    if (error) aviso.current?.focus()
  }, [error])

  const cambiar = (campo) => (e) => {
    const valor = e.target.value
    setDatos((d) => ({ ...d, [campo]: valor }))
    setConflictos((previos) => {
      if (!(campo in previos)) return previos
      const resto = { ...previos }
      delete resto[campo]
      return resto
    })
  }

  /** Da de alta la empresa: valida, la crea con su administrador, borra las contraseñas del estado y navega a la ficha con un aviso; los conflictos (NIT o correo repetidos) se marcan en su campo. */
  async function enviar(e) {
    e.preventDefault()
    if (enCurso.current) return
    setIntentos((n) => n + 1)
    setError(null)
    if (Object.values(fallos).some(Boolean) || Object.keys(conflictos).length > 0) return

    enCurso.current = true
    setEnviando(true)
    try {
      const creada = await apiPlataformaEmpresas.darDeAlta({
        ...datos,
        nit: datos.nit.trim(),
        razonSocial: datos.razonSocial.trim(),
        administradorNombre: datos.administradorNombre.trim(),
        administradorCorreo: datos.administradorCorreo.trim(),
      })
      setDatos((d) => ({ ...d, administradorClave: '', repite: '' }))
      navegar(`/plataforma/empresas/${creada.empresaId}`, {
        state: {
          aviso: 'Empresa creada. Su administrador entra con la contraseña inicial que escribiste '
            + 'y el sistema le pedirá cambiarla la primera vez. La empresa empieza en prueba.',
        },
      })
    } catch (err) {
      enCurso.current = false
      setEnviando(false)
      const campo = err.estado === 409 || err.estado === 400 ? (CAMPO_POR_TIPO[err.tipo] ?? null) : null
      if (campo) {
        setConflictos((previos) => ({ ...previos, [campo]: err.message }))
        setIntentos((n) => n + 1)
      } else {
        setError(err.message || 'No se pudo completar la operación.')
      }
    }
  }

  const texto = (campo, etiqueta) => (
    <Campo etiqueta={etiqueta} motivo={ver(campo)}>
      <input type="text" autoComplete="off" value={datos[campo]} onChange={cambiar(campo)} />
    </Campo>
  )
  const correo = (campo, etiqueta) => (
    <Campo etiqueta={etiqueta} motivo={ver(campo)}>
      <input type="email" autoComplete="off" value={datos[campo]} onChange={cambiar(campo)} />
    </Campo>
  )
  const clave = (campo, etiqueta) => (
    <Campo etiqueta={etiqueta} motivo={ver(campo)}>
      <input type="password" autoComplete="new-password" value={datos[campo]} onChange={cambiar(campo)} />
    </Campo>
  )

  return (
    <div className="contenido plataforma-empresas">
      <p className="volver"><Link to="/plataforma/empresas">Volver a empresas</Link></p>
      <EncabezadoPagina
        titulo="Nueva empresa"
        subtitulo="Registra la tienda y a la persona que la va a administrar. Las dos cosas se crean juntas."
      />

      <form className="empresas-formulario" onSubmit={enviar} noValidate ref={formulario}>
        {error && (
          <div tabIndex={-1} ref={aviso} className="aviso-foco">
            <Aviso tipo="peligro">{error}</Aviso>
          </div>
        )}

        <TarjetaSeccion numero="01" titulo="La empresa">
          <Campo etiqueta="Tipo de documento">
            <select value={datos.tipoDocumento} onChange={cambiar('tipoDocumento')}>
              <option value="NIT">NIT</option>
              <option value="CC">CC (cédula)</option>
            </select>
          </Campo>
          <Campo etiqueta="Número" ayuda="Escribe solo el número, sin el dígito de verificación." motivo={ver('nit')}>
            <input type="text" inputMode="numeric" autoComplete="off" maxLength={40} value={datos.nit} onChange={cambiar('nit')} />
          </Campo>
          {texto('razonSocial', 'Razón social')}
          {correo('correoContacto', 'Correo de contacto (opcional)')}
          {texto('telefono', 'Teléfono (opcional)')}
          {texto('ciudad', 'Ciudad (opcional)')}
        </TarjetaSeccion>

        <TarjetaSeccion numero="02" titulo="Su primer administrador">
          {texto('administradorNombre', 'Nombre del administrador')}
          {correo('administradorCorreo', 'Correo del administrador')}
          <p className="nota">
            Es la contraseña con la que entra la primera vez. El sistema le pedirá cambiarla en esa primera
            entrada. Entrégasela por un medio privado: esta pantalla no la vuelve a mostrar.
          </p>
          {clave('administradorClave', 'Contraseña inicial')}
          {clave('repite', 'Repite la contraseña')}
        </TarjetaSeccion>

        <div className="empresas-acciones">
          <button type="submit" className="boton" disabled={enviando}>
            {enviando ? 'Dando de alta…' : 'Dar de alta'}
          </button>
          <Link to="/plataforma/empresas" className="boton secundario enlace-boton">Cancelar</Link>
        </div>
      </form>
    </div>
  )
}

import { useEffect, useId } from 'react'
import { Link } from 'react-router'
import MarcaSgip from '../../componentes/comun/MarcaSgip.jsx'
import { TERMINOS } from './terminos.js'
import '../../estilos/acceso.css'

/** Un dato del responsable, o el aviso de que falta: la página nunca lo inventa ni lo esconde. */
function Dato({ nombre, valor }) {
  return (
    <div>
      <dt>{nombre}</dt>
      <dd>{valor ?? <em>Por completar antes de publicar</em>}</dd>
    </div>
  )
}

function Seccion({ titulo, children }) {
  const id = useId()
  return (
    <section aria-labelledby={id}>
      <h2 id={id}>{titulo}</h2>
      {children}
    </section>
  )
}

/**
 * Los términos de uso y la política de datos (/terminos). Es pública y se lee igual con o sin sesión: se abre
 * desde el registro, en otra pestaña, y desde el pie de la landing. Todo el texto está en `terminos.js`.
 */
export default function Terminos() {
  useEffect(() => {
    document.title = 'Términos y política de datos · SGIP'
    return () => { document.title = 'SGIP' }
  }, [])
  const { version, fecha, responsable, secciones } = TERMINOS

  return (
    <main className="acceso acceso--terminos">
      <article>
        <MarcaSgip variante="acceso" />
        <h1>Términos de uso y política de datos</h1>
        <p className="sub">Versión {version}, del {fecha}.</p>

        <Seccion titulo="Quién responde por SGIP">
          <dl className="terminos-responsable">
            <Dato nombre="Nombre" valor={responsable.nombre} />
            <Dato nombre="Documento" valor={responsable.documento} />
            <Dato nombre="Correo" valor={responsable.correo} />
          </dl>
        </Seccion>

        {secciones.map(({ titulo, parrafos }) => (
          <Seccion key={titulo} titulo={titulo}>
            {parrafos.map((p) => <p key={p}>{p}</p>)}
          </Seccion>
        ))}

        <p className="acceso-pie"><Link className="enlace" to="/">Ir al inicio de SGIP</Link></p>
      </article>
    </main>
  )
}

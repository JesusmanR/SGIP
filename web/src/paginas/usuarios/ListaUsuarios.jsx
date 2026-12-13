import { Link } from 'react-router'
import Avatar from '../../componentes/comun/Avatar.jsx'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import Paginacion from '../../componentes/comun/Paginacion.jsx'
import TablaOTarjetas from '../../componentes/comun/TablaOTarjetas.jsx'
import UsoDelPlan from '../../componentes/UsoDelPlan.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { apiUsuarios } from '../../servicios/api/usuarios.js'
import EstadoUsuario from './EstadoUsuario.jsx'
import { etiquetaDeRol } from './roles.js'
import '../../estilos/usuarios.css'

const COLUMNAS = [
  {
    clave: 'nombre', titulo: 'Nombre', principal: true,
    render: (u) => (
      <span className="nombre-con-avatar">
        <Avatar nombre={u.nombre} />
        <Link to={`/usuarios/${u.usuarioId}`}>{u.nombre}</Link>
      </span>
    ),
  },
  { clave: 'correo', titulo: 'Correo' },
  { clave: 'rol', titulo: 'Rol', render: (u) => <InsigniaEstado tono="neutro">{etiquetaDeRol(u.rol)}</InsigniaEstado> },
  { clave: 'estado', titulo: 'Estado', render: (u) => <EstadoUsuario usuario={u} /> },
  {
    clave: 'acciones', titulo: 'Acciones',
    render: (u) => (
      <Link to={`/usuarios/${u.usuarioId}/editar`} className="boton secundario enlace-boton" aria-label={`Editar a ${u.nombre}`}>
        Editar
      </Link>
    ),
  },
]

const NUEVO = (
  <Link to="/usuarios/nuevo" className="boton enlace-boton">Nuevo usuario</Link>
)

/** Pantalla P-20 · lista de usuarios de la empresa. */
export default function ListaUsuarios() {
  const { datos, cargando, error, sinPermiso, recargar } = useDatos(() => apiUsuarios.listar(), [])

  let cuerpo
  if (sinPermiso) cuerpo = <EstadoSinPermiso />
  else if (error) cuerpo = <EstadoError error={error} alReintentar={recargar} />
  else if (cargando && !datos) cuerpo = <EstadoCarga mensaje="Cargando usuarios…" />
  else if (datos.length === 0) {
    cuerpo = (
      <EstadoVacio
        titulo="Todavía no hay usuarios"
        detalle="Crea el primero para que pueda entrar al sistema."
      />
    )
  } else {
    cuerpo = (
      <>
        <TablaOTarjetas
          etiqueta="Usuarios"
          columnas={COLUMNAS}
          filas={datos}
          claveFila={(u) => u.usuarioId}
        />
        {/* La API devuelve todos los usuarios: Paginacion solo muestra el total, no hay páginas que cambiar. */}
        <Paginacion
          etiqueta="Usuarios" pagina={0} total={datos.length} tamano={datos.length}
          singular="usuario" plural="usuarios" alCambiar={() => {}}
        />
      </>
    )
  }

  return (
    <div className="contenido usuarios-pagina">
      <EncabezadoPagina
        titulo="Usuarios"
        subtitulo="Las personas que entran al sistema de tu negocio."
        acciones={sinPermiso ? null : NUEVO}
      />
      {!sinPermiso && <UsoDelPlan que="usuarios" />}
      {cuerpo}
    </div>
  )
}

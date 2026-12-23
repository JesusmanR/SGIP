# Cliente de escritorio

**No se construye aparte.** La app del computador es el front web, instalado
como app desde Chrome o Edge (botón «Instalar SGIP» del menú): el mismo
código y la misma versión que la web. Ver
`../docs/decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md`.

Esta carpeta se conserva solo para que quien venga del plan anterior (React
Native, ADR-0010) encuentre a dónde fue esa decisión. Antes aquí vivía el
módulo administrativo en Java Swing de la fase previa, que no se migró: su
función la asume el front web.

- **Vender sin internet** era el motivo de este cliente y sigue sin construir.
  La web instalable no lo resuelve: la caja exige conexión. El diseño de la
  cola con idempotencia, y lo delicado del almacén local (una sola empresa,
  precios que envejecen), está en
  `../docs/decisiones/ADR-0012-operacion-sin-conexion.md`.

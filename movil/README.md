# Cliente móvil

**No se construye aparte.** La app del celular es el front web, instalado
como app: el mismo código y la misma versión que la web. Ver
`../docs/decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md`.

Esta carpeta se conserva solo para que quien venga del plan anterior (React
Native, ADR-0010) encuentre a dónde fue esa decisión.

- **Instalar en el celular** exige que SGIP esté publicado en internet con
  HTTPS. Mientras corra solo en local, se instala en el computador. Los pasos
  para Android y iPhone están en
  `../docs/manual-de-usuario/04-preguntas-frecuentes.md`.
- **Vender sin internet** era el motivo de este cliente y sigue sin construir.
  La web instalable no lo resuelve: la caja exige conexión. El diseño de la
  cola con idempotencia está en
  `../docs/decisiones/ADR-0012-operacion-sin-conexion.md`.

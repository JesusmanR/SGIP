# SGIP · Documentación

Todo se lee en VS Code con la vista previa de Markdown (`Ctrl+Mayús+V`): solo hace falta Markdown e imágenes.

## Por dónde empezar

| Si quieres... | Lee |
|---|---|
| Saber **qué hace el sistema y cómo se usa** | [Manual de usuario](manual-de-usuario/README.md) |
| Saber **qué casos de uso cubre** | [Casos de uso](casos-de-uso/README.md) |
| Ver **cómo se ve** cada pantalla | [Pantallas actuales y mockups](mockups/pantallas-actuales/README.md) |
| Entender **cómo está construido** | [Manual técnico](manual-tecnico.md) |
| Consultar **cada ruta de la API** | [API](api.md) |
| Consultar **cada tabla de la base** | [Diccionario de datos](diccionario-de-datos.md) |
| Ver los **diagramas** (clases, secuencias, componentes, despliegue, entidad-relación) | [Índice de diagramas](diagramas/README.md) |
| Saber **por qué** se decidió cada cosa | [Decisiones de arquitectura (ADR)](decisiones/README.md) |
| Ver un **video** de cómo funciona y cómo está hecho | [Video explicativo: guion, subtítulos y herramientas](video/README.md) |

## Documentación técnica

| Documento | Contenido |
|---|---|
| [`manual-tecnico.md`](manual-tecnico.md) | Arquitectura de tres componentes, capas del back, estructura del front, aislamiento multiempresa, seguridad, migraciones, pruebas, ejecución, carpetas, índice de ADR y lo que no se construyó. |
| [`api.md`](api.md) | Los 121 endpoints de `/api/v1`: método, ruta, rol, qué hace, entrada y respuesta; reglas comunes, formato de errores y campos de los DTO. |
| [`diccionario-de-datos.md`](diccionario-de-datos.md) | Las 50 tablas, 6 vistas y 4 funciones: columnas, tipos, llaves, índices y restricciones, agrupadas por módulo. |
| [`diagramas/README.md`](diagramas/README.md) | Los diagramas UML con su fuente PlantUML y su imagen PNG. |
| [`decisiones/`](decisiones/README.md) | Los 36 ADR (decisiones de arquitectura), uno por archivo. |

## Documentación de usuario

> Estas tres secciones las escribe la rama `docs/documentacion-usuario` y llegan al unirse con esta rama: hasta entonces
> los enlaces de esta tabla no abren nada. Los nombres exactos son `manual-de-usuario/README.md`,
> `casos-de-uso/README.md` y `mockups/pantallas-actuales/README.md`.

| Documento | Contenido |
|---|---|
| [`manual-de-usuario/`](manual-de-usuario/README.md) | Un capítulo por rol (plataforma, administrador de empresa, vendedor), tareas paso a paso con capturas y preguntas frecuentes. |
| [`casos-de-uso/`](casos-de-uso/README.md) | Catálogo de casos de uso con su especificación (actor, flujo básico, flujos alternos, reglas). |
| [`mockups/`](mockups/pantallas-actuales/README.md) | Los mockups de diseño originales (`mockups/png`, ver `mockups/README.txt`) y una captura por cada pantalla construida. |

## Historia del proyecto

| Carpeta | Contenido |
|---|---|
| [`informe/`](informe/README.md) | Las cinco versiones del informe de inicio del proyecto (Word). |
| `superpowers/` | Diseños (`specs/`) y planes (`plans/`) de cada entrega, escritos antes de construir. |

## Otros documentos en el repositorio

- [`../README.md`](../README.md): presentación general del proyecto.
- [`../database/README.md`](../database/README.md): cómo se arma la base de datos y qué verifica cada script.
- [`../web/README.md`](../web/README.md): el front y cómo correrlo.
- [`../muestra/LEEME.md`](../muestra/LEEME.md) y [`../muestra/GUIA.md`](../muestra/GUIA.md): la muestra local con doble clic.

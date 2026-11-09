# BUG-113 — El registro de moderación muestra nombres de campo internos («Cambios: chatEnabled»)

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-09, `/ui-review` de T29an

## Dónde
- `frontend/src/features/communities/utils/moderationLog.js` (`describeEntry`)

## Qué pasa
En Ajustes de la comunidad → Registro de moderación, una edición de la comunidad se muestra como «Cambios: chatEnabled»: los nombres de campo salen tal cual vienen de la API, en inglés y en camelCase. Tras T29aq el campo `chatEnabled` ya ni se edita desde la UI.

## Arreglo propuesto
Traducir los campos conocidos (nombre, descripción, visibilidad, ciudad…) a etiquetas en español y mostrar un texto genérico («Cambió los datos de la comunidad») para los desconocidos.

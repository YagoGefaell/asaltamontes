# T84 — Etiquetas de quedada y filtros de búsqueda

- **Estado:** pendiente
- **Fase:** B · **Área:** recomendación, quedadas · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P14 · **Decisión:** D-066.6, T4
- **Depende de:** T64a (formulario guiado)
- **Ajuste (D-074.3):** los filtros van en la **búsqueda** de quedadas (barra superior), no en la pestaña Quedadas: el calendario y el mapa siguen sin filtro (D-047.2) hasta Explorar (Q2).
- **Rama sugerida:** `feat/T84-event-tags-filters`
- **Tamaño:** M

## Alcance
- Migración: `tags` (`slug`, nombre, orden, activa) con la semilla de D-066.6 (principiantes, intervalos, cuestas, largas, trail técnico, asfalto, con café, de noche, con carrito, fin de semana) y `event_tags` (máximo 3 por quedada).
- Panel: añadir, renombrar y desactivar etiquetas.
- Crear/editar quedada: chips de etiquetas (paso «Cómo»).
- `GET /api/events`: filtros nuevos `level`, `terrain`, `pace` (compatible: sin ritmo = todos), `tag`, `timeOfDay` (mañana/tarde/noche, en la zona horaria de la quedada). Índices medidos.
- Búsqueda de quedadas (barra superior): fila de filtros con chips (nivel, terreno, ritmo, horario, etiqueta). La pestaña Quedadas (calendario y mapa) no cambia (D-047.2).
- Tarjeta y ficha muestran las etiquetas.

## Criterios de aceptación
- [ ] Solo se pueden usar etiquetas de la lista activa.
- [ ] Los filtros se combinan y respetan la visibilidad.
- [ ] Una quedada sin ritmo sale con cualquier filtro de ritmo.

## Tests requeridos
- IT de filtros (combinaciones, sin ritmo, `ALL`), del panel. Componentes. `/ui-review`.

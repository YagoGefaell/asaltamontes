# T94 — Quién ve las quedadas, como ajuste de la comunidad o de la usuaria

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro · **Área:** quedadas, privacidad · **Prioridad:** alta · **Tipo:** reajuste
- **Decisión:** D-075 (Yago en #416)
- **Depende de:** T72, T73
- **Rama:** `feat/T94-event-visibility-setting`
- **Tamaño:** M (una PR; `security-reviewer`: cambia quién ve qué)

## Objetivo
Que quién ve las quedadas se decida una vez, en la comunidad o en la usuaria, y no al crear cada quedada.

## Alcance
### Backend
- Migración **V52**: `communities.event_visibility` (`PUBLIC`/`COMMUNITY`) y `user_profiles.event_visibility` (`PUBLIC`/`FOLLOWERS`/`FRIENDS`) y `FOLLOWERS` en los `CHECK` de `events`, por defecto `PUBLIC`.
- Crear: la quedada toma el ajuste de su comunidad o, sin comunidad, el de la organizadora. Una `visibility` en la petición solo puede restringir.
- Editar: `visibility` se ignora.
- `PATCH /api/communities/{ref}` con `eventVisibility` (solo la propietaria) y `PATCH /api/users/me` con `eventVisibility`. Las dos actualizan las quedadas futuras ya creadas (publicadas y borradores), en la misma transacción.
- Quien ya está dentro de una quedada la sigue viendo, en las 4 reglas de visibilidad.
- `eventVisibility` en `/api/users/me`, en el detalle de la comunidad y en «mis comunidades».
### Frontend
- Formulario: fuera los chips de «Quién puede verla» y el párrafo largo de T61 junto al mapa. En su lugar, una línea: «La ven: tus amigas · Cambiar» o «La ven: miembros de X».
- Ajustes › Privacidad › «Quién ve mis quedadas» (Todas / Mis seguidoras / Mis amigas).
- Ajustes de la comunidad: «Quién ve sus quedadas» (Todas / Solo sus miembros), solo la propietaria, avisando de que también cambian las programadas.

## Criterios de aceptación
- [x] Una quedada nueva toma el ajuste; una app antigua que manda `PUBLIC` no lo amplía.
- [x] Cambiar el ajuste mueve las quedadas futuras (no las pasadas, las canceladas ni las de otra comunidad).
- [x] Quien ya está apuntada la sigue viendo.
- [x] Solo la propietaria cambia el ajuste de la comunidad.

# BUG-156 — `canEdit` deja editar a una organizadora expulsada de la comunidad

- **Estado:** descartado (sin impacto, 2026-12-03)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/event
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-03, `security-reviewer` de T95 (lectura de código)

## Dónde
`EventService.canEdit`

## Qué pasa
En una quedada de comunidad no firmada, `canEdit` deja editar a la organizadora aunque la hayan expulsado o ya no sea miembro. `canPublish` sí exige `isActiveMember`. Si la quedada es pública (si no, ya no la ve), puede cambiar el título, el punto de encuentro o la hora de una quedada que sigue colgada de la comunidad. Con T95 no puede ampliar la visibilidad (`requireMayChoose`), pero el resto sí.

## Arreglo propuesto
En `canEdit`, para quedadas con comunidad y no firmadas, exigir `isActiveMember(community, organizer)` como en `canPublish`. Test: expulsar a la organizadora de una quedada pública de la comunidad → PATCH 403.

## Por qué se descarta
Al expulsarla **o** al salir por su cuenta, `withdrawFromCommunityEvents` cancela todas sus quedadas abiertas de esa comunidad («La organizadora ya no está en la comunidad»), en la misma transacción. Una quedada cancelada no se edita (409) y las pasadas tampoco (FINISHED). Por eso no queda ninguna quedada que pudiera editar sin ser miembro. Comprobado con un IT: tras expulsar y tras salir, el PATCH da 409 por estar cancelada. Si algún día salir de la comunidad deja de cancelar sus quedadas, habrá que exigir la membresía en `canEdit`, como hace `canPublish`.

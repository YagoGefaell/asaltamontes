# BUG-156 — `canEdit` deja editar a una organizadora expulsada de la comunidad

- **Estado:** abierto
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

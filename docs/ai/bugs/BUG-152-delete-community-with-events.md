# BUG-152 — Borrar una comunidad con quedadas probablemente falla por la clave ajena de `events`

- **Estado:** resuelto (PR fix/BUG-152-delete-community-events)
- **Severidad:** media
- **Confianza:** confirmado (IT: `fk_events_community`, 409)
- **Área:** backend/community
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-30, revisión de seguridad de T57a

## Dónde
`backend/.../community/service/CommunityService.java` (`deleteCommunity`): borra el chat, las miembros y la comunidad, pero no toca `events`. `fk_events_community` (V5) no tiene `ON DELETE`.

## Qué pasa
Si la comunidad tiene alguna quedada (pasada o futura), el `DELETE` de la comunidad debería fallar con una violación de clave ajena (un 500). Con D-054 cualquier miembro puede crear quedadas de la comunidad, así que será lo normal.

## Cómo reproducir
Test de integración: crear una comunidad con una quedada y llamar a `deleteCommunity` como propietaria. Empezar por ese test; si no falla, cerrar como descartado.

## Arreglo propuesto
Decidir con Yago qué pasa con las quedadas: cancelar las futuras (con aviso a las apuntadas, `cancelBySystem`) y desligar o borrar las pasadas, o impedir borrar una comunidad con quedadas futuras. Cuidado con `ck_events_hosted` y `ck_events_community_visibility` si se pone `community_id` a null.

## Decisión y arreglo (Yago, 2026-12-07)
Se cancelan las futuras con aviso. `EventService.releaseCommunityEvents`, en la transacción del borrado (por la propietaria y desde el panel de moderación):
- Las que no han terminado (publicadas o borradores) se cancelan con «La comunidad se ha borrado»; las apuntadas reciben el aviso de cancelación de siempre.
- Después todas, también las pasadas, salen de la comunidad: `community_id` a null y sin firma. Una «solo miembros» pasa a «Mis amigas» de su organizadora (la opción personal más estrecha; ninguna queda visible para más gente). Las públicas siguen públicas. Las pasadas conservan su historial y asistentes.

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
Se cancelan las futuras con aviso. Al borrar (la propietaria o el panel de moderación), bajo el bloqueo de la fila de la comunidad:
- Las quedadas que no han terminado (publicadas o borradores) se cancelan con «La comunidad se ha borrado»; las apuntadas reciben el aviso de siempre.
- La comunidad **no se borra físicamente**: queda como fila oculta (`deleted_at`, V56), igual que una absorbida en T66: 404 en todas partes, fuera de búsquedas, recomendaciones y estadísticas, y su nombre y slug quedan libres. Se borra lo que antes caía en cascada (publicaciones, solicitudes, silencios, estadísticas, solicitudes de sello), el chat y las miembros, **salvo las expulsadas**.
- Las pasadas siguen apuntando a ella sin cambiar nada: una «solo miembros» la siguen viendo solo la organizadora y sus asistentes (ya no hay miembros), nadie nuevo; y las expulsadas siguen fuera.

Primera versión descartada por la revisión de seguridad: desligar las quedadas y pasar las «solo miembros» a «Mis amigas» cambiaba quién las veía (amigas que nunca fueron miembros) y devolvía el acceso a las expulsadas.

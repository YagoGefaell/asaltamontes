# BUG-160 — Una expulsada puede apuntarse a una quedada pública de la comunidad que la expulsó

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/events
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia, tras decidir el comportamiento)
- **Detectado:** 2026-12-07, `security-reviewer` en la PR de T66 (lectura de código)

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/event/service/EventService.java` (`canView`, en torno a la línea 982, y `join`)

## Qué pasa
Con una quedada `PUBLIC` de una comunidad, `canView` devuelve `true` sin mirar la expulsión, y apuntarse no la comprueba. Al expulsarla, `withdrawFromCommunityEvents` la saca solo de las quedadas «Solo miembros» (BUG-074) y de las suyas, así que después puede volver a apuntarse a las públicas de esa comunidad y entrar en su chat. Puede ser lo que se quiere (una quedada pública es de todas), pero no hay ninguna decisión que lo diga.

## Cómo reproducir
1. Comunidad con una quedada pública futura.
2. La propietaria expulsa a una miembro.
3. La expulsada hace `POST /api/events/{id}/join` → 200 (esperado según se decida: 403).

## Arreglo propuesto
Decidir con Yago. Si una expulsión debe valer también para las quedadas públicas de la comunidad: en `join` (y en «Puede que sí»), 403 si `isBannedFrom(event, user)`, con un test de integración.

## Resolución
Yago (2026-12-08, D-078): la expulsión vale para todo lo de la comunidad, también sus quedadas públicas. Apuntarse o «Puede que sí» → 403; la ficha → 404 y fuera de listados, búsqueda, mapa y «Próximas cerca de ti»; al expulsarla sale de las públicas futuras y de su chat. Test: `EventBannedMemberIT`.

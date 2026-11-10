# BUG-109 — `actorCount` de un grupo puede incluir actoras bloqueadas

- **Estado:** resuelto (PR fix/notification-group-count-blocked)
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/notification
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; depende de que #265, T40c1, esté mergeada)
- **Detectado:** 2026-11-07, revisión de seguridad (`security-reviewer`) de #265

## Dónde
`NotificationService` y consultas de lectura de notificaciones (V34, `uk_notifications_group_unread`).

## Qué pasa
El total de un grupo puede contar actoras bloqueadas que ya no están entre las 3 últimas de `payload.recentActorIds`; la destinataria ve un total mayor que las actoras visibles. Además `recentActors` puede mostrar a una actora que bloqueó a la destinataria después de entrar en el grupo.

## Arreglo propuesto
Filtrar bloqueos también al calcular el total (o guardar un contador por actora filtrable) y filtrar bloqueos en ambos sentidos al construir `recentActors`.

## Resolución
Tras BUG-103, `recentActors` ya filtraba bloqueos en ambos sentidos y restaba las bloqueadas de las 3 últimas. Lo que seguía ocurriendo: una bloqueada fuera de las 3 últimas seguía en el total. V35 añade `notification_actors` (todas las actoras del grupo) y el total resta, al leer, las que tienen bloqueo en cualquier sentido.

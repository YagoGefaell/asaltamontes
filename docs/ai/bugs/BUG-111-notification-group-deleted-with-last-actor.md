# BUG-111 — Borrar duro a la última actora borra el grupo entero

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/notification
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; depende de que #265, T40c1, esté mergeada)
- **Detectado:** 2026-11-07, revisión de seguridad (`security-reviewer`) de #265

## Dónde
`NotificationService` y consultas de lectura de notificaciones (V34, `uk_notifications_group_unread`).

## Qué pasa
`actor_id` de un grupo es la última actora y su FK es `ON DELETE CASCADE`: un borrado duro de ella (purga de cuenta) elimina la notificación del grupo con todas las demás actoras.

## Arreglo propuesto
Cambiar a `ON DELETE SET NULL` o reasignar `actor_id` a otra de `recentActorIds` antes de borrar (nueva migración Flyway).

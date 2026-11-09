# BUG-110 — `countUnread` cuenta grupos que la lista oculta

- **Estado:** descartado (ya no ocurre en `main`: `countUnread` usa el mismo filtro `VISIBLE` que la lista desde BUG-103, #281; comprobado 2026-11-09)
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/notification
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia; depende de que #265, T40c1, esté mergeada)
- **Detectado:** 2026-11-07, revisión de seguridad (`security-reviewer`) de #265

## Dónde
`NotificationService` y consultas de lectura de notificaciones (V34, `uk_notifications_group_unread`).

## Qué pasa
`countUnread` no excluye los grupos cuyas actoras recientes están todas purgadas o bloqueadas, aunque la lista los oculta: el contador de no leídas no coincide con lo que se ve.

## Arreglo propuesto
Aplicar en `countUnread` el mismo filtro que la lista.

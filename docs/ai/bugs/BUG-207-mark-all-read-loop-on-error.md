# BUG-207 — Notificaciones: si «marcar todo como leído» falla, se repite en bucle

- **Estado:** resuelto (`fix/BUG-207-mark-all-read-loop`)
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** frontend/notifications
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-12-21, bug hunt de notificaciones (test temporal)

## Dónde
`frontend/src/pages/notifications/Notifications.jsx:34-37`, `frontend/src/features/notifications/components/notifications.provider.jsx:121-130` (`markAllRead`)

## Qué pasa
Al entrar, si hay algo sin leer se llama a `markAllRead`. Si el `POST /api/notifications/read` falla, se hace `refresh()`, que devuelve las notificaciones otra vez sin leer; `hasUnread` pasa de nuevo a `true` y el efecto repite el `POST`. Mientras la pantalla esté abierta se encadenan `POST` + dos `GET`. Pasa cuando falla solo la escritura: un 5xx o el `429` del límite de 60 por minuto (y el propio bucle lo mantiene).

## Cómo reproducir
Test de `Notifications` con `NotificationsProvider`, los `GET` correctos y `markAllNotificationsReadRequest` rechazado: 29 `POST` en 300 ms.

## Arreglo propuesto
Marcar una sola vez por cada notificación sin leer nueva (recordar en un `ref` los ids ya enviados, o no reintentar tras un fallo hasta que llegue un aviso nuevo o se vuelva a entrar).

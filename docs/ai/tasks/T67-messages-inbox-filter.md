# T67 — Mensajes: «Quedadas · Privados» y sin conversaciones vacías

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T65c (chats de comunidad fuera de la bandeja)
- **Rama sugerida:** `feat/T67-inbox-filter`
- **Tamaño:** M
- **Brief:** M-1, M-2, P5. Decisiones: D-052.5

## Objetivo
Una bandeja que no mezcle todo ni muestre conversaciones vacías.

## Contexto
`pages/messages/Messages.jsx` y el listado de conversaciones del backend (`message`), con `chat_type` `PRIVATE`/`GROUP` y `managed_by` `NONE`/`COMMUNITY`/`EVENT`.

## Alcance
- Filtro en la parte superior: **Quedadas** (chats de quedada **activos**: hasta el fin + 7 días que ya usa V16) · **Privados** (privados y grupos de usuarias, D-052.5). Se recuerda el último elegido.
- Las conversaciones **sin ningún mensaje** no salen en la bandeja (M-2). Siguen existiendo: al llegar el primer mensaje aparecen.
- Filtrado en la consulta del servidor, paginado, no en memoria.
- Los contadores de no leídos de cada filtro se ven en la pestaña.

## Criterios de aceptación
- [x] Dos filtros; los grupos salen en «Privados».
- [x] Ninguna conversación vacía en la bandeja.
- [x] Los chats de quedadas terminadas hace más de 7 días no salen en «Quedadas».

## Cómo quedó (T67)
- `GET /api/conversations?filter=EVENTS|PRIVATE` (sin `filter`, las dos mitades; otro valor → `400`). «Quedadas» = chats `managed_by = EVENT` cuya quedada terminó hace 7 días o menos (la misma regla que `EventChatService.readOnlyReason`; sin `ends_at`, inicio + 12 h). Una quedada **cancelada** sigue en «Quedadas» hasta esos 7 días, para que se lea el aviso de cancelación. «Privados» = `managed_by = NONE` (privados y grupos de usuarias). Los de comunidad siguen archivados y fuera.
- Sin mensajes no se listan (`last_message_at IS NOT NULL`); el cursor que apuntaba a esos chats (clientes anteriores) devuelve una página vacía.
- Cada página trae `unreadEventChats` y `unreadPrivateChats` (sea cual sea el filtro) y `unreadChats` = su suma. Los chats de quedadas de hace más de 7 días ya no cuentan en `unreadChats` ni en el globo del icono (`PendingCounter`): no se verían en ninguna pestaña.
- Cada chat lleva `inbox` (`EVENTS`/`PRIVATE`). El frontend carga la primera página de las dos mitades al entrar (también para abrir un chat desde una push), pagina cada una con su cursor y oculta en la lista los chats que solo existen en local y aún no tienen mensajes. Pestañas con `Tabs`; contador de chats sin leer en cada una; la elegida se recuerda por usuaria en `localStorage` (`asaltamontes.inboxFilter.<usuaria>`, se borra al cerrar sesión). Por defecto, «Quedadas».

## Tests requeridos
- Integración del listado con cada tipo y con conversaciones vacías. Frontend: filtros y contadores. `/ui-review`.

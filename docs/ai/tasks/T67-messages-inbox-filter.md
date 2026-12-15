# T67 — Mensajes: «Quedadas · Privados» y sin conversaciones vacías

- **Estado:** descartada (2026-12-15: la PR #475 se cerró sin mergear por decisión de Yago; no retomar sin su dirección)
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
- [ ] Dos filtros; los grupos salen en «Privados».
- [ ] Ninguna conversación vacía en la bandeja.
- [ ] Los chats de quedadas terminadas hace más de 7 días no salen en «Quedadas».

## Tests requeridos
- Integración del listado con cada tipo y con conversaciones vacías. Frontend: filtros y contadores. `/ui-review`.

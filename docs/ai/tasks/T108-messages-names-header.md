# T108 — Mensajes: nombre completo en los DM y subtítulo del chat de quedada

- **Estado:** hecho
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T108-messages-names-header`
- **Cierra bugs:** Relacionado con BUG-204 (no lo cierra)
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que las conversaciones se reconozcan por el nombre de la persona y que el chat de quedada diga a qué quedada pertenece.

## Hallazgos que cubre
- **M-1 (nombre en DM)** — [05-mensajes.md](../ui-audit/05-mensajes.md) · ![mensajes](../ui-audit/img/mensajes.png)
- **M-2** — [05-mensajes.md](../ui-audit/05-mensajes.md)
- **M-3 (subtítulo)** — [05-mensajes.md](../ui-audit/05-mensajes.md) · ![chat-quedada](../ui-audit/img/chat-quedada.png)

## Alcance
### Frontend
- Título del DM = nombre completo; `@username` como segunda línea (en la lista y en la cabecera del chat). Sin repetir el mismo texto en título y subtítulo.
- Cabecera del chat de quedada: subtítulo «Quedada · 22 dic» (enlace a la ficha) en lugar de «Demo».
- El vacío «Empieza la conversación con @Título» es **BUG-204**: no se arregla aquí, va en su PR.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [x] Ningún DM muestra el `username` como título si hay nombre.
- [x] Título y subtítulo de la cabecera nunca son iguales.
- [x] El chat de quedada muestra fecha corta y enlaza a la ficha.
- [x] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [x] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Mensajes.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de la lista de conversaciones y de `ChatHeader`.

## Notas y riesgos
- Implementado: la lista (`ChatSummaryDto`) trae `displayName` = nombre completo (o el username si no tiene) y `username` aparte; el `origin` de los detalles del grupo trae `startsAt` y `timezone` de la quedada. En la lista el `@username` va junto al nombre (la segunda línea sigue siendo el último mensaje, DESIGN §4 Listas).
No se tocan bandeja ni filtros por tipo (T67 descartada); el icono de tipo (T109) se descartó.

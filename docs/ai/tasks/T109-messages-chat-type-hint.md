# T109 — Mensajes: distinguir el chat de quedada en la lista

- **Estado:** descartada (Yago, 2026-12-17)
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T108
- **Rama sugerida:** `feat/T109-messages-chat-type-hint`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que en la bandeja se vea qué conversación es de una quedada y cuál es un DM, sin añadir filtros.

## Hallazgos que cubre
- **M-1 (icono y línea «Abre la conversación»)** — [05-mensajes.md](../ui-audit/05-mensajes.md) · ![mensajes](../ui-audit/img/mensajes.png)

## Decisión de Yago (2026-12-17)
Descartada: Yago aprueba la alternativa de no hacer nada en la bandeja (roza T67, ya descartada, y el chat ya muestra el tipo al abrirlo). Se conserva la ficha solo como registro.

## Choque con decisiones previas
Toca la bandeja de Mensajes, que Yago descartó reorganizar con **T67 «Quedadas · Privados»** (PR 475 cerrada, D-052.5 en su parte de separar). Esto no separa ni filtra, pero sigue siendo diferenciar tipos en la bandeja. Alternativa más compatible: no hacer nada en la bandeja y dejar solo T108 (nombre y subtítulo, que el chat ya cubre al abrirlo).

**No se programa.**

## Alcance
### Frontend
- Icono de calendario pequeño sobre el avatar de las conversaciones de quedada.
- Sin último mensaje, en lugar de «Abre la conversación» mostrar la fecha de la quedada.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Un chat de quedada se distingue de un DM sin abrirlo.
- [ ] No hay pestañas, filtros ni secciones nuevas en la bandeja.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Mensajes.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de la fila de conversación.

## Notas y riesgos
—

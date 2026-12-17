# T117 — Notificaciones: sin campana amarilla y solo «Nuevas» / «Anteriores»

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T117-notifications-polish`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Quitar amarillo y cabeceras sobrantes de las notificaciones.

## Hallazgos que cubre
- **N-1** — [07-notificaciones.md](../ui-audit/07-notificaciones.md) · ![notificaciones](../ui-audit/img/notificaciones.png)
- **N-3** — [07-notificaciones.md](../ui-audit/07-notificaciones.md) · ![notificaciones](../ui-audit/img/notificaciones.png)

## Alcance
### Frontend
- Las de sistema/quedada usan un icono de calendario gris con el avatar de la quedada; el punto de no leída, naranja como el contador de la cabecera.
- Cubos «Nuevas» y «Anteriores» en lugar de tres tramos con 1-2 elementos.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] No hay amarillo en la lista de notificaciones.
- [ ] Un solo estilo de no leída (punto naranja).
- [ ] Máximo dos cabeceras de grupo.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §2 color (amarillo casi nunca; naranja para no leídas).. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `Notifications` (agrupado, icono).

## Notas y riesgos
Los botones de seguir de esta pantalla van en T113.

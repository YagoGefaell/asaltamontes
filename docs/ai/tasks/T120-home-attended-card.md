# T120 — Inicio: rehacer la tarjeta «¿Fuiste a …?» (legible)

- **Estado:** hecho (OK de Yago, 2026-12-17)
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T79 (hecha)
- **Rama sugerida:** `feat/T120-home-attended-card`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Rehacer la tarjeta de asistencia para que no salga con el título cortado ni los botones pegados.

## Hallazgos que cubre
- **I-3** — [01-inicio.md](../ui-audit/01-inicio.md) · ![inicio-habitual](../ui-audit/img/inicio-habitual.png)

## Decisión de Yago (2026-12-17)
Se **rehace** la tarjeta (no se quita): camino (a). La tarjeta sigue siendo una vía de confirmar asistencia (D-074.5, puerta A) junto a la notificación.

## Alcance
### Frontend
Rehacer la tarjeta: título completo en dos líneas y Sí/No debajo, separados. No se quita de Inicio.

## Cómo quedó
- `PendingAttendanceCards`: la pregunta «¿Fuiste a <título>?» entera, en las líneas que haga falta, y debajo «Sí» y «No» en píldoras de 44 px separadas. El error sale en su propia línea, bajo la pregunta.
- Lo de la PR 425 (el feed no se mueve al contestar) se mantiene así: al contestar, la tarjeta fija su altura mínima a la que tenía, de modo que la siguiente o «Gracias, apuntado ✓» no la encogen.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [x] Título sin truncar y botones Sí/No separados en 360 y 390 px.
- [x] La tarjeta sigue en Inicio y registrar la asistencia funciona como antes.
- [x] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [x] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Inicio.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de la tarjeta rehecha (título completo, Sí/No).

## Notas y riesgos
No cambia el ciclo de asistencia (T79), solo la presentación.

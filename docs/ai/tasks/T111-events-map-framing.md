# T111 — Quedadas: mapa encuadrado en las quedadas visibles

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T111-events-map-framing`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que el mapa no abra mostrando media Europa con un pin diminuto.

## Hallazgos que cubre
- **Q-3** — [02-quedadas.md](../ui-audit/02-quedadas.md) · ![quedadas-mapa](../ui-audit/img/quedadas-mapa.png)

## Alcance
### Frontend
- El encuadre inicial ajusta a los marcadores visibles (o a la zona de la usuaria si no hay) con un zoom máximo razonable.
- Bajo el mapa, la lista de esas quedadas (tarjeta existente) en lugar de solo «2 quedadas en esta zona».

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Con 1 o 2 quedadas, el mapa abre centrado en ellas y a un zoom legible.
- [ ] Sin quedadas, usa la zona de la usuaria o un encuadre de España.
- [ ] La lista bajo el mapa coincide con los marcadores visibles.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Quedadas (vista mapa).. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Test del cálculo de límites (función pura) y de la lista bajo el mapa.

## Notas y riesgos
—

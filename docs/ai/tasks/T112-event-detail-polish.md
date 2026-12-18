# T112 — Ficha de quedada: datos en una fila, «Quién va» antes que el mapa

- **Estado:** descartada — Yago cerró #529 (2026-12-18): prefiere las tarjetas grandes con la info de terreno, «Nadie se queda atrás» y el orden actual de la ficha. No retomar sin su dirección.
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T62b (hecha)
- **Rama sugerida:** `feat/T112-event-detail-polish`
- **Cierra bugs:** —
- **Tamaño:** M
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Una ficha que no repita lo que ya vio en la tarjeta y que enseñe a quién se va a encontrar antes que el mapa.

## Hallazgos que cubre
- **Q-6** — [02-quedadas.md](../ui-audit/02-quedadas.md) · ![quedada-ficha](../ui-audit/img/quedada-ficha.png)
- **Q-7** — [02-quedadas.md](../ui-audit/02-quedadas.md) · ![quedada-ficha](../ui-audit/img/quedada-ficha.png)
- **Q-8** — [02-quedadas.md](../ui-audit/02-quedadas.md)

## Alcance
### Frontend
- **Q-6:** la etiqueta del tipo `TRAINING` no dice «Entreno de comunidad» en una quedada sin comunidad: «Entreno» a secas, o no repetir el tipo si ya hay chip.
- **Q-7:** una sola fila de chips (distancia, nivel, terreno, ritmo) como en la tarjeta; «Nadie se queda atrás» como chip amarillo suave con texto breve; orden «Quién va» antes que el mapa; margen inferior para que la barra fija no tape «Ver todas».
- **Q-8:** para la organizadora, «Compartir» se destaca (rellena) y Chat, Calendario y Cómo llegar quedan secundarias.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Ninguna quedada sin comunidad muestra la palabra «comunidad» en su tipo.
- [ ] Los datos clave ocupan una fila de chips; «Nadie se queda atrás» aparece una sola vez.
- [ ] Al final de la ficha nada queda tapado por la barra fija.
- [ ] La organizadora ve una sola acción principal en la barra.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Ficha de quedada.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `EventDetail` (etiqueta, chips, orden, acción principal de organizadora).

## Notas y riesgos
Los chips siguen DESIGN §4 (chips con icono y texto). Sin cambios de backend.

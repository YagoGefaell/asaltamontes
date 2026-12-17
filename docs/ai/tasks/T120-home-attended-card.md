# T120 — Inicio: tarjeta «¿Fuiste a …?» legible (o fuera si la notificación ya lo cubre)

- **Estado:** propuesta — necesita OK de Yago
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T79 (hecha)
- **Rama sugerida:** `feat/T120-home-attended-card`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que la pregunta de asistencia no salga con el título cortado ni los botones pegados, o que no esté duplicada.

## Hallazgos que cubre
- **I-3** — [01-inicio.md](../ui-audit/01-inicio.md) · ![inicio-habitual](../ui-audit/img/inicio-habitual.png)

## Choque con decisiones previas (necesita OK de Yago)
Elegir entre (a) y (b) es decisión de producto: quitar la tarjeta recorta una vía de confirmar asistencia (D-074.5, puerta A) aunque sea redundante con la notificación (preferencia de Yago: sin redundancia). Si no hay respuesta, hacer (a).

**No se programa hasta recibir el OK.**

## Alcance
### Frontend
Dos caminos: (a) título completo en dos líneas y Sí/No debajo, o (b) quitar la tarjeta de Inicio y dejar solo la notificación «¿Fuiste a…?».

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Con (a): título sin truncar y botones separados en 360 y 390 px.
- [ ] Con (b): la pregunta sigue llegando por notificación y no se pierde el dato de asistencia.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Inicio.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de la tarjeta (a) o de Inicio sin ella (b).

## Notas y riesgos
Opción (b) toca el ciclo de confirmación de asistencia (T79): comprobar que la notificación llega siempre.

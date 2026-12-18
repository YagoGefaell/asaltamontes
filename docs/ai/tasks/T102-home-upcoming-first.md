# T102 — Inicio: la quedada al principio

- **Estado:** hecho (OK de Yago, 2026-12-17)
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T59b (hecha), T59c
- **Rama sugerida:** `feat/T102-home-upcoming-first`
- **Cierra bugs:** —
- **Tamaño:** M
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que al abrir la app se note que la quedada es el centro, sin romper lo ya decidido para Inicio.

## Hallazgos que cubre
- **I-1** — [01-inicio.md](../ui-audit/01-inicio.md) · ![inicio-habitual](../ui-audit/img/inicio-habitual.png) ![inicio-nueva](../ui-audit/img/inicio-nueva.png)

## Decisión de Yago (2026-12-17)
OK a la **alternativa**: solo cambia el orden de la franja existente (sin tarjetas verticales ni vacío en Inicio, respetando D-082 y D-053.2/D-069). La propuesta original (bloque nuevo, vacío con enlace) queda descartada.

## Alcance
### Frontend
**Se implementa la alternativa aprobada** (la propuesta original, con bloque nuevo y vacío, no se hace):
- La franja horizontal «Próximas cerca de ti» (T59b, ya existe) pasa de ir tras la 3.ª publicación a ir **la primera** del feed, con las suyas primero y luego las de la zona. Sigue siendo la misma franja, sin tarjetas verticales.
- Sin quedadas que mostrar, **no sale nada** (se mantiene la línea discreta «Usar mi ubicación» si no tiene zona). Sin estado vacío en Inicio.
- «Usuarias para seguir» baja detrás de la franja; sus botones, en T113.

## Cómo quedó
- «Próximas cerca de ti» abre Inicio, justo bajo la cabecera y por encima de «¿Fuiste a …?» y de la tarjeta de notificaciones; ya no se intercala entre publicaciones ni se repite. Sin zona, la misma línea «Ve las quedadas de tu zona · Usar mi ubicación»; sin quedadas, nada.
- `suggestionRows.js` solo reparte usuarias y comunidades (tras la 3.ª publicación y cada 7); con el feed vacío, la fila de usuarias va tras la franja.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [x] Con quedadas próximas, la franja es lo primero que se ve bajo la cabecera, en 390 px y 360 px.
- [x] Sin quedadas, Inicio no muestra bloque vacío ni enlace nuevo.
- [x] No hay tarjetas de quedada verticales en el feed.
- [x] Las sugerencias de usuarias y comunidades siguen apareciendo (tras la franja).
- [x] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [x] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Inicio y `.section-title`.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- `Home.test.jsx`: orden de filas (franja primero), sin franja cuando no hay quedadas, sugerencias tras ella.

## Notas y riesgos
Inicio en datos de demo: la franja depende de que la usuaria tenga zona o quedadas propias; comprobar con `demo` y `lucia.trail`.

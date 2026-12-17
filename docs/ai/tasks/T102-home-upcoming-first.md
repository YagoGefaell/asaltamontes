# T102 — Inicio: la quedada al principio

- **Estado:** propuesta — necesita OK de Yago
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

## Choque con decisiones previas (necesita OK de Yago)
La propuesta original choca con **D-082** (sin tarjetas de quedada verticales en el feed de Inicio; solo la franja horizontal) y con **D-053.2 / D-069** (Inicio no lleva estados vacíos ni enlaces de «empieza aquí»; la activación va en el perfil). La alternativa solo cambia el **orden** de la franja existente. Si Yago quiere de verdad un bloque nuevo o un vacío en Inicio, hay que reabrir D-082/D-053.2 primero.

**No se programa hasta recibir el OK.**

## Alcance
### Frontend
**Propuesta original (no se hace sin OK):** bloque «Próximas quedadas» arriba con tarjetas, vacío con enlace a «Crear quedada» y «Usuarias para seguir» más abajo.

**Alternativa compatible (la que se implementa si Yago la aprueba):**
- La franja horizontal «Próximas cerca de ti» (T59b, ya existe) pasa de ir tras la 3.ª publicación a ir **la primera** del feed, con las suyas primero y luego las de la zona. Sigue siendo la misma franja, sin tarjetas verticales.
- Sin quedadas que mostrar, **no sale nada** (se mantiene la línea discreta «Usar mi ubicación» si no tiene zona). Sin estado vacío en Inicio.
- «Usuarias para seguir» baja detrás de la franja; sus botones, en T113.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Con quedadas próximas, la franja es lo primero que se ve bajo la cabecera, en 390 px y 360 px.
- [ ] Sin quedadas, Inicio no muestra bloque vacío ni enlace nuevo.
- [ ] No hay tarjetas de quedada verticales en el feed.
- [ ] Las sugerencias de usuarias y comunidades siguen apareciendo (tras la franja).
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Inicio y `.section-title`.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- `Home.test.jsx`: orden de filas (franja primero), sin franja cuando no hay quedadas, sugerencias tras ella.

## Notas y riesgos
Inicio en datos de demo: la franja depende de que la usuaria tenga zona o quedadas propias; comprobar con `demo` y `lucia.trail`.

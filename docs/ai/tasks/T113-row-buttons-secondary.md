# T113 — Botones de fila secundarios y con verbo claro (Seguir, Unirse)

- **Estado:** pendiente
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** —
- **Rama sugerida:** `feat/T113-row-buttons-secondary`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Que en Buscar, Inicio y Notificaciones las filas de personas y comunidades no compitan con botones teal rellenos.

## Hallazgos que cubre
- **I-2** — [01-inicio.md](../ui-audit/01-inicio.md) · ![inicio-nueva](../ui-audit/img/inicio-nueva.png)
- **B-1** — [04-buscar.md](../ui-audit/04-buscar.md) · ![buscar](../ui-audit/img/buscar.png)
- **B-2** — [04-buscar.md](../ui-audit/04-buscar.md)
- **N-2** — [07-notificaciones.md](../ui-audit/07-notificaciones.md) · ![notificaciones](../ui-audit/img/notificaciones.png)
- **Pf-4 (texto)** — [06-perfil.md](../ui-audit/06-perfil.md) · ![perfil-ajeno](../ui-audit/img/perfil-ajeno.png)

## Alcance
### Frontend
- Botón de fila (`UserCard`, filas de comunidad) en **contorno**; relleno solo en el perfil/ficha, donde sí es la acción de la pantalla.
- Texto «Seguir» (o «Pedir seguir» si es privada) en lugar de «Solicitar»; «Unirse» se mantiene.
- Notificaciones: el botón de seguir de vuelta, en contorno y solo en avisos recientes (30 días).

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] En Buscar ninguna fila lleva botón relleno.
- [ ] No queda ningún «Solicitar» sin objeto en filas ni en perfil ajeno.
- [ ] Estados «Pendiente»/«Siguiendo» siguen legibles.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §2 (color) y componentes `UserCard`/`Button`.. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `UserCard`, Buscar y Notificaciones (textos y variante).

## Notas y riesgos
Cambio en `shared/ui` afecta a varias pantallas: revisar todas con `/ui-review`.

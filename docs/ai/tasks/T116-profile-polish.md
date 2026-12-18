# T116 — Perfil: tarjetas de «Organizas» sin truncar y «Editar perfil» acompañado

- **Estado:** hecho
- **Fase:** Q1 · UI de la auditoría 2026-12-17
- **Depende de:** T97 (hecha)
- **Rama sugerida:** `feat/T116-profile-polish`
- **Cierra bugs:** —
- **Tamaño:** S
- **Origen:** auditoría de UI 2026-12-17 ([README](../ui-audit/README.md))

## Objetivo
Menos ruido en el perfil propio y tarjetas que muestren lo importante.

## Hallazgos que cubre
- **Pf-1** — [06-perfil.md](../ui-audit/06-perfil.md) · ![perfil](../ui-audit/img/perfil.png)
- **Pf-2** — [06-perfil.md](../ui-audit/06-perfil.md) · ![perfil](../ui-audit/img/perfil.png)

## Alcance
### Frontend
- En el perfil propio y en el de la organizadora, la tarjeta de «Organizas» omite «Quedada de …» (redundante) y la línea del lugar queda en la ficha.
- «Editar perfil» deja de ir solo a todo el ancho: a su lado, «Compartir perfil» (Web Share o copia del enlace), los dos iguales que «Seguir · Mensaje» (Yago, PR 532: el lápiz compacto quedaba solitario).

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [x] Ninguna tarjeta del carrusel trunca el título con datos de demo.
- [x] «Editar perfil» no pesa como acción principal (comparte fila con «Compartir perfil»).
- [x] La tarjeta «Primeros pasos» (T86a/T101) conserva su sitio bajo la cabecera.
- [x] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [x] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Perfil (T97).. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `Profile` y de la tarjeta de quedada en modo perfil.

## Notas y riesgos
—

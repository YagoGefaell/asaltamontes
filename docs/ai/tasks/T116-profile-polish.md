# T116 — Perfil: tarjetas de «Organizas» sin truncar y «Editar perfil» compacto

- **Estado:** pendiente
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
- «Editar perfil» pasa a botón compacto (secundario) o lápiz junto al nombre, sin ocupar todo el ancho.

## Fuera de alcance
Lo no listado en los hallazgos de arriba; los bugs BUG-203 y BUG-204 tienen su propia ficha.

## Criterios de aceptación
- [ ] Ninguna tarjeta del carrusel trunca el título con datos de demo.
- [ ] «Editar perfil» no pesa como acción principal.
- [ ] La tarjeta «Primeros pasos» (T86a/T101) conserva su sitio bajo la cabecera.
- [ ] Textos de UI en español, concisos, sin anunciar lo que se aprende usando.
- [ ] Pasa `/ui-review` (390 px claro y oscuro; 360 px si hay riesgo de desborde) antes de abrir la PR.

## Pantalla de referencia (DESIGN)
DESIGN §4 Perfil (T97).. Antes de tocar UI: `DESIGN-CHECKLIST.md`.

## Tests requeridos
- Tests de `Profile` y de la tarjeta de quedada en modo perfil.

## Notas y riesgos
—

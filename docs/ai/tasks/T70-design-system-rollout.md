# T70 — Aplicar el sistema de diseño a las pantallas de la Fase 1

- **Estado:** en curso (T70a hecho)
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T58a (sistema de diseño definido); va después de las pantallas funcionales (D-052.18)
- **Rama sugerida:** `refactor/T70a-type-scale`, `feat/T70b-empty-states`, …
- **Tamaño:** L (varias PRs pequeñas, una por bloque)
- **Brief:** UX-10, UX-11, UX-13, UX-14, UX-18, UX-20. Sustituye a lo que quedaba de T29

## Objetivo
Que toda la app use los tokens y la escala del sistema de diseño de T58a, no solo las pantallas nuevas.

## Alcance
- **T70a** ✅ Escala tipográfica de 4 tamaños como máximo (UX-14): sustituir los tamaños sueltos. Hecho: cada tamaño suelto o retirado (`--text-lg` 18 → 16; `--text-xl` 20 → 24 en títulos de pantalla y número del día, 16 en el resto; 32 → 24; 10 → 12), iconos con `--icon-md`/`--icon-lg` y `scripts/check-type-scale.mjs` en `npm run lint`.
- ~~**T70b** Estados vacíos~~ → **pasa a [T86](T86-first-steps-empty-states.md)** (D-074.4).
- **T70c** Esqueletos con la forma de las tarjetas en todas las listas que aún muestren «Cargando…» (UX-11). **Hecho:** `shared/ui/RowsSkeleton` (filas con avatar, líneas y botón o interruptor) en Seguidoras/Siguiendo, Solicitudes de seguimiento, Notificaciones, Usuarias bloqueadas y Ajustes → Notificaciones. Quedan con spinner a pantalla completa, por ser pantallas y no listas, el perfil, el perfil de comunidad y sus ajustes.
- **T70d** Auditoría de contraste AA, texto que respeta el tamaño de letra del sistema, `aria-label` en iconos y zonas táctiles de 44 px (UX-18, UX-20). Lo que falle, arreglado o registrado como bug.
- Actualizar `DESIGN.md` según se aplique.

## Criterios de aceptación
- [x] Ninguna pantalla de la Fase 1 usa tamaños de texto fuera de la escala.
- [ ] Estados vacíos de texto donde hacen falta y ninguna pantalla con solo «Cargando…».
- [ ] Auditoría AA hecha y sus hallazgos cerrados o registrados.

## Tests requeridos
- `/ui-review` en cada PR; los tests de lint de tokens existentes.

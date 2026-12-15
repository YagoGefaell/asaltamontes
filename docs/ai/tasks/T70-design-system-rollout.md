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

## Resultado de T70d (auditoría de accesibilidad, 2026-12-15)
**Hecho** (PR `fix/T70d-a11y-audit`). Se midió en el navegador (390 px, claro y oscuro) cada control y cada texto visible de Inicio, Quedadas (lista, ficha, crear), Comunidades (lista, perfil, crear), Buscar, Perfil, Notificaciones, Solicitudes, Mensajes, Ajustes y Publicar.
- **Contraste AA (4,5:1).** Fallaban en claro el texto en turquesa (`#178B9F` sobre blanco 4,0:1), el texto blanco sobre turquesa en claro y en oscuro (4,0:1; con el degradado a `--primary-light`, 2,6:1), `--text-soft` (4,0:1 sobre `--background-alt`), `--error` como texto («Cerrar sesión», 3,7:1) y el pulsado oscuro (`--pressed-color` y `--action-pressed`) con texto blanco. Arreglado: `--primary` en claro pasa a `#137A8C` (= `--action`); todo relleno con texto blanco usa `--action` (botones, chips, avatares de iniciales, burbujas y contadores del chat); `--text-soft` `#6b6b6b`; `--error` `#d32f2f`; botón de borrar en `--danger-fill`; pulsados oscuros en `#0F6574`. `src/styles/contrast.test.js` comprueba los pares de tokens en los dos modos y que ningún bloque CSS ponga texto blanco sobre `--primary`.
- **Tamaño de letra del sistema.** Todo el texto va en `rem` (tras T70a), sin tamaño fijo en `html` ni bloqueo de zoom: a 125 % no hay desbordes horizontales. Las iniciales del avatar escalan con el avatar (a propósito).
- **Iconos sin texto.** Todos los botones y enlaces de icono tienen `aria-label`; los pines del mapa ganan `alt`.
- **Zonas táctiles de 44 px.** Arreglados: «Seguir» y «Unirme» (32 px de alto, ahora con una banda invisible de 44 px), «Cambiar» del formulario de quedada, el enlace de los estados vacíos y los botones + y − del mapa. Se aceptan: los chips (40 px de alto por diseño, DESIGN §4) y el nombre de la autora en una publicación (lleva al mismo perfil que el avatar de 44 px que tiene al lado).
- **Esqueletos en oscuro**: tokens `--skeleton-base`/`--skeleton-shine` (en oscuro `#1f1f1f`/`#333`), visibles sobre el negro.
- **Registrado:** BUG-171 (fila de persona y título del chat como `div` clicables, sin teclado), BUG-172 (pines del mapa de 25 × 41 px).

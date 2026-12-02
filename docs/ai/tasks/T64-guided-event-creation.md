# T64 — Crear quedada en 3 pasos con vista previa, «Repetir la última» y «Duplicar»

- **Estado:** pendiente
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T57c, T58a (maqueta validada), T58b, T63; los textos de «quién ve el punto» de T61 (D-056)
- **Rama sugerida:** `feat/T64a-guided-event-form`, `feat/T64b-repeat-duplicate`
- **Tamaño:** L (2 PRs)
- **Brief:** Q-2, Q-3, Q-5, UX-6, UX-7, UX-8. Historia: crear «Escaleras + trote 25 min» en menos de 30 s

## Objetivo
Que una capitana cree una quedada completa en menos de 30 segundos y la comparta por WhatsApp al terminar.

## Contexto
`features/events/components/EventForm.jsx` (con los campos de T57c), `LocationPicker.jsx`, `PlaceAutocomplete.jsx` (Photon, D-024), `TimeZoneSelect.jsx` (D-019), `pages/events/EventEditor.jsx`.

## Alcance
### T64a — Flujo guiado
> **Ajuste (D-074.4):** la **recurrencia no va aquí** (la añade T80b en el paso «Cuándo»). El diseño deja sitio a las etiquetas (T84, paso «Cómo»), a los campos de T87 (sección secundaria) y al aviso de duplicado (T78) para no rediseñar después.
- 3 pasos con indicador: **Qué y cuándo** (título, organizadora: yo o una de mis comunidades; tipo con su explicación; fecha y hora; duración) · **Dónde** (punto en mapa con buscador) · **Cómo** (distancia, nivel, terreno, ritmo, plazas, «Nadie se queda atrás»; sección secundaria visible con desnivel, ruta, descripción, enlace de inscripción y punto exacto).
- **Ritmo (D-068, 2026-12-02):** opcional, a la vista en «Cómo», con chips sugeridos según el nivel (p. ej. principiante → 7:00–8:00) y un chip «Sin ritmo fijo»; relleno con el de su última quedada; la vista previa dice «Ritmo: todos» si queda vacío; sin avisos al publicar, solo la pista «Ayuda a que sepan si encajan». Plazas vacías = sin límite.
- **Vista previa en vivo** de la `EventCard` tal como la verán las demás, siempre visible (UX-6).
- Selección con chips, selectores y deslizadores, no texto libre (UX-7). Valores por defecto: su comunidad (la única o la última usada), la franja horaria de su última quedada y el último punto usado.
- El mapa se centra en su zona (T59a) o en la de la comunidad elegida (Q-3); nunca en todo el país.
- «Publicar» dice qué falta (Q-4) y salta al paso correspondiente. Sin botón de borrador: al salir con algo escrito se guarda sola (D-053.4).
- Al publicar se entra en la quedada, que la primera vez muestra arriba la tarjeta final y **«Compartir por WhatsApp»** destacado (UX-8; sin pop-up, D-052 interpretaciones).
- La edición usa el mismo formulario (todos los pasos navegables).
### T64b — «Repetir la última» y «Duplicar»
- En el menú «+ Crear» y en la ficha (⋯ de la organizadora): copian todo menos fecha y estado; «Repetir la última» propone la misma franja la semana siguiente.

## Criterios de aceptación
- [ ] Crear una quedada típica con valores por defecto se hace en menos de 30 s (medido en la prueba UX-24).
- [ ] La vista previa coincide con la tarjeta publicada.
- [ ] El mapa nunca abre mostrando todo el país.
- [ ] Repetir y duplicar crean un borrador o publican con un toque, según estén completos.

## Tests requeridos
- Navegación entre pasos; qué falta; valores por defecto; duplicar. `/ui-review`.

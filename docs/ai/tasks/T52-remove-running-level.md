# T52 — Fuera el «nivel» (de usuaria y de quedada) y repaso de datos de relleno

- **Estado:** T52a hecho (PR de `refactor/T52a-remove-level-ui`); T52b pendiente (spec 2026-11-18, revisión de Yago en iPhone)
- **Fase:** Octava ronda (2026-11-18)
- **Depende de:** —. Va antes de T51, que rehace los filtros de Quedadas
- **Rama sugerida:** `refactor/T52a-remove-level-ui`, `docs/T52b-filler-audit`
- **Cierra bugs:** —
- **Tamaño:** S–M
- **Decisión:** D-045

## Objetivo
Para Yago, el nivel (principiante/intermedio/avanzado) no aporta nada y parece relleno. Sale en el perfil y en las quedadas. **Se quita de la interfaz.** Hay que hacerlo sin romper datos ni recomendaciones, y aprovechar para buscar otros datos que estén en la misma situación.

## Contexto (main a 2026-11-18)
- Enum `user/domain/RunningLevel`. `user_profiles.running_level` (usuaria) y `events.level` (quedada).
- Dónde se ve:
  - **Perfil**: etiqueta `pf-level` (`pages/profile/Profile.jsx`, líneas ~114–198). **No hay ningún sitio en la app para editarlo**: solo lo rellena el seed, así que en la práctica siempre está vacío o es de prueba.
  - **Quedadas**: campo «Nivel» del formulario (`EventForm.jsx`), etiqueta en `EventCard.jsx` y `EventDetail.jsx`, filtro «Nivel» (`EventFilters.jsx`, `eventFilters.js`) y parámetro `level` del listado.
- **Recomendaciones (T32):** `UserRecommendationRepository` (peso `userLevelWeight`, `same_level`) y `CommunityRecommendationRepository` (`level_match`, la mitad de la afinidad de T32g).

## T52a — Quitar el nivel de la interfaz y de las recomendaciones
- **Frontend:**
  - Fuera la etiqueta del perfil, el campo del formulario de quedada, la etiqueta de tarjeta y detalle, y el filtro.
  - Borra las etiquetas, estilos (`pf-level*`, `event-card__level`…) y tests que se queden sin uso.
- **Backend, de forma aditiva y sin migración destructiva:**
  - Las columnas `running_level` y `events.level` **se quedan** en la BD. Ya no se escriben desde la app y dejan de salir en los DTO.
  - Quitarlas del todo queda para más adelante, con su propia migración, si Yago lo confirma pasado un tiempo.
  - `CreateEventDto` / `UpdateEventDto`: el campo `level` se **ignora** si llega (compatibilidad con clientes con caché, PWA). No da error. Documéntalo.
  - El parámetro `level` de `GET /api/events` se acepta y no filtra, o se quita si nada lo usa. La PR decide y lo justifica con `grep` del front.
  - **Recomendaciones:**
    - Usuarias: el peso del nivel pasa a 0 y se borra el término.
    - Comunidades: `level_match` sale de la afinidad, que queda solo con el tipo de quedada (antes la mitad cada uno; ahora, el tipo con peso completo).
    - Actualiza los tests de puntuación y `RecommendationProperties`.
  - Exportación de datos (T24d): si incluía el nivel, deja de hacerlo solo cuando el campo deje de existir; hasta entonces se exporta lo que haya (es dato suyo).
- **Contrato:** `docs/api-contract-v1.json` sin `runningLevel` ni `level`.
- **Tests:**
  - Vitest: no aparece «Nivel» en el perfil, el formulario, la tarjeta, el detalle ni Quedadas.
  - IT: crear una quedada con `level` en el cuerpo no falla y no lo guarda.
  - Tests de recomendaciones con los pesos nuevos.

## T52b — Repaso de «relleno» (docs)
Yago sospecha que hay más datos así. Revisa pantalla por pantalla (perfil propio y ajeno, comunidad, tarjeta y detalle de quedada, publicación, Ajustes) y haz una tabla en esta ficha: **dato · dónde sale · si se puede editar · si alguien lo usa (filtro, recomendaciones) · propuesta (quitar / mantener / mejorar)**.
- Candidatos a mirar: contadores que casi siempre valen 0, campos que no se pueden editar, etiquetas repetidas, datos de la tarjeta de quedada que ya están en el bloque de fecha…
- **No quites nada más en esta tarea**: Yago decide con la tabla. Es una PR solo de docs.

## DESIGN.md
- Quita «nivel como etiqueta discreta» de la sección del perfil.
- Quita «nivel» de la sección de Quedadas: T51 la rehace.

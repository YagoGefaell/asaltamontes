# T52 — Fuera el «nivel» (de usuaria y de quedada) y repaso de datos de relleno

- **Estado:** **Obsoleta (D-052.2, 2026-11-30)**: el nivel vuelve, obligatorio en la quedada y opcional en el perfil (T57a). La tabla de T52b sirve de referencia para el perfil de corredora (Q2, P-1). Antes: T52a hecho (#358); T52b hecho (tabla abajo, esperando la decisión de Yago fila a fila)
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

### Resultado del repaso (2026-11-19)
No hay deportes, redes ni fechas visibles en el perfil. `birth_date` y `phone_number` existen en `user_profiles`, pero no salen en ningún DTO ni en ninguna pantalla. **La ciudad de usuaria no es relleno**: es lo único del perfil que usan las recomendaciones (usuarias, comunidades y Explorar).

| # | Dato | Dónde sale | ¿Editable? | ¿Lo usa algo? | Propuesta |
|---|---|---|---|---|---|
| 1 | Portada de la quedada (`imageUrl`) | Detalle de quedada (`EventDetail.jsx`) | **No**: no está en el formulario, ni en `Create/UpdateEventDto`, ni en el seed | No | **Quitar** de la pantalla y del resumen, o **mejorar** añadiéndola al formulario. Hoy nunca sale |
| 2 | Día y mes en la línea de texto de la tarjeta | Tarjeta de quedada en las pestañas de perfil y de comunidad (sin `grouped`) | Sí (fecha) | Rango de fechas | **Quitar** la fecha de la línea de texto: ya está en el bloque naranja. Dejar hora y lugar |
| 3 | «Comunidad verificada por Asaltamontes» | Perfil de comunidad | Se pide en ajustes | Peso en las recomendaciones | **Quitar** el texto: repite el sello junto al nombre |
| 4 | Check «Cuenta verificada» de usuaria | Perfil de usuaria | No: lo pone el backend al verificar el email | Solo con `verification.enforce`, apagado por defecto | **Mejorar** o **quitar**: solo dice que el email está verificado, sale en casi todas y usa el mismo icono que el sello de comunidad, que sí significa algo |
| 5 | Contador «Quedadas» de la comunidad | Perfil de comunidad | No | No | **Quitar**: no es un total (sale «10+» de la primera página), casi siempre vale 0 y la pestaña de al lado ya lo enseña |
| 6 | Nombre de comunidad dos veces; username dos veces si no hay nombre | Cabecera y bloque del perfil de comunidad y de usuaria | Sí | Búsqueda | **Mejorar**: no repetir el nombre en el bloque cuando ya está en la cabecera |
| 7 | Etiquetas de rol: «Eres la propietaria», «Eres la organizadora», «Organizas» | Comunidad, detalle y tarjeta de quedada | — | No | **Mantener** «Organizas» en la tarjeta (sirve en listas) y **quitar** las otras dos: el ☰ de ajustes y la sección «Organiza» ya lo dicen |
| 8 | Plazas dos veces en el detalle | Detalle de quedada (dato de arriba y «Ver todas (N)») | Plazas sí | No | **Mantener** una sola |
| 9 | Contadores que casi siempre valen 0: Seguidoras/Siguiendo, me gusta y comentarios, lista de espera | Perfil, publicación, detalle de quedada | No (se calculan) | Seguidoras y me gusta: recomendaciones | **Mantener**: son el estilo Instagram y crecen con el uso. La lista de espera ya se oculta en 0 |
| 10 | Tipo de quedada (Quedada, Entrenamiento…) | Detalle (no en la tarjeta) | Sí | El backend tiene filtro `type`, pero ninguna pantalla lo manda | **Mantener** y **mejorar** cuando haya búsqueda de quedadas por tipo, o **quitar** si no aporta |
| 11 | Desnivel | Tarjeta y detalle | Sí | Ningún filtro | **Mantener**: es dato de montaña útil aunque no se filtre |
| 12 | Ciudad y provincia de comunidad | Perfil y fila de comunidad | Sí | Recomendaciones; el backend también filtra por ellas, pero el front no lo manda | **Mantener**. Los parámetros `city`/`province` de la búsqueda no los usa nadie |
| 13 | Plural de plazas sin límite: «1 apuntadas» | Tarjeta de quedada | — | — | **Mejorar** (es una errata de texto, no relleno): «1 apuntada» |

**Recomendación:** quitar 1 (o añadir la portada al formulario), 2, 3, 5 y las dos etiquetas de 7; mejorar 4, 6 y 13. El resto se mantiene. Cada cambio en su PR de UI después de que Yago decida.

## DESIGN.md
- Quita «nivel como etiqueta discreta» de la sección del perfil.
- Quita «nivel» de la sección de Quedadas: T51 la rehace.

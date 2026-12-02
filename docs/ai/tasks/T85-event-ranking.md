# T85 — Recomendación puntuada de quedadas

- **Estado:** pendiente
- **Fase:** B · **Área:** recomendación · **Prioridad:** alta · **Tipo:** reajuste
- **Propuesta:** P14 · **Decisión:** D-066, T7, T8
- **Depende de:** T75 (oficial), T79 (trayectoria), T84 (etiquetas)
- **Rama sugerida:** `feat/T85-event-ranking`
- **Tamaño:** M

## Objetivo
Que «Próximas cerca de ti» muestre primero lo relevante y fiable, dejando sitio a organizadoras nuevas con buena trayectoria.

## Contexto
- `UpcomingNearService` + `EventSearchRepositoryImpl.upcomingNear` (hoy: por fecha, radio 25/50 km, 7/14 días).
- Patrón de puntuación configurable: `RecommendationProperties`, `CommunityRecommendationRepository`.

## Alcance
- Filtro duro (D-066.1); relevancia: cercanía en fecha, distancia, nivel compatible (con el del perfil si lo tiene; `ALL` = todos) y ritmo compatible (sin ritmo = todos); multiplicador de confianza ×1,5 / ×1,2 / ×1; 1 de cada 5 huecos para quedadas de miembros con organizadora de ≥ 2 quedadas con asistentes confirmadas (mínimo, no techo). Todo en `asaltamontes.recommendations.events.*`.
- Lo patrocinado nunca entra en esta puntuación (T8; lo coloca T92).
- Opcional: «Por qué ves esto» con una línea («Cerca de ti · a tu ritmo»).
- Medir la consulta (hoy 3,5 ms).

## Criterios de aceptación
- [ ] A igual relevancia, la oficial va antes.
- [ ] Con candidatas, 1 de cada 5 posiciones es de una organizadora con trayectoria; fuera de esos huecos compiten igual.
- [ ] Sin ritmo o con `ALL` nunca penaliza.

## Tests requeridos
- Unitarios de la puntuación; IT del orden y de los huecos con datos sembrados.

# T32 — Recomendaciones con puntuación

- **Estado:** **Se reformula (D-052, 2026-11-30)**: las recomendaciones pasan a servir a «Próximas cerca de ti» (T59) y a C-4; se replantea en Q2 al rehacer Inicio. Antes: en curso. **T32a (comunidades) hecha** (`feat(community): scored community recommendations`). **T32b (usuarias) hecha** (`feat(user): scored user recommendations`, `GET /api/recommendations/users`, sin migración, componente compartido `ActiveAccountSql`). **T32c (front de Inicio) hecha**: comunidades (PR `feat(front): home consumes scored community recommendations`, que la llamó «T32b» por error) y usuarias (`getRecommendedUsersRequest` + `useCursorList`); `/api/users/suggestions` y `getSuggestionsRequest` retirados. T32d pendiente. T32a/T32b siguen las recomendaciones de las preguntas abiertas (1, 3, 4, 5, 8) a la espera de la confirmación de Yago. Sin T33 todavía: el peso «verificada» (10) no se aplica y se añadirá con T33a
- **Fase:** después de T22 (descubrimiento)
- **Depende de:** T22 (hecha: publicaciones y Explorar), T23a (perfiles privados, hecha), T13 (bloqueos, hecha). Usa T33 si ya existe (señal «verificada»). **T29l (fila «Sugeridas para ti» en Comunidades) fue descartada por Yago**: ya no es dependencia ni consumidor.
- **Rama sugerida:** `feat/T32a-recommendation-stats` … (ver partición)
- **Cierra bugs:** —
- **Tamaño:** L (4–5 PRs)

## Objetivo
Que a cada usuaria le aparezcan las comunidades, usuarias (y, si Yago lo quiere, quedadas y publicaciones de Explorar) que más valor tienen para ella, en lugar de listas ordenadas por miembros o por fecha.

## Decisiones de Yago (2026-10-29)
- Una **puntuación** común, aplicada a comunidades, quedadas, usuarias y (más adelante) publicaciones de Explorar.
- **Señales** (todas): cercanía (ciudad/provincia, sin GPS); tamaño y actividad reciente (una comunidad grande sin actividad puntúa poco); su círculo (comunidades donde están personas que sigue, quedadas a las que van ellas, usuarias a las que siguen sus seguidas); verificada (T33, bonus); afinidad (parecido con lo que ya hace).
- **Explorar** es para descubrir lo que **no sigue**: fotos de perfiles y comunidades públicas que no sigue, ordenadas por la puntuación, sin repetir lo que ya ve en Inicio.
- Nunca se recomienda lo que no puede ver (comunidades privadas a no miembros, perfiles privados a no seguidoras, T23) ni a usuarias con bloqueo en cualquier dirección (D-022).

## Estado del código del que se parte (origin/main, 2026-11-01)
- **Usuarias:** `GET /api/users/suggestions` (`UserAccountRepository.findSuggestions`): seguidas de mis seguidas o con comunidad compartida, excluye a la propia, a las ya seguidas y los bloqueos, ordena por `followersCount`. Consumidor: `Home.jsx` (`getSuggestionsRequest`). Recorre `users` con `EXISTS` por fila: es O(usuarias).
- **Comunidades:** no hay endpoint de sugerencias. `Home.jsx` pide `GET /api/communities` (búsqueda) y filtra **en el cliente** las que ya tiene (`!c.role`), así que una usuaria miembro de muchas puede recibir una página sin candidatas. El listado incluye comunidades privadas (nombre visible, se entra por solicitud, T19).
- **Quedadas:** el listado `/api/events` (`EventSearchRepositoryImpl`, Criteria API) filtra por ciudad, fechas, tipo, nivel, distancia; no hay ranking ni fila de recomendadas en ninguna pantalla. `Event` tiene `type` (MEETUP/TRAINING/RACE/TRIP), `level` (`RunningLevel`), `city`, `attendee_count`, `capacity`. **No existe «deporte»**: la afinidad solo puede usar tipo y nivel.
- **Explorar:** `GET /api/explore/posts` (`PostQueryRepository`, `Scope.EXPLORE`, `EXPLORE_ONLY`): publicaciones con foto de comunidades públicas y perfiles públicos que **no** están en su feed de Inicio; orden `created_at DESC, public_id DESC`, cursor opaco `OpaqueCursor`. Consumidor: `ExploreGrid` (Buscar sin texto, `getExplorePostsRequest`).
- Perfil: `UserProfile.city`, `runningLevel`, `followersCount`, `isPublicProfile`. Comunidad: `city`, `province`, `memberCount`, `visibility`. Índices útiles: `idx_following`, `idx_follower`, `idx_events_city_starts_at`, `idx_posts_community_created`, `idx_posts_author_created`.
- Tareas programadas: `SchedulingConfig` + `@Scheduled` (hay precedentes: `EventReminderJob`, `NotificationRetentionService`). Sin Redis (después de la demo).
- Último esquema en `origin/main`: V25; V26 es de la PR #171 (T24c, abierta). La migración de T32 toma el siguiente libre **al implementar** (hoy V27, o V28 si T33a va antes).

## Alcance mínimo recomendado
Lo que hoy tiene pantalla: **comunidades** y **usuarias** (filas de Inicio) y **Explorar**. Las **quedadas recomendadas no tienen dónde mostrarse** y Yago rechaza añadir pantallas o menús: se deja el endpoint de quedadas como **opcional (T32e)** hasta que decida dónde (pregunta 1). Sin él, las señales «círculo» y «afinidad» se aplican solo a comunidades y usuarias.

## Puntuación
Calculada en SQL por petición sobre un conjunto **acotado de candidatas** (ver Rendimiento), con pesos en `asaltamontes.recommendations.*` (`RecommendationProperties`, valores por defecto en `application.properties`, documentados en README). Nunca se expone la puntuación ni el motivo en la API.

Pesos iniciales propuestos (suman 100 como máximo; son un punto de partida para ajustar con datos reales, pregunta 3):

**Comunidades**
| Señal | Cálculo | Peso |
|---|---|---|
| Cercanía | misma ciudad (sin distinguir mayúsculas ni tildes, como la búsqueda actual) = 1; misma provincia = 0,4; si la usuaria no tiene ciudad, 0 | 30 |
| Actividad | `ln(1 + posts_7d·2 + events_30d·3 + messages_7d/20)` normalizado al máximo de las candidatas | 25 |
| Círculo | nº de seguidas por mí que son miembros (no baneadas), tope 5, ÷ 5 | 20 |
| Tamaño | `ln(1 + memberCount)` normalizado; **multiplicado por 0,2 si no hay actividad** (grande y muerta puntúa poco) | 10 |
| Verificada (T33) | 1 si `verified_at` no es null | 10 |
| Afinidad | no aplica a comunidades en v1 (no tienen tipo ni nivel); su peso se reparte en actividad y círculo | 5 |

**Usuarias**
| Señal | Peso |
|---|---|
| Seguidas de mis seguidas (cuántas, tope 5) | 35 |
| Comunidades compartidas (tope 3) | 25 |
| Misma ciudad | 20 |
| Mismo `runningLevel` (afinidad) | 10 |
| `followersCount` (`ln`, normalizado) | 10 |

**Quedadas (T32e, si se hace)**: ventana próximos 14 días (`asaltamontes.recommendations.events-window-days`); proximidad en el tiempo 25; ciudad 25; círculo (seguidas que van u organizan, tope 5) 20; afinidad (mismo `type` que las que ha ido en los últimos 12 meses o `level` = su `runningLevel`) 15; comunidad donde ya es miembro 10; verificada 5. Solo `SCHEDULED`, con plazas, que no organiza ni a las que ya va.

**Explorar (T32d)**: candidatas = publicaciones con foto de los últimos `explore-window-days` (14) que ya cumplen `EXPLORE_ONLY`. `score = recencia·w_r + ln(1 + likes + 2·comentarios)·w_p + círculo + verificada` donde la recencia decae por **días enteros** (`exp(-edad_días/7)`), de modo que el orden es estable dentro del día. Pesos por defecto 50 recencia / 30 popularidad / 15 círculo (autora seguida por alguien a quien sigo, o comunidad con miembros que sigo) / 5 verificada (pregunta 2).

Cercanía, círculo y afinidad se calculan **para quien pide**; actividad y tamaño son globales y salen de la tabla de agregados.

## Modelo de datos (migración `V<n>__community_activity_stats.sql`)
```sql
CREATE TABLE community_activity_stats (
    community_id  bigint       NOT NULL,
    posts_7d      integer      NOT NULL DEFAULT 0,
    events_30d    integer      NOT NULL DEFAULT 0,
    messages_7d   integer      NOT NULL DEFAULT 0,
    refreshed_at  timestamp(6) NOT NULL DEFAULT now(),
    CONSTRAINT pk_community_activity_stats PRIMARY KEY (community_id),
    CONSTRAINT fk_cas_community FOREIGN KEY (community_id) REFERENCES communities (id) ON DELETE CASCADE
);
```
- Una fila por comunidad **con actividad**; sin fila = actividad cero (el `LEFT JOIN` con `COALESCE`). Sin `public_id` ni API: es interna (D-021 solo exige id público a lo que se expone).
- Refresco por `@Scheduled` cada `asaltamontes.recommendations.stats-refresh-minutes` (15) en una sola sentencia de upsert por agregados (posts por `idx_posts_community_created`, quedadas por comunidad, mensajes de la conversación de comunidad) que además borra las filas que quedan a cero. No se calcula en la petición.
- Antes de implementar, comprobar que los mensajes de la conversación de comunidad tienen índice `(conversation_id, created_at)`; si no, añadirlo en la misma migración (objeto nuevo, sin tocar los previos a Flyway, BUG-049).
- No hay tabla de agregados de usuarias: su actividad no es señal en v1.

## Reglas de visibilidad (todas en la consulta, no en memoria, D-023)
**Comunidades** — se excluyen: privadas (siempre, pregunta 4); aquellas de las que ya es miembro en cualquier estado (miembro, moderadora, baneada) o tiene solicitud pendiente de unión o rechazada con cooldown vigente; las que tienen como propietaria a una usuaria con bloqueo en cualquier dirección con ella, suspendida (`suspended_until` futuro o permanente) o con cuenta en borrado (`deletion_requested_at` / `deleted_at`, V26).
**Usuarias** — se excluyen: ella misma; las que ya sigue o tiene solicitud de seguimiento pendiente; bloqueos en cualquier dirección; suspendidas; cuentas en borrado o borradas (hoy `findSuggestions` no lo filtra: cubrir con la misma condición que use BUG-88 para evitar dos criterios); con `verification.enforce`, cuentas sin correo verificado. **Perfiles privados sí pueden aparecer** (nombre, avatar y botón Seguir, que es lo que T23a ya enseña a cualquiera; nunca sus publicaciones) — pregunta 5.
**Explorar** — se mantiene `EXPLORE_ONLY` y se añade que la autora no esté suspendida ni en borrado. Los bloqueos y las comunidades donde está baneada ya los aplica `select`. D-026 no aplica (no es vista de moderación).
**Quedadas (T32e)** — solo las que ya ve en el listado normal: se **reutiliza el predicado de visibilidad de `EventSearchRepositoryImpl`** (extraído a un método compartido, no duplicado), más organizadora no bloqueada ni suspendida.
Un único componente de «cuenta activa» (suspendida, en borrado) compartido por las tres consultas; si BUG-88 lo introduce antes, T32 lo reutiliza.

## Endpoints y contratos (`docs/api-contract-v1.json`)
Ids públicos y cursores opacos (D-021), comunidades por `slug` y usuarias por `username`; paginados. Siempre con sesión.

| Método y ruta | Respuesta |
|---|---|
| `GET /api/recommendations/communities?limit&cursor` | `CursorPageDto<CommunitySearchDto>` (mismos campos que la búsqueda, `role` siempre null, + `verified` de T33) |
| `GET /api/recommendations/users?limit&cursor` | `CursorPageDto<UserSearchDto>` (mismos campos que `/api/users/suggestions`) |
| `GET /api/explore/posts?before&limit` | **Sin cambio de contrato**: solo cambia el orden (T32d); `before` sigue siendo opaco |
| `GET /api/recommendations/events?limit&cursor` (T32e, opcional) | `CursorPageDto<EventSummaryDto>` |

- `limit` por defecto 10, máximo 30 (las filas de Inicio piden 10; no hay scroll infinito sobre recomendaciones).
- **Cursor**: la puntuación depende de la usuaria y cambia con el tiempo, así que el cursor opaco lleva `(score entero redondeado, public_id)` y la siguiente página es «score menor, o igual con public_id menor». Entre páginas puede haber algún duplicado o hueco; el cliente deduplica por id (como en `useCursorList`). Es aceptable porque se consumen 1–3 páginas.
- `/api/users/suggestions` se mantiene hasta que el front migre y se **elimina en T32c** (no se dejan dos criterios de «sugeridas»).
- Límite de lectura por usuaria `asaltamontes.rate-limit.recommendations-per-minute` (30) en `UserActionLimiter` (las consultas son las más caras de la API); 429 con `Retry-After`. Explorar entra en el mismo límite.

## Rendimiento con miles de usuarias
- **Candidatas primero, puntuar después.** Cada consulta arma un conjunto acotado y puntúa solo ese: comunidades = públicas con ciudad/provincia coincidentes, con miembros que sigo, o top N por actividad (N = 200); usuarias = seguidas de mis seguidas (con tope de 5.000 aristas), misma comunidad (top 20 por comunidad) y misma ciudad (top 100 por `followersCount`). `findSuggestions` actual no lo hace (`EXISTS` por cada fila de `users`).
- Seguidas de mis seguidas: peor caso 200 seguidas × 200 = 40.000 filas; con `idx_follower`/`idx_following` y el tope es admisible. Medir con la semilla de T28 (miles de usuarias, comunidades y publicaciones) y dejar el `EXPLAIN ANALYZE` y los tiempos en la PR. Objetivo: p95 < 150 ms por endpoint con T28.
- Actividad y tamaño salen de `community_activity_stats` (lectura por PK), nunca de contar posts o mensajes en caliente.
- Explorar: la ventana de 14 días acota el conjunto; ordenar en memoria de BD unas cuantas miles de filas es barato, pero hay que medirlo. Si no sale, plan B: precalcular `explore_score` por publicación en el mismo job de agregados.
- Si aun así hiciera falta, caché por usuaria de 60 s en proceso (`Caffeine`, sin Redis). No se añade de inicio.
- Primera versión **sin infraestructura nueva**: ni Redis, ni cola, ni servicio aparte. Cuándo pasar a otra cosa: si el p95 con la carga real supera 300 ms o la tabla de usuarias supera ~100.000.

## Plan de tests
Backend (JUnit + Testcontainers), un test de integración por regla de visibilidad:
- **Exclusión:** comunidad privada no sale a no miembros; la que ya es suya, baneada o con solicitud pendiente no sale; comunidad con propietaria bloqueada en cualquier dirección, suspendida o en borrado no sale; usuaria bloqueada (ambas direcciones), ya seguida, suspendida, en borrado o ella misma no sale; perfil privado sale solo como tarjeta (y sus publicaciones no salen en Explorar); post de comunidad privada o de perfil privado ajeno no sale en Explorar.
- **Orden:** misma ciudad antes que otra; comunidad activa antes que grande y muerta; con seguidas dentro, antes; verificada con el mismo resto, antes (si T33 existe); `ln`/tope no desborda con valores enormes. Test unitario de la fórmula con pesos por defecto y con pesos cambiados por configuración.
- **Estabilidad:** dos peticiones seguidas devuelven el mismo orden; paginación con cursor sin repetir ni perder elementos si no cambian los datos; cursor manipulado: 400.
- **Job de agregados:** cuenta bien con datos conocidos, borra filas a cero, es idempotente.
- **Límite:** la petición 31 en un minuto: 429.
- **Datos:** migración probada con datos; usuaria sin ciudad ni seguidas (sin señales) devuelve algo razonable (más grandes y activas) y no un 500.
- Rendimiento: test manual/escenario k6 sobre la semilla de T28 (no en CI).
Frontend (Vitest): Home pinta las filas desde los endpoints nuevos y se oculta una fila vacía; error y vacío sin romper el feed.

## Partición en PRs, dependencias y orden
Backend primero, luego front. Cada una ≤ 30 min de revisión.
1. **T32a — comunidades** (`feat(community): scored community recommendations`): migración + job de agregados + `RecommendationProperties` + `GET /api/recommendations/communities` + límite + tests + contrato. *Orden: después de T33a si se quiere la señal verificada desde el inicio.*
2. **T32b — usuarias** (`feat(user): scored user recommendations`): `GET /api/recommendations/users`, componente compartido de «cuenta activa», tests. Independiente de T32a (se puede en paralelo).
3. **T32c — front Inicio**: las filas de Inicio consumen los endpoints nuevos (adiós al filtrado en cliente en `Home.jsx`); se elimina `/api/users/suggestions` y `getSuggestionsRequest`. Sin cambio visual: `/ui-review /` solo para confirmar estados vacío/cargando/error y que las capturas no cambian. Depende de T32a y T32b.
4. **T32d — Explorar** (`feat(post): rank explore by score`): cambia el orden en `PostQueryRepository` y el cursor; sin cambio de contrato ni de front. Independiente de T32a; mejor tras T33a (señal verificada).
5. **T32e — quedadas (opcional)**: endpoint + extraer el predicado de visibilidad de eventos. Solo si Yago decide una pantalla (pregunta 1); su front sería otra PR con `/ui-review`.
- Orden recomendado: T33a → T32a ∥ T32b → T32c → T32d → (T32e). Migraciones: la que se mergee después renumera.
- Estimación: sin T32e, 4 PRs; la mayor es T32a (~500 líneas sin tests).

## Riesgos
- **Rendimiento de «seguidas de seguidas»** en el crecimiento: mitigado con candidatas acotadas y medido con T28; es el primer sitio donde mirar si se degrada.
- **Cursor sobre puntuaciones que cambian:** posibles repetidos; deduplicación en cliente y páginas pocas.
- **Fugas por bloqueos o privacidad:** el riesgo más caro; por eso un test por exclusión y la visibilidad en la consulta, no en memoria.
- **Pesos a ojo:** sin datos reales, los pesos son una hipótesis; por eso son configurables sin redeploy de código (solo propiedades) y no hay aprendizaje automático.
- **Job de agregados** corriendo en el único backend: si se escala a varias instancias hay que añadir un bloqueo (fuera de alcance hoy, D-016).
- Esta tarea toca datos personales y permisos de visibilidad: **la PR T32a/T32b pasa por el agente `security-reviewer`** (CLAUDE.md) y lo recoge en la PR.

## Preguntas abiertas para Yago
1. **Quedadas recomendadas: ¿dónde se ven?** Hoy no hay pantalla. *Recomiendo no hacerlo en esta tarea: sin fila ni sección nueva, T32e queda aparcada. Alternativa mínima si lo quieres: usar la puntuación como orden por defecto de «Quedadas» (sin pantalla nueva), pero eso cambia lo que ya funciona (fecha) y prefiero no tocarlo sin que lo pidas.* Si es no, se cierra el alcance en comunidades, usuarias y Explorar.
2. **Explorar: ¿cuánto pesa lo reciente frente a lo popular?** *Recomiendo recencia dominante (50/30) y ventana de 14 días: la cuadrícula siempre trae cosas nuevas aunque haya pocas publicaciones, y lo popular solo desempata. Con poca actividad en la demo, más peso a la popularidad dejaría siempre las mismas fotos arriba.*
3. **Pesos iniciales** (tablas de arriba). *Recomiendo arrancar con ellos y revisarlos con datos de la demo; son propiedades, se cambian sin tocar código.* ¿Alguna señal que quieras subir o bajar?
4. **Comunidades privadas: ¿no se recomiendan nunca?** (Hoy sí salen en la búsqueda, con solicitud de unión.) *Recomiendo que nunca se recomienden: una privada es de puertas cerradas y la recomendación la anunciaría a gente que no la ha buscado.*
5. **Perfiles privados: ¿pueden recomendarse como usuarias a seguir?** *Recomiendo que sí, solo tarjeta (nombre, avatar, Seguir → solicitud), igual que cuando alguien llega a su perfil por búsqueda (D-025); si no, las privadas nunca crecerían. Si prefieres que no, se excluyen en la consulta y es un cambio de una línea.*
6. **¿«Ocultar» una sugerencia?** *Recomiendo no en esta tarea* (añadiría un botón por tarjeta y una tabla de descartes; tu preferencia es menús limpios). Sin ocultar, una sugerencia que no le interesa sigue saliendo mientras no cambie su círculo; si se queda corto en la demo, se añade después (`recommendation_dismissals`, un ⋯ por tarjeta).
7. **¿Eliminamos `/api/users/suggestions`** al migrar Inicio (T32c) para no tener dos criterios? *Recomiendo sí; solo lo usa Inicio.*
8. **Confirmar que la fila «Sugeridas para ti» de Comunidades (T29l) queda descartada** y no hay que reservarle una consulta ni un endpoint.

## Notas de implementación de T32a
- Migración **V28** (después de V27 de T33a, #175). Incluye también `idx_messages_conversation_sent (conversation_id, sent_at)` para el job.
- Pesos de comunidades sin «verificada» ni «afinidad»: cercanía 30, actividad 27,5, círculo 22,5, tamaño 10 (el 5 de afinidad se reparte entre actividad y círculo). Puntuación entera 0–10000 (×100) para el cursor.
- «Misma provincia»: la usuaria no tiene provincia, así que cuenta si la provincia de la comunidad coincide con su ciudad o con la provincia de alguna comunidad suya. La comparación es `lower()` como la búsqueda actual (no quita tildes).
- Candidatas: locales, con seguidas dentro, y top N (200) por actividad y por tamaño entre las comunidades públicas elegibles (acotado por nº de comunidades, no de usuarias).
- Se excluye también a las comunidades con solicitud pendiente. Las rechazadas con cooldown solo existen en privadas, que nunca se recomiendan.

## Fuera de alcance
- Aprendizaje automático, ranking personalizado por clics, geolocalización por GPS (solo con «Cerca de mí», más adelante).
- Explicar por qué se recomienda algo («2 personas que sigues»), «ocultar» (pregunta 6), tipos de deporte (no existen en el modelo), notificaciones de recomendaciones.
- Caché distribuida o Redis (después de la demo).

## Notas de implementación de T32b
- Sin migración. `GET /api/recommendations/users` (`UserRecommendationRepository`, SQL nativo): mismos campos que `/api/users/suggestions` (`UserSearchDto`, `isFollowing` false). Cursor `(score, username)`: las usuarias no tienen `public_id`, se identifican por `username` (D-021).
- Pesos: círculo 35, comunidades compartidas 25, ciudad 20, mismo nivel 10, seguidoras (ln) 10; configurables (`asaltamontes.recommendations.user-*`).
- Candidatas: seguidas de mis seguidas (tope 5.000 aristas), top 20 por comunidad compartida, top 100 de su ciudad y top N (200) globales por seguidoras, para que sin señales salga algo razonable.
- Excluye: ella, ya seguidas, solicitud de seguimiento pendiente, bloqueos en ambas direcciones, cuentas no activas (`ActiveAccountSql`, compartido con la consulta de comunidades) y, con `verification.enforce`, sin correo verificado. Los perfiles privados salen como tarjeta.


## Notas de implementación de T32c
- Home pide `GET /api/recommendations/users?limit=10` con `useCursorList` (clave `username`) igual que comunidades; sin filtrado en cliente. Se retira `/api/users/suggestions` (controlador, servicio, `findSuggestions`, contrato, test); sus ITs de exclusión de cuentas inactivas y de N+1 pasan a usar el endpoint nuevo.
- Preguntas abiertas 3, 5 y 7 resueltas según la recomendación (pesos iniciales; perfiles privados como tarjeta; endpoint eliminado), pendientes de confirmación de Yago.

## Revisión de las recomendaciones (Yago, 2026-11-05)
Yago pidió revisar las recomendaciones de usuarias, publicaciones y comunidades para que de verdad muestren a cada una lo que más le interesa. Esto es el análisis del código actual y la propuesta. No se programa nada hasta que Yago decida (preguntas al final).

### Cómo funciona hoy
| Qué | Dónde se ve | Candidatas | Puntuación (pesos) |
|---|---|---|---|
| Usuarias (T32b) | Fila «Usuarias para seguir» de Inicio | Seguidas de sus seguidas, miembros de sus comunidades, de su ciudad, las más seguidas | Círculo (seguidas de sus seguidas) 35 · comunidades en común 25 · misma ciudad 20 · mismo nivel 10 · seguidoras (log) 10 |
| Comunidades (T32a) | Fila «Comunidades recomendadas» de Inicio | Públicas sin relación con ella: cercanas, con gente a la que sigue o las primeras por actividad y tamaño | Cercanía (ciudad 1 / provincia 0,4) 30 · actividad (publicaciones, quedadas y mensajes recientes) 27,5 · círculo 22,5 · tamaño 10 (×0,2 si no hay actividad) |
| Explorar | Cuadrícula de Buscar sin texto | Fotos de perfiles y comunidades públicas que no están en su Inicio | **Sin puntuación**: solo por fecha (T32d pendiente) |
| Inicio (feed) | Inicio | Sus comunidades y la gente a la que sigue | Cronológico (no es una recomendación) |
| Quedadas | — | — | Sin recomendación (T32e aparcada) |

### Qué falta para «lo que más le interesa»
Las señales actuales describen **dónde está** (ciudad, comunidades) y **a quién conoce** (seguidas de sus seguidas). No usan **lo que hace**, que es lo que mejor indica el interés.
1. **Usuarias que la siguen y ella no sigue.** Es la señal más clara para seguir de vuelta y no está ni entre las candidatas.
2. **Quedadas compartidas.** Haber ido a las mismas quedadas (`event_attendees`) dice más que vivir en la misma ciudad.
3. **Interacción.** Los «me gusta» y comentarios a publicaciones de alguien o de una comunidad (`post_likes`, `post_comments`) no cuentan. En comunidades, tampoco cuentan las quedadas de una comunidad a las que fue sin ser miembro.
4. **Afinidad deportiva.** El nivel solo puntúa si es exactamente el mismo. No se usan el tipo de quedadas a las que va (MEETUP, TRAINING, RACE, TRIP) ni el nivel de las quedadas de una comunidad.
5. **Verificada (T33 ya hecha).** El bonus que preveía T32 para las comunidades verificadas no se aplica.
6. **Explorar no está personalizado.** Es la pantalla de descubrir y ordena solo por fecha: no pesan cercanía, popularidad ni lo que ha gustado a su círculo.
7. **Siempre lo mismo.** Sin rotación ni forma de ocultar una sugerencia, las mismas tarjetas encabezan la fila día tras día aunque ya las haya descartado mentalmente.

### Propuesta (por partes, una PR cada una)
- **T32f — Usuarias, señales de comportamiento.**
  - Candidatas nuevas: quien la sigue y ella no sigue, y quien ha ido a sus mismas quedadas en los últimos 90 días.
  - Señales nuevas:
    - te sigue: 30
    - quedadas en común: hasta 25
    - interacción con sus publicaciones (sus «me gusta» y comentarios a ella, 90 días): hasta 15
  - Se reajustan los pesos de ahora: círculo 20, comunidades 15, ciudad 10, nivel 5, seguidoras 5.
  - Todo en la misma consulta, con límites de candidatas como ahora.
- **T32g — Comunidades, interés y verificada.**
  - Candidatas y señal: comunidades de quedadas a las que fue (90 días), hasta 20.
  - Afinidad: su nivel o los tipos de quedada que suele hacer coinciden con los de la comunidad en los últimos 90 días, hasta 10.
  - Verificada: bonus de 10.
  - Interacción con sus publicaciones (Explorar o el perfil de la comunidad): hasta 10.
- **T32d — Explorar con puntuación** (ya prevista). Puntúa por:
  - recencia, ventana de 14 días (40)
  - popularidad («me gusta» y comentarios en log, 25)
  - cercanía de la comunidad o la autora (15)
  - círculo: «me gusta» de gente a la que sigue (20)
  
  El cursor pasa a ser por puntuación, como en las filas de Inicio.
- **T32h — Rotación (opcional).** Una pequeña variación diaria, determinista por usuaria y día, entre candidatas con puntuación parecida, para que la fila no sea siempre igual. Si no basta, se añade «Ocultar sugerencia» (la pregunta 6 de arriba).
- **Medir.** Ver con datos de la demo qué sugerencias acaban en «Seguir» o «Unirse» antes de afinar pesos. Las propiedades ya permiten cambiarlos sin tocar código.

### Preguntas para Yago
1. ¿Hacemos T32f, T32g y T32d en ese orden? (Recomendado: T32d primero si Explorar es lo que más se usa; si no, T32f.)
2. ¿Rotación diaria (T32h) sí o no?
3. ¿Quedadas recomendadas (T32e)? Sigue sin pantalla. ¿La dejamos aparcada?
4. ¿Inicio sigue cronológico? (Recomendado: sí; un feed ordenado por algoritmo es otra decisión de producto.)

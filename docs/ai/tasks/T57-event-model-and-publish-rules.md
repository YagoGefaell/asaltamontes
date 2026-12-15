# T57 — Quedada: campos para decidir si ir, borradores y validación al publicar

- **Estado:** hecho (T57a V46, T57b V47, T57c)
- **Fase:** Q1 — La quedada en el centro (brief §9)
- **Depende de:** —
- **Rama sugerida:** `feat/T57a-event-fields`, `feat/T57b-event-drafts`, `feat/T57c-event-form-fields`
- **Cierra bugs:** BUG-151 (en T57b)
- **Tamaño:** L (3 PRs)
- **Brief:** §5 (Quedada), Q-2 (campos), Q-4, Q-7, P2. Decisiones: D-052.2, .8, .11

## Objetivo
Que una quedada dé la información para decidir si ir (nivel, ritmo, terreno, «Nadie se queda atrás») y que no se pueda publicar sin punto con coordenadas, distancia, nivel y terreno. Es lo primero que valida el ciclo (D-052.18) y lo que hace que todas las quedadas salgan en el mapa (E-7).

## Contexto
- `backend/.../event/domain/Event.java`, `EventType` (`MEETUP/TRAINING/RACE/TRIP`), `EventStatus` (`SCHEDULED/CANCELLED`), `EventVisibility` (`PUBLIC/COMMUNITY`).
- `EventService.create/update` valida coordenadas solo si llegan; `latitude/longitude`, `distance_km` y `meeting_point_name` son opcionales (V5).
- La columna `level` sigue en `events` y `user_profiles.running_level` sigue en la BD (D-045), con `BEGINNER/INTERMEDIATE/ADVANCED/EXPERT`. El API ignora `level` (T52a).
- `ends_at` opcional; `EventSchedule.DEFAULT_DURATION` = 12 h, que usan la visibilidad «En curso» (D-038.2) y el chat (V16).
- Frontend: `features/events/components/EventForm.jsx`, `utils/eventForm.js`, `utils/eventFormat.js` (`EVENT_TYPES`).

## Alcance

### T57a — Backend: campos nuevos y nivel de vuelta
- Migración (siguiente `V` libre; ojo con #390, que trae V45):
  - `events.level`: nuevo `CHECK` con `BEGINNER/INTERMEDIATE/ADVANCED/ALL`; `EXPERT` → `ADVANCED`. El nombre del constraint antiguo se busca por definición (BUG-049).
  - `user_profiles.running_level`: escala nueva `STARTING/FIVE_TEN_K/HALF_PLUS/TRAIL`; `BEGINNER` → `STARTING`, `INTERMEDIATE` → `FIVE_TEN_K`, `ADVANCED` y `EXPERT` → `HALF_PLUS` (D-052.2). Solo datos: la interfaz del perfil llega en la Fase 2 (P-1).
  - `events`: `terrain varchar(10)` (`ROAD/TRACK/TRAIL/MIXED`), `pace_min_s_per_km int`, `pace_max_s_per_km int` (segundos por km, SI; D-019), `no_one_left_behind boolean not null default false`, `duration_min int` (1–1440), `route_url varchar(500)`, `external_url varchar(500)`, `hosted_by_community boolean not null default false`.
  - Tipo `TRIP` → `EVENT` (datos y `CHECK`). `MEETUP` = Salida abierta, `TRAINING` = Entreno de comunidad, `RACE` = Carrera, `EVENT` = Evento.
  - ~~Visibilidad `PRIVATE`~~ **pasa a T60** y allí se descarta (D-074.2) (decidido al implementar T57a): toca todas las consultas de visibilidad (`canView`, listados, próxima quedada de cada comunidad, recomendaciones) y es donde vive el enlace.
- `ends_at` pasa a calcularse a partir de `duration_min` al guardar, para no tocar consultas de D-038. Se sigue aceptando `endsAt` en el API durante una versión (clientes con caché) y se convierte en duración.
- **Permisos (Yago, 2026-11-30, D-054):** cualquier miembro **activa** (no silenciada ni expulsada) puede asociar su quedada a la comunidad (`communityId`); hasta ahora solo podían la propietaria y las moderadoras. **Firmarla como la comunidad** (`hosted_by_community = true`) sigue siendo solo de la propietaria y las moderadoras. Si no, `403`. `hostedByCommunity` no se puede cambiar después. Las quedadas de comunidad que ya existían quedan firmadas por la comunidad (las crearon sus capitanas).
- `route_url` y `external_url`: solo `https://`, longitud máxima y sin `javascript:`.
- DTOs (`CreateEventDto`, `UpdateEventDto` con la semántica PATCH de D-020, `EventDetailsDto`, `EventSummaryDto`) y `docs/api-contract-v1.json`.

### T57b — Backend: borradores y reglas de publicación
- **Hecho así (2026-11-30):**
  - `publish` en el alta: `false` guarda un borrador y `true` publica exigiendo todo. **Si no llega, se publica como antes y sin exigir nada**, para que la app actual siga creando quedadas hasta T57c. Esa compatibilidad se quita en T64.
  - `GET /api/events/drafts` devuelve sus borradores.
  - En la ficha, una línea «Borrador» y el botón «Publicar», para que las organizadoras de V47 puedan publicar antes de T57c.
  - Las quedadas futuras que siguen publicadas pero no tienen nivel pasan a «Todos los niveles».
  - Las publicadas antes de T57a sin terreno ni distancia no se pasan a borrador: solo da 422 vaciar un campo obligatorio que la edición toca.
- `EventStatus.DRAFT`. Crear sin `publish: true` deja un borrador. `POST /api/events/{id}/publish` publica.
- **Para publicar** hace falta: `latitude` + `longitude`, `meeting_point_name` no vacío y distinto de «Por definir» (comparación sin mayúsculas ni acentos), `distance_km > 0`, `level` y `terrain`. Si falta algo: `422` con la **lista de campos que faltan** (código por campo), para que el botón diga qué falta (Q-4).
- Un borrador solo lo ve su organizadora: fuera de listas, mapa, búsqueda, perfil, comunidad, `.ics`, recomendaciones y chat. No se puede apuntar nadie. No genera notificaciones.
- Una quedada publicada no vuelve a borrador; editarla mantiene las reglas (no se pueden vaciar los obligatorios).
- **Migración de datos (D-052.8):** quedadas `SCHEDULED` **futuras** sin coordenadas, sin nombre de punto o con «Por definir» (y, ya con T57a, sin nivel o sin terreno) → `DRAFT`, con una notificación nueva `EVENT_MOVED_TO_DRAFT` a la organizadora («Tu quedada X necesita punto, distancia, nivel y terreno para volver a publicarse»). Las asistentes se conservan; al volver a publicar se les avisa con `EVENT_UPDATED`. Las pasadas no se tocan. **Decisión a confirmar en la PR:** las quedadas futuras con todo lo demás pero sin nivel ni terreno (todas las anteriores a T57a) también pasarían a borrador; alternativa: rellenar `level = ALL` y no exigir terreno a las ya publicadas. Recomendación: lo segundo, para no vaciar el calendario de golpe.

### T57c — Frontend: el formulario actual con los campos nuevos y «qué falta»
- **Hecho así (2026-12-01):** se puede organizar en cualquier comunidad de la que sea miembro, y la opción «En nombre de la comunidad» solo aparece siendo capitana (D-054). El tipo se elige entre opciones con su explicación, y la duración con chips (o «Otra»). El borrador se guarda al pulsar la flecha atrás con título y fecha válidos; el gesto de volver del navegador y cerrar la pestaña no lo guardan (lo resuelve T64). Editar un borrador muestra «Guardar y publicar». El mapa sigue abriendo en el país si el perfil no tiene ciudad (Q-3 es de T64).
- Paso intermedio hasta el flujo de 3 pasos (T64): el formulario de hoy gana nivel, terreno, ritmo, «Nadie se queda atrás», duración (en lugar de «Termina»), ruta y enlace de inscripción (este último solo en Carrera).
- Nivel y terreno con chips (UX-7; sustituye a la regla de `DESIGN.md` de desplegable a partir de 4 opciones). Ritmo con dos selectores min:seg.
- Tipos con su línea de explicación (Q-7).
- Un solo botón, «Publicar». **Sin botón «Guardar borrador»** (D-053.4): al salir del formulario con algo escrito se guarda sola como borrador, y una línea lo dice. Con campos que faltan, «Publicar» no se desactiva: dice qué falta («Falta: punto en el mapa, terreno») y lleva al primero.
- Los borradores salen en «Mis quedadas» del perfil con la etiqueta «Borrador».
- Fuera «Más opciones» plegado: sección secundaria visible (Q-2, D-052.1).

## Fuera de alcance
Flujo de 3 pasos y vista previa (T64), punto aproximado (T61), «Puede que sí» (T62), recurrencia (Fase 2), lista de distancias de carrera (Fase 3), nivel en el perfil (Fase 2).

## Criterios de aceptación
- [ ] No se puede publicar sin coordenadas, nombre de punto válido, distancia, nivel y terreno; el `422` lista lo que falta (Q-4).
- [ ] Un borrador no aparece en ningún listado, mapa ni búsqueda de otra usuaria, ni por id (`404`).
- [x] El contador del mapa coincide con las quedadas publicadas de la zona (E-7, BUG-151).
- [ ] La migración de nivel convierte los valores según D-052.2 y está probada sobre una BD con datos.
- [ ] Los tipos se muestran con su nombre y explicación (Q-7).
- [ ] Crear en nombre de una comunidad sin ser miembro devuelve `403`.

## Tests requeridos
- Integración: publicar con cada campo ausente (uno por caso) → `422` con ese campo; borrador invisible en búsqueda, mapa, perfil, comunidad, detalle ajeno e `.ics`; migración de datos con quedadas pasadas y futuras; `hosted_by_community` sin membresía.
- Frontend: el botón dice qué falta; chips de nivel y terreno; guardar borrador.

## Notas y riesgos
- Toca permisos (borradores visibles solo para su autora): `security-reviewer` en T57b.
- La migración a borrador afecta a datos reales de la beta: Yago revisa en la PR la lista de quedadas que cambiarían (consulta de solo lectura que él ejecuta).

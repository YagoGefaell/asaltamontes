# T59 — Inicio: «Próximas cerca de ti», tarjetas de quedada en el feed y aviso a la comunidad

- **Estado:** hecho
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T57b (solo publicadas), T58b (tarjeta). T59c y T59d dependen de T59a
- **Rama sugerida:** `feat/T59a-upcoming-near`, `feat/T59b-home-upcoming-strip`, `feat/T59c-feed-event-cards`, `feat/T59d-community-event-notice`
- **Tamaño:** L (4 PRs)
- **Brief:** V-1, V-2, V-3, C-3 («al unirse, sus quedadas aparecen en Inicio»). Decisiones: D-052.12, .14

## Objetivo
Que una usuaria vea las quedadas próximas sin buscarlas y que la organizadora no tenga que anunciarlas con un post (P1).

## Contexto
- `pages/home/Home.jsx`: feed de publicaciones (`getFeedRequest`) con filas de sugerencias (`suggestionRows.js`) y `PushPermissionCard`.
- El perfil guarda la ciudad como texto (`user_profiles.city`). La búsqueda de lugares usa Photon desde el navegador (D-024, `places.service.js`).
- Notificaciones: tipos `EVENT_*` en el dominio `notification`, con preferencias (V42) y push (T42).

## Alcance

### T59a — Backend: zona de la usuaria y quedadas próximas
- `user_profiles`: `home_lat`, `home_lng` (centro de la ciudad del perfil, redondeado). **Nunca la posición real** (D-052.12). Ciudad y centro son privados (D-055).
- Al guardar la ciudad desde Editar perfil, el frontend la geocodifica con Photon y manda el centro. El botón «Usar mi ubicación» pide el GPS **solo al pulsarlo**, hace geocodificación inversa a la ciudad (Photon `reverse`) y manda **la ciudad y su centro**, no las coordenadas del GPS. El backend redondea a 2 decimales igualmente (defensa en profundidad).
- `GET /api/events/upcoming-near?limit=` devuelve las quedadas publicadas, futuras o en curso, visibles para ella:
  1. de sus comunidades;
  2. públicas en un radio de **25 km** de su zona (propuesta, configurable). Pregunta abierta del brief §10: el radio por defecto se confirma en la PR.
  - Orden por fecha. Si hay menos de 3 en 7 días, amplía a 14 días y a **50 km** (V-1). Sin zona, solo las de sus comunidades.
  - Sin borradores ni privadas, respetando bloqueos (D-022) y visibilidad de comunidad.
- Distancia con fórmula de haversine sobre un rectángulo previo indexado (D-005: sin PostGIS). Medir la consulta.

#### Cómo quedó T59a (V48)
- La zona es **un solo valor** (D-055): `user_profiles.city` más `home_lat` y `home_lng`. Las columnas son `numeric` con 2 decimales, así que también redondea la BD. **Es privada:** el perfil público devuelve `city` vacío y la app ya no la muestra, ni siquiera en su propio perfil. En Editar perfil el campo se llama «Tu zona» y lleva la nota de privacidad. Escribir otra ciudad a mano borra el centro hasta que la app vuelva a mandar la zona. La política de privacidad sube a la versión 2026-12-01.
- `PUT /api/users/me/zone` `{city, latitude, longitude}` (devuelve el perfil propio con `homeZone`) y `DELETE /api/users/me/zone`. `homeZone` solo aparece en `GET /api/users/me` y en la exportación; la purga de la cuenta la borra.
- `GET /api/events/upcoming-near?limit=` (1–20, por defecto 10) → `{events, days, radiusKm}`. Radios, días y mínimo en `asaltamontes.events.upcoming-near.*`.
- Medida: con 300 000 quedadas (unas 4000 en 14 días), la consulta de ids tarda 3,5 ms. Sin materializar antes la ventana de fechas, el planificador recorría `idx_events_starts_at` desde la más antigua (95 ms, y crecía con el histórico).

### T59b — Frontend: franja «Próximas cerca de ti» en Inicio
- Primera sección de Inicio: franja horizontal de `EventCard` compactas, con «Voy» en cada una.
- Sin zona: **una sola línea** «Ve las quedadas de tu zona · Usar mi ubicación» (la ciudad se escribe en Editar perfil). Sin quedadas cerca: **la franja no sale** y empieza el feed. Nada de bloques vacíos en Inicio (D-053.2).
- `PushPermissionCard` deja de salir al abrir Inicio por primera vez (I-4 queda para la Fase 2; aquí solo no empeorarlo: no se añade nada que pida permisos al abrir).

#### Cómo quedó T59b
- **Intercalada en el feed** (Yago en la PR 405), no arriba del todo: es un tipo más de fila de `suggestionRows.js`, el primero en los turnos («Próximas cerca de ti» → usuarias → comunidades), tras la 3.ª publicación y cada 7. En un feed corto sale tras la 3.ª o tras la última; con el feed vacío, antes de la fila de usuarias. Tarjetas con borde y sombra suave, como las de sugerencias.
- `UpcomingNearStrip` (en `features/events`) pinta lo que le pasa Inicio (`useUpcomingNear`): con quedadas, la franja; si falla o no hay quedadas, nada. Sin zona (`radiusKm` null), la línea «Ve las quedadas de tu zona · Usar mi ubicación» (sin geolocalización en el navegador, enlace «Elegir mi zona» a Editar perfil).
- «Usar mi ubicación»: GPS al pulsar (precisión baja), Photon `reverse` con la posición redondeada a 2 decimales → ciudad → `locateCity` → `PUT /api/users/me/zone` con la ciudad y **su centro**. La posición no llega al servidor.
- Editar perfil: al guardar otra ciudad en «Tu zona», se localiza su centro y se manda la zona (si Photon falla, queda solo la ciudad).
- La tarjeta de notificaciones no sale la primera vez que se abre Inicio (`asaltamontes.homeSeen` en este dispositivo).

### T59c — Tarjetas de quedada en el feed y «Mañana»
- El feed intercala la tarjeta de una quedada publicada por una de sus comunidades o por alguien a quien sigue (V-2), en orden cronológico de publicación. El día antes vuelve a aparecer con la etiqueta «Mañana».
- Mismas reglas de visibilidad que la franja; una quedada no sale dos veces seguidas (si está en la franja, el feed la puede repetir solo como «Mañana»).
- Cursor opaco que mezcla publicaciones y quedadas sin romper la paginación existente.
- **Absorbe la parte de Inicio de T90** (P10, D-074.4): «Mis próximas» (si tiene) y «Quedadas esta semana» como bloque principal, con «Ver todas», y el feed debajo con el título «Lo que ha pasado». Criterio: lo primero en Inicio son las quedadas de la semana.

#### Cómo quedó T59c (V65)
- **Sin «Quedadas esta semana» arriba de Inicio ni «Lo que ha pasado»**: Yago decidió en la PR 405 la franja intercalada (T59b), y esa sigue siendo la entrada a las quedadas de la semana. Aquí solo van las tarjetas del feed y «Mañana».
- `events.published_at` (V65): se pone al crear una quedada ya publicada o al publicar un borrador (no al escribirlo). Las ya publicadas toman su `created_at`. Índices parciales por comunidad y por organizadora.
- `GET /api/feed` añade `events: [{event, at, kind}]` sin tocar `items` ni el cursor: cada página trae las tarjetas del tramo de tiempo que cubren sus publicaciones (desde su última publicación, incluida, hasta el cursor con el que se pidió; la primera sin tope arriba y la última sin tope abajo), así que cada tarjeta sale en una sola página. Como mucho 10 por página.
- Entran las quedadas publicadas y **aún no terminadas** de sus comunidades (sin expulsión) y de quien sigue, con las reglas de visibilidad de siempre (privadas de comunidad, «Solo amigas», bloqueos, cuentas en borrado). Una quedada pasada no sale: no hay nada a lo que apuntarse.
- `kind: TOMORROW`: a las 00:00 del día antes (en la zona de la quedada) vuelve, hasta que empieza, sin nada encima: la tarjeta ya dice «Mañana 9:30». «Es mañana» va en la pestaña Quedadas, delante del título del día («Mañana · martes, 16 de diciembre»; «Hoy · …» el mismo día) (Yago, PR 463). Solo si se publicó antes de ese momento; si no, su propia tarjeta ya lo dice.
- La app mezcla por `at` (`mergeFeedPage`) y pinta `FeedEventCard` (la tarjeta completa de T58b). Si la quedada está en la franja, la tarjeta de publicación no se repite; la de «Mañana», sí.

### T59d — Aviso a las miembros cuando su comunidad publica una quedada (V-3)
> **2026-12-02 (D-060.5):** el aviso pasa a saltar con las quedadas que publica una **capitana** en cualquier comunidad, firmadas o no, porque solo las oficiales podrán firmar. Lo cambia T75.
> **Hecho** (`feat/T59d-community-event-notice`): sin migración. «Agrupada» se resuelve como `EVENT_UPDATED`: un solo aviso sin leer por persona y comunidad, y el más nuevo sustituye al anterior (el agrupado de T40c cuenta personas, no quedadas). Los silencios de V17 son de moderación (no dejan publicar), no de avisos, así que no se aplican; para no recibirlo está su interruptor.
- Notificación nueva `COMMUNITY_EVENT_PUBLISHED` a las miembros activas de la comunidad cuando se publica una quedada en su nombre (`hosted_by_community`), salvo a la autora.
- Interruptor propio en Ajustes → Notificaciones; push según D-046/D-048; respeta silencios de comunidad (V17) y bloqueos.
- Agrupada si una comunidad publica varias seguidas (patrón T40c).

## Fuera de alcance
«Mis próximas quedadas» con cuenta atrás y el orden completo de I-1 (Fase 2), onboarding (Fase 2), recomendaciones (T32).

## Criterios de aceptación
- [ ] Inicio empieza con la franja, ordenada por fecha; con menos de 3 en 7 días amplía a 14 días y más radio (V-1).
- [ ] La zona guardada es el centro de la ciudad; el GPS solo se pide al pulsar el botón, y sus coordenadas exactas no llegan al servidor.
- [ ] Al unirse a una comunidad, sus quedadas aparecen en la franja (C-3).
- [x] Una quedada recién publicada sale en el feed de miembros y seguidoras como tarjeta, y el día antes con «Mañana» (V-2).
- [ ] Las miembros reciben el aviso V-3 respetando su preferencia.
- [ ] Sin quedadas cerca, Inicio no muestra ningún estado vacío: la franja desaparece (D-053.2).

## Tests requeridos
- Integración: radio y ampliación; sin zona; privadas, borradores y bloqueadas fuera; redondeo de coordenadas; paginación mezclada; aviso a miembros con y sin preferencia.
- Frontend: franja, estado sin zona, estado vacío.

## Notas y riesgos
- La zona es un dato personal (ubicación aproximada): `security-reviewer` en T59a. Añadirla a la exportación de datos (T23) y a la política de privacidad (la actualiza T69b).

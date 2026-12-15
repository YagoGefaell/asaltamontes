# T80 — Quedadas recurrentes (series)

- **Estado:** hecho (T80a, T80b y T80c)
- **Fase:** A · **Área:** quedadas, notificaciones · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P1 (brief Q-6) · **Decisión:** D-065
- **Depende de:** T79 (para la regla de 3 sin confirmar), T64a (formulario guiado)
- **Rama sugerida:** dividir: `feat/T80a-series-backend`, `feat/T80b-series-front`, `feat/T80c-series-ghosts`
- **Tamaño:** L (3 PRs)

## Objetivo
Crear costumbre: «Martes 19:00, Samil, 6:30 min/km» avisa cada semana sin que nadie haga nada.

## Alcance
### T80a — Backend
- Migración: `event_series` (`public_id`, organizadora, comunidad, firmada, frecuencia `WEEKLY`/`BIWEEKLY`, día y hora local, zona horaria, plantilla de campos, `ends_on` opcional, estado) y `events.series_id`, `events.series_index`. `event_series_members` (quién está apuntada a la serie).
- Crear una serie genera las próximas **4** ocurrencias como quedadas normales; una tarea diaria mantiene 4 por delante (idempotente).
- Apuntarse a la serie apunta a las futuras (con lista de espera si están llenas) y a las que se generen. Salir de una ocurrencia no saca de la serie; salir de la serie cancela las futuras.
- Editar una ocurrencia solo la cambia a ella; editar la serie cambia las futuras no editadas a mano. Cancelar una ocurrencia avisa como hoy; cancelar la serie cancela las futuras.
- Límite de abiertas (T78): una serie cuenta como una.
- Preferencia `push_preferences.event_reminders` (interruptor «Recordatorios de quedadas»).
### T80b — Frontend
- En el paso «Cuándo» del formulario: «Se repite: No · Cada semana · Cada dos semanas».
- Ficha: «Se repite cada martes» y «Apuntarme a todas» / «Solo a esta».
- Ajustes: interruptor de recordatorios.
### T80c — Contra apuntadas fantasma
- Recordatorio de 24 h con acción **«Esta semana no puedo»** (cancela esa ocurrencia). En Safari de iPhone no hay acciones en las notificaciones: el toque abre la ocurrencia con ese botón destacado.
- Con **3 ocurrencias seguidas** sin asistencia confirmada (T79), notificación «¿Sigues en [serie]?» (Sí / Salir); sin respuesta en 7 días, sale de las futuras sin penalización. Valores en la configuración.

## Criterios de aceptación
- [x] Una serie semanal tiene siempre 4 ocurrencias futuras; la quincenal, cada 14 días.
- [x] Apuntada a la serie, recibe los recordatorios de cada ocurrencia sin hacer nada.
- [x] Cambiar o cancelar una ocurrencia no toca las demás.
- [x] «Esta semana no puedo» libera su plaza solo esa semana.
- [x] Tras 3 sin confirmar y sin respuesta, sale de las futuras.

## Cómo quedó T80a (interpretaciones, se confirman en la PR)
- API: `POST /api/events` con `repeat {frequency, endsOn?}` crea la serie (la respuesta es la 1.ª ocurrencia); la serie se maneja desde cualquiera de sus ocurrencias: `POST /api/events/{id}/series/join|leave|cancel` y `PATCH /api/events/{id}/series` (campos de la quedada salvo la fecha, más `time` y `endsOn`). `EventDetails.series` dice si se repite.
- Una serie se publica al crearla (con `publish: false`, 400): no hay series en borrador.
- Límite (D-062): cuentan las quedadas sueltas abiertas más cada serie activa (aunque tenga sus ocurrencias canceladas a mano); las ocurrencias no cuentan por separado.
- Retirar por moderación una ocurrencia termina también su serie (si no, la tarea diaria volvería a publicar el mismo texto).
- Salir de una comunidad (por su cuenta o expulsada) la saca de sus series en ella; conserva sus plazas en las públicas ya creadas, como hasta ahora.
- «4 por delante» cuenta todas las ocurrencias futuras, también las canceladas sueltas (cancelar una no añade una quinta semana).
- Recordatorios: el interruptor ya existe (tipo `EVENT_REMINDER` de las preferencias de notificaciones, que quita la notificación y su push); no se añade `push_preferences.event_reminders`. T80b solo tiene que mostrarlo como «Recordatorios de quedadas».
- Una avisada vez por cosa: unirse a la serie avisa a la organizadora una vez; editar o cancelar la serie avisa a cada persona una vez (en la primera ocurrencia en la que está). Cada chat sí recibe su mensaje de sistema (no generan push).
- La tarea diaria solo genera si la organizadora podría crearla a mano: cuenta borrada o comunidad borrada → la serie termina y se cancelan las que quedan; fuera de la comunidad, su serie termina igual, y la firmada por la comunidad solo deja de generar (las ocurrencias quedan, como sus quedadas); suspendida o en el periodo de gracia de su baja, espera. Los miembros de la serie entran en cada nueva solo si podrían apuntarse a mano (cuenta activa, sin bloqueo, no expulsada, la ve).

## Cómo quedó T80b (interpretaciones, se confirman en la PR)
- Formulario: «Se repite: No · Cada semana · Cada dos semanas» en «Cuándo y dónde», solo al crear. Sin fecha de fin en la UI (la API la admite). Un borrador nunca es serie: al salir sin publicar se guarda como quedada suelta.
- Ficha: «Se repite cada martes» («cada dos sábados» si es quincenal) con «Apuntarme a todas»; apuntada a la serie, «Vas a todas» y «Salir de la serie». «Voy» en la barra sigue siendo «solo a esta». Nada si la serie terminó.
- La organizadora (o capitanas en firmadas) cancela la serie desde el menú ⋯ («Cancelar la serie», con confirmación). Editar la serie desde la UI queda pendiente (la API existe).
- Ajustes: el interruptor de `EVENT_REMINDER` se lee «Recordatorios de quedadas (24 h y 2 h antes)».
- Decisión de Yago (14-12): la plantilla copia los campos de T87a (foto del punto, qué llevar, parada, reagrupamiento) y la anfitriona. La foto solo se copia si sigue existiendo. La anfitriona de la serie se elige con `host` en el PATCH de la serie (organizadora o miembro de la serie); se pone en las futuras no editadas a mano donde va y en las nuevas una vez dentro; salir de la serie la quita. El export de datos no incluye su id interno.

## Cómo quedó T80c (interpretaciones, se confirman en la PR)
- «Esta semana no puedo» es salir de esa ocurrencia (`POST /api/events/{id}/leave`): libera la plaza y sigue en la serie. Solo en el recordatorio de 24 h de una ocurrencia y no para su organizadora (no puede salir); el de 2 h no lo lleva. El payload lleva `skipWeek: true`.
- Botón en la notificación (Chrome/Android/escritorio): el service worker no tiene la sesión, así que el botón abre `/events/{id}?week=skip` y la ficha la saca al cargar. Para que un enlace pegado con `?week=skip` no saque a nadie, la ficha pregunta al service worker si esa ruta la acaba de abrir el botón (lo recuerda en memoria, un solo uso, 2 min; el worker de push no usa caché, T26b); si no, solo se destaca el botón. Sin botones (Safari de iPhone) y desde la lista de avisos, el toque abre `?week=ask`: «Esta semana no puedo» destacado bajo «Se repite…».
- «Seguidas» = sus 3 últimas ocurrencias en las que estaba en «Voy» (las que dejó con «Esta semana no puedo» no cuentan ni cortan), todas sin «Sí, fui» (sin contestar o «No pude ir»). Cada una cuenta 2 días después de celebrarse (para que conteste «¿Fuiste?»). Solo cuentan las posteriores a apuntarse a la serie y a su último «Sí».
- La pregunta la hace la tarea diaria de series; una sola vez por pregunta, y solo si quedan ocurrencias por delante (si no, no hay plaza que liberar). La notificación `EVENT_SERIES_STILL_IN` abre la próxima ocurrencia, donde «¿Sigues en la serie?» (Sí / Salir) sustituye a «Salir de la serie». No tiene interruptor en Ajustes.
- Sin respuesta en 7 días: sale de la serie y de las ocurrencias por venir como si saliera ella, sin aviso a ella (no hay penalizaciones en la app que evitar).
- Revisión de Yago (15-12): se queda «Esta semana no puedo» en la ficha (con `?week=ask|skip`) y «Cancelar» de la barra no cambia. La barra con plaza es «Cancelar · Ya vas»: «Cancelar» a la izquierda y «Ya vas» a la derecha, con el tick simple (sin círculo) después del texto, igual en la tarjeta de la lista. El «● En curso» que sustituye al bloque «AHORA» es de T59c (PR #463), no de esta tarea. La ficha ya no dice «Van X de Y»: bastan los avatares y «Ver todas (N)».
- Valores en `application.properties`: `asaltamontes.events.series.still-in.occurrences=3`, `.settle=P2D`, `.answer-window=P7D`.

## Tests requeridos
- IT de generación (idempotente, cambio de hora de verano), apuntarse/salir, edición, cancelación y la regla de fantasmas. Componentes. `/ui-review`.

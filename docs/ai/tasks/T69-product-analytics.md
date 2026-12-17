# T69 — Medición propia, métricas en el panel y política de privacidad

- **Estado:** en curso (T69a, T69b y T69c hechas; pendiente T69c-2, cifras de coordinadoras)
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T57b (publicar), T62a (asistencia). T69b se puede hacer en paralelo a T69a
- **Rama sugerida:** `feat/T69a-product-events`, `docs/T69b-privacy-policy-analytics`, `feat/T69c-admin-metrics`
- **Tamaño:** L (3 PRs)
- **Brief:** §9 (métricas y eventos), V-6. Decisiones: D-052.9, .13, D-028, D-043

## Objetivo
Saber si el ciclo funciona (criterio de salida de la Fase 1) sin mandar datos a terceros.

## Alcance
### T69a — Backend: eventos de producto
- Tabla `product_events` (`id`, `name`, `user_id` nullable, `event_id`/`community_id` nullable, `props jsonb` pequeño y con lista blanca por evento, `created_at`), particionable por mes más adelante. Retención: 13 meses (propuesta; se confirma en la PR) y borrado con la cuenta.
- Se escriben desde el backend con eventos de dominio (D-001), sin bloquear la operación (asíncrono o en la misma transacción, lo que sea más simple y medible).
- Eventos de la Fase 1: `quedada_publicada` (organizadora usuaria/comunidad, tipo, opcionales rellenados), `quedada_vista` (origen), `asistencia_cambiada` (estado, origen), `enlace_quedada_compartido`, `enlace_quedada_abierto` (con o sin sesión), `registro_desde_enlace`, `comunidad_unida`, `reporte_creado`. El resto, con sus funcionalidades.
- El **origen** (Inicio, feed, mapa, notificación, enlace, comunidad, perfil) lo manda el frontend como parámetro en la petición que ya hace (ver, apuntarse); nada de un endpoint genérico de seguimiento que acepte cualquier cosa.
- Sin IP, sin user-agent, sin texto libre.
#### Cómo quedó T69a
- Paquete `analytics`: `ProductEventName` (nombres del brief y lista blanca de `props`: solo valores de listas cerradas o booleanos), evento de Spring `ProductEventRecorded` que publica cada dominio (D-001) y `ProductEventWriter`, que escribe tras el commit en su propio pool (`analyticsExecutor`). Un fallo de medición nunca llega a la usuaria.
- Origen: parámetro `origin` en `GET /api/events/{id}` (solo en la primera carga de la ficha) y en `join`/`maybe`/`leave`. El frontend lo lleva en el `state` del enlace (`EVENT_ORIGINS`). Sin origen o desconocido → `OTHER`. Compartir: `POST /api/events/{id}/shared?channel=NATIVE|COPY|WHATSAPP`.
- Contra el inflado: una vista o una apertura por persona (o por cliente, sin sesión; la IP solo en memoria) y quedada cada 30 min, tope de 20 por usuaria y minuto y de 2000 por hora y nombre para lo anónimo.
- `reporte_creado` sin `user_id` ni ids (un reporte es confidencial). `registro_desde_enlace` queda definido; lo escribe T60c.
- Retención 13 meses (`ProductEventRetentionService`, 03:45). Al purgar la cuenta, sus filas se anonimizan (`user_id = NULL`). Van en el export de datos (`productEvents`).

### T69b — Política de privacidad
- Actualizar el texto legal (`features/legal/legalDocuments.js`) con la medición propia, la zona aproximada (T59a) y el enlace público (T60). Lo valida Yago (textos de la asociación, BUG-93).
- «Usar mi ubicación» de Inicio (T59b) manda a Photon (Komoot) la posición **redondeada a 2 decimales (~1 km)** para saber la ciudad; a Asaltamontes solo llega la ciudad y su centro. Añadirlo a la línea de Photon de «Terceros».
#### Cómo quedó T69b
- El texto (medición propia, zona aproximada, enlace público y Photon) entró en main el 2026-12-10 sin subir la versión (D-074.7). Esta PR lo ajusta a lo que decidió Yago el 2026-12-17 (13 meses; al borrar la cuenta se anonimizan, `user_id = NULL`, no se borran; la IP de las aperturas sin sesión no se guarda) y sube `TERMS_VERSION` a `2026-12-17` en el front y el back.
### T69c — Métricas en el panel (absorbe T81, D-074.4)
- Pantalla «Métricas» en el panel con **todas** las de [`METRICAS.md`](../METRICAS.md), por ciudad (zona) y semana ISO, últimas 12 semanas, en números absolutos; caché de minutos como `AdminStatsDto`.
- La métrica principal y las de asistencia **solo con asistencias confirmadas** (D-063.4, T79). Mientras no exista T79, se muestra «Apuntadas (sin confirmar)» con ese nombre, **nunca** como métrica principal.
- **Puerta A** (D-074.5): racha de semanas con ≥ 3 asistentes confirmadas en la quedada semanal oficial de Vigo, contando desde que T79 está en producción.
- **Coordinadoras:** «Cifras de la comunidad» en la ficha de su comunidad oficial (asistentes únicas / semana, quedadas celebradas, organizadoras activas), sin nombres; 403 al resto. `security-reviewer`.
- **V-6:** marca manual «Duplica una quedada» en el ⋯ de una publicación (solo ADMIN) y su contador semanal (D-052.13).
- Depende de T69a y, para la asistencia, de T79a; las cifras de coordinadoras, de T76.
#### Cómo quedó T69c
- `GET /api/admin/metrics` (solo ADMIN, `AdminMetricsService`): semanas ISO en `Europe/Madrid`, las 12 últimas con la actual al final; caché de 5 min como `AdminStatsDto`. Solo recuentos: ningún nombre, id ni contenido.
- **Por ciudad** (zona de la comunidad o, sin ella, la ciudad de la quedada; como mucho 15, las de más actividad, y «Todas», que cuenta a cada persona una vez): asistentes únicas por semana (la principal) y por mes (los 3 últimos), quedadas celebradas (publicadas y terminadas: duración, fin o 3 h), activas (≥ 3 confirmadas) y organizadoras activas (quedada publicada y terminada en los 30 días hasta el final de la semana).
- **Globales** (una cuenta no tiene ciudad): por semana de alta, altas, activación a 7 días (`GOING` con `joined_at` ≤ alta + 7 d) y primera asistencia a 14 días; por semana de su primera asistencia en ella, repetición a 30 días.
- Asistencia = `attended = true` en una quedada no cancelada (D-063.4); «sin confirmar» y «no» no cuentan. Ya no hace falta «Apuntadas (sin confirmar)»: T79 está en main.
- **Puerta A:** semanas seguidas, hasta la última, con ≥ 3 confirmadas en una quedada firmada por una comunidad verificada de la zona `vigo`. La semana en curso suma si ya se cumple y no rompe la racha. Como no hay asistencias confirmadas antes de T79, la racha cuenta sola desde que está en producción.
- **V-6:** columna `posts.duplicates_event_at` (V69, solo el momento; quién la puso va al registro de administración). `PUT`/`DELETE /api/admin/posts/{id}/duplicates-event`, idempotentes. `PostDto.duplicatesEvent` solo llega a una ADMIN (null al resto) y el ⋯ de la publicación muestra «Duplica una quedada» / «Quitar «Duplica una quedada»». Se cuenta por la semana en que se publicó el post.
- Pantalla `/admin/metrics` («Métricas»: pestaña de la cuenta de administración y fila en Ajustes → Moderación): tablas de números, sin gráficas; chips de ciudad.
- Sin datos personales nuevos: no cambia la política de privacidad.

### T69c-2 — Cifras de la comunidad para coordinadoras (pendiente)
- Lo de «Coordinadoras» de arriba. T76 ya está en main: se puede hacer. Reutiliza las consultas por ciudad de `AdminMetricsService` filtrando por `community_id`.

## Criterios de aceptación
- [ ] Los eventos de la Fase 1 se registran con su origen y sin datos de más.
- [ ] El panel muestra las métricas del criterio de salida de la Fase 1 y la de V-6.
- [ ] La política de privacidad explica la medición y Yago la ha validado.
- [ ] Borrar la cuenta borra o anonimiza sus eventos.

## Tests requeridos
- Integración: cada evento se escribe con sus `props` permitidos; lista blanca; borrado con la cuenta; consultas del panel con datos de varias semanas.

## Notas y riesgos
- Datos personales: `security-reviewer` en T69a y T69c.
- **Cómo quedó T69c-2 (cifras de la comunidad):** `GET /api/communities/{slug}/figures` (`CommunityFiguresService`): las 12 últimas semanas ISO con las mismas definiciones que el panel (asistentes únicas confirmadas, quedadas celebradas, organizadoras activas a 30 días) sobre las quedadas de la comunidad. Solo recuentos. Solo la propietaria o una moderadora (no expulsada) de una comunidad verificada; 403 a quien la ve sin serlo o si no está verificada, 404 a quien no la ve o está expulsada (D-078). Sin caché (tres consultas sobre el índice `events (community_id, starts_at)`). En la app, fila «Cifras de la comunidad» en los ajustes de una verificada (grupo «Información»; no en su ficha, Yago en PR 510) → `/communities/{slug}/settings/figures`, una tabla por semana, la más reciente primero.

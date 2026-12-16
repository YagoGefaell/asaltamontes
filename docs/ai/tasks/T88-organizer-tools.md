# T88 — Herramientas para organizadoras: quién repite y reconocimiento

- **Estado:** en curso (T88a en PR; T88b y T88c pendientes)
- **Fase:** B · **Área:** organizadoras · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P4 (y base de P9) · **Decisión:** T2 (reconocimiento no económico)
- **Depende de:** T79; «Duplicar» y «Repetir la última» ya están en T64b
- **Rama sugerida:** `feat/T88-organizer-tools`
- **Tamaño:** M (`security-reviewer`: historial de asistencia por persona)

## Alcance
- **Mensaje rápido:** desde la ficha, «Avisar a las apuntadas» con plantillas (cambio de lugar, lluvia, retraso) que publica en el chat de la quedada y envía push a las apuntadas aunque lo tengan silenciado (una vez; no es un mensaje de chat normal). Límite por quedada en la configuración.
- **Quién repite:** para la organizadora de una serie o las capitanas de una comunidad, lista de asistentes de las últimas 8 semanas con «N de las últimas 8» y «hace 3 semanas que no viene». Solo esa organizadora o capitanas, nunca otras usuarias.
- **Reconocimiento:** en el perfil, «Ha organizado N quedadas» (celebradas con ≥ 1 asistente confirmada). Sin pagos ni rankings.

## Sub-PRs
Tres piezas independientes, una PR cada una:
- **T88a — «Avisar a las apuntadas»** (backend + front). `POST /api/events/{id}/notices` con `template` (PLACE, RAIN, DELAY) y `note` opcional (≤ 200). Quien puede editar la quedada (organizadora; capitanas en las firmadas) y solo publicada, sin cancelar ni terminada. Mensaje de sistema `EVENT_NOTICE` en el chat y notificación `EVENT_NOTICE` con push a las GOING (las notificaciones no miran el silencio del chat). Límite `asaltamontes.events.notices-per-event` (3), contado en el chat: sin migración. Front: «Avisar a las apuntadas» en el ⋯ de la ficha → hoja con las tres plantillas y «Detalle (opcional)»; al enviar, abre el chat si va.
  - Opciones recomendadas aplicadas, pendientes del OK de Yago: límite 3; solo GOING (ni «Puede que sí» ni lista de espera, como el chat); detalle libre opcional; sin interruptor en ajustes; también las capitanas.
- **T88b — Quién repite** (pendiente). Lista de asistentes de las últimas 8 semanas («N de las últimas 8», «hace 3 semanas que no viene») para la organizadora de la serie o las capitanas; 403 al resto. `security-reviewer` (asistencia por persona).
- **T88c — «Ha organizado N quedadas»** (pendiente). Contador en el perfil: celebradas con ≥ 1 asistente confirmada.

## Criterios de aceptación
- [ ] El mensaje rápido llega como push a todas las apuntadas y queda en el chat.
- [ ] La vista de quién repite solo la ve quien organiza esa serie o comunidad (403 al resto).
- [ ] El contador del perfil cuenta solo quedadas celebradas con asistentes confirmadas.

## Tests requeridos
- IT de permisos y cálculos; componentes. `/ui-review`.

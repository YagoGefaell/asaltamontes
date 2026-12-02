# T88 — Herramientas para organizadoras: quién repite y reconocimiento

- **Estado:** pendiente
- **Fase:** B · **Área:** organizadoras · **Prioridad:** alta · **Tipo:** feature
- **Propuesta:** P4 (y base de P9) · **Decisión:** T2 (reconocimiento no económico)
- **Depende de:** T79; «Duplicar» y «Repetir la última» ya están en T64b
- **Rama sugerida:** `feat/T88-organizer-tools`
- **Tamaño:** M (`security-reviewer`: historial de asistencia por persona)

## Alcance
- **Mensaje rápido:** desde la ficha, «Avisar a las apuntadas» con plantillas (cambio de lugar, lluvia, retraso) que publica en el chat de la quedada y envía push a las apuntadas aunque lo tengan silenciado (una vez; no es un mensaje de chat normal). Límite por quedada en la configuración.
- **Quién repite:** para la organizadora de una serie o las capitanas de una comunidad, lista de asistentes de las últimas 8 semanas con «N de las últimas 8» y «hace 3 semanas que no viene». Solo esa organizadora o capitanas, nunca otras usuarias.
- **Reconocimiento:** en el perfil, «Ha organizado N quedadas» (celebradas con ≥ 1 asistente confirmada). Sin pagos ni rankings.

## Criterios de aceptación
- [ ] El mensaje rápido llega como push a todas las apuntadas y queda en el chat.
- [ ] La vista de quién repite solo la ve quien organiza esa serie o comunidad (403 al resto).
- [ ] El contador del perfil cuenta solo quedadas celebradas con asistentes confirmadas.

## Tests requeridos
- IT de permisos y cálculos; componentes. `/ui-review`.

# T80 — Quedadas recurrentes (series)

- **Estado:** pendiente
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
- [ ] Una serie semanal tiene siempre 4 ocurrencias futuras; la quincenal, cada 14 días.
- [ ] Apuntada a la serie, recibe los recordatorios de cada ocurrencia sin hacer nada.
- [ ] Cambiar o cancelar una ocurrencia no toca las demás.
- [ ] «Esta semana no puedo» libera su plaza solo esa semana.
- [ ] Tras 3 sin confirmar y sin respuesta, sale de las futuras.

## Tests requeridos
- IT de generación (idempotente, cambio de hora de verano), apuntarse/salir, edición, cancelación y la regla de fantasmas. Componentes. `/ui-review`.

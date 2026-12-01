# T62 — Ficha de quedada y apuntarse: «Voy», «Puede que sí» y confirmación en el botón

- **Estado:** hecho (T62a: `MAYBE`, `POST /api/events/{id}/maybe`, `maybeCount`, V49; T62b: la ficha)
- **Fase:** Q1 — La quedada en el centro
- **Depende de:** T58a (maqueta validada), T58b (T61 ya no hace falta: punto exacto, D-056)
- **Rama sugerida:** `feat/T62a-maybe-attendance`, `feat/T62b-event-detail`
- **Tamaño:** M–L (2 PRs)
- **Brief:** A-1 a A-5, A-8, UX-5, UX-12, UX-18. Decisiones: D-038, D-052 (interpretaciones)

## Objetivo
Que una principiante sepa si encaja y se apunte con un toque.

## Contexto
`pages/events/EventDetail.jsx`, `features/events/components/AttendButton.jsx`, `EventActions`, `AddToCalendarButton`, `ShareEventButton`, `EventChatButton`. Asistencia `GOING/WAITLIST/CANCELLED` con lista de espera (D-038).

## Alcance
### T62a — Backend: «Puede que sí»
- `AttendeeStatus.MAYBE`: no ocupa plaza, no entra en el chat, no recibe recordatorios de 2 h (sí el de 24 h, para que decida). Cuenta aparte («3 puede que sí»), con las mismas reglas de visibilidad de nombres que las asistentes.
- Pasar de `MAYBE` a `GOING` sigue las reglas de plazas y lista de espera.
### T62b — Frontend: la ficha
- Cabecera (A-1): tipo, fecha con día de la semana y año si no es el actual, hora, distancia, nivel, ritmo, terreno, plazas libres y «Nadie se queda atrás».
- «Quedada de Asaltamontes Vigo ✓» / «Quedada de Lucía» (A-2). Punto exacto para quien puede verla (D-056).
- Botonera abajo, al alcance del pulgar (UX-18): «Voy» principal y «Puede que sí» secundario; llena: «Lista de espera»; apuntada: «Ya vas · Cancelar» (A-4).
- Al pulsar «Voy», el botón se transforma con una animación breve: «¡Te esperamos el domingo!» (UX-12). Sin pop-ups. Con `prefers-reduced-motion`, sin animación.
- Al apuntarse, el chat de la quedada aparece ya disponible (A-5, ya existe).
- ⋯ con «Añadir al calendario», «Compartir enlace» y «Denunciar» (A-8, S-1).

#### Cómo quedó T62b
- Maqueta `design/q1/09-ficha.html`: bloque de fecha, «Este domingo 9:00», fecha completa, tipo y duración; «Quedada de …»; datos en rejilla (distancia con desnivel, nivel, terreno, ritmo); «Nadie se queda atrás»; «Dónde» con el punto exacto (D-056); «Van N de M» y «N puede que sí»; «Sobre la quedada»; acciones (chat al ir, calendario, compartir, cómo llegar).
- `EventActionBar` fija sobre la barra inferior: «Puede que sí» + «Voy» / «Lista de espera»; «Ya vas · Cancelar»; «En espera · N.ª · Salir»; «Puede que sí» marcado se quita con otro toque. Nada para la organizadora, borradores, canceladas, terminadas o empezadas si no estás dentro.
- «Voy» se convierte en «¡Te esperamos el domingo!» durante 2,6 s si consigue plaza (en lista de espera no); el rebote se quita con reducir movimiento.
- Calendario y compartir siguen en la fila de acciones de la ficha (como en la maqueta) y no se duplican en el ⋯, que mantiene Editar, Denunciar y Cancelar. `AttendButton` desaparece.

## Criterios de aceptación
- [ ] A-1 a A-5 y A-8 se cumplen en la ficha, en claro y oscuro, a 360 y 390 px.
- [ ] «Puede que sí» no ocupa plaza ni da acceso al chat.
- [ ] Sin pop-ups; la confirmación vive en el botón y respeta reducir movimiento.

## Tests requeridos
- Integración: `MAYBE` con plazas llenas, paso a `GOING`, recordatorios.
- Frontend: estados del botón; animación desactivada con reducir movimiento. `/ui-review`.

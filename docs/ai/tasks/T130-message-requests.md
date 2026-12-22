# T130 — Solicitudes de mensaje: las desconocidas no entran directas a la bandeja

- **Estado:** hecho (T130a y T130b)
- **Fase:** 6 — arreglos aprobados
- **Depende de:** —
- **Rama sugerida:** `feat/T130a-message-requests-backend`, `feat/T130b-message-requests-front`
- **Cierra bugs:** —
- **Tamaño:** L (dos PRs: T130a backend, T130b frontend)

## Objetivo
Brief M-3 y guía de producto («bandeja de solicitudes para mensajes de desconocidas»), aprobado por Yago el 2026-12-22 (D-083, sustituye a D-018). Hoy, con «Todas» (el valor por defecto), cualquiera abre un chat privado que entra directo en la bandeja, con aviso por cada mensaje. La seguridad solo se apoya en bloquear y denunciar. Con T130, un chat de una desconocida llega como solicitud: ella lo lee sin que la otra lo sepa y decide si lo acepta, lo elimina, la bloquea o la denuncia.

## Reglas (D-083)
1. **Conocida** = ella sigue a quien escribe, **o** comparten una comunidad (ambas miembros, sin baneo), **o** comparten una quedada (ambas apuntadas, incluida la lista de espera, en una quedada no cancelada que no terminó hace más de 30 días). Un chat de una conocida entra directo, como hoy.
2. Con `dm_policy = EVERYONE`, un chat **nuevo** de una desconocida se crea como **solicitud** para ella. Las otras políticas (`FOLLOWING`, `MUTUALS`, `NOBODY`) no cambian: con ellas, una desconocida ya no puede escribir.
3. **Quien envía la solicitud puede mandar un solo mensaje** hasta que la acepten. El segundo da 403 con un mensaje neutro («Podrás escribir más cuando acepte tu mensaje.»). En su lado, el chat se ve normal, con ese aviso bajo el campo de texto.
4. **Mientras es solicitud**, ella:
   - la ve en «Solicitudes», no en la bandeja, y no suma a los no leídos de Mensajes ni al contador de la barra;
   - puede leerla **sin confirmación de lectura** (no se envía `ChatReadEvent` ni cambia lo que ve la otra);
   - los enlaces se muestran como texto, sin vista previa ni enlace clicable (los mensajes privados hoy solo llevan texto; si algún día llevan fotos, irán tapadas hasta aceptar).
5. **Aceptar:** pasa a la bandeja normal; desde ahí, chat normal para las dos. Responder desde la solicitud también la acepta.
6. **Eliminar:** desaparece para ella sin avisar a la otra, que sigue viendo su mensaje enviado. Durante **30 días** esa persona no puede abrirle otro chat: 403 neutro, el mismo que con un bloqueo o una política cerrada, para que no sepa por qué.
7. **Bloquear** y **Denunciar** desde la solicitud: lo que ya existe (bloquear la elimina también).
8. **Avisos:** **un** aviso por solicitud nueva («X quiere hablarte», notificación + push), no por mensaje. Con la regla 3 solo hay uno, pero el aviso no debe depender de eso.
9. Si mientras está pendiente pasan a ser conocidas (ella la sigue, entran en la misma comunidad o quedada), la solicitud **no** se acepta sola: decide ella.
10. Los chats que ya existen antes de T130 no cambian (se tratan como aceptados).

## Contexto
- `BlockService.requireCanStartPrivateChat` aplica `dm_policy` (D-018) con un 403 neutro.
- `MessageService.createOrGetPrivateConversation` crea el chat privado y `processIncomingMessage` envía. `MessageSentEvent` dispara notificación y push.
- `ConversationParticipant` guarda `unreadCount` y `mutedUntil` por participante. Ahí puede ir el estado de la solicitud de la receptora.
- Confirmaciones de lectura: `markConversationAsRead` y `ChatReadEventDto`.
- Bandeja: `getUserConversations` (cursor opaco, D-021). Front: `frontend/src/pages/messages/Messages.jsx` y el chat.
- Denunciar mensajes: T23/#458.

## Alcance
### T130a — Backend
- Migración Flyway (`/new-migration`): estado de la receptora en el chat privado (p. ej. `conversation_participant.request_state` `NULL | PENDING`) y registro de solicitudes eliminadas (quién, de quién, cuándo) para la regla 6. Los chats existentes quedan sin solicitud (regla 10).
- `requireCanStartPrivateChat` (o un método nuevo al lado, sin cambiar la autenticación ni el modelo de bloqueos, D-012) decide entre **directo**, **solicitud** y **prohibido** (incluida la regla 6).
- Envío: con la solicitud pendiente, la emisora solo puede mandar un mensaje (regla 3). No se incrementa `unreadCount` de la receptora en la bandeja (sí un contador propio de solicitudes).
- Endpoints (bajo `/api/conversations`, solo `public_id`):
  - `GET /requests` paginado con cursor opaco;
  - `GET /requests/count`;
  - `POST /{id}/request/accept`;
  - `DELETE /{id}/request` (eliminar).
  - Bloquear y denunciar, con los endpoints existentes.
- Historial de una solicitud: sin marcar como leído (regla 4). El detalle indica que es una solicitud para que el front no active los enlaces.
- La bandeja (`getUserConversations`) excluye las solicitudes pendientes de la receptora. La emisora ve su chat normal y un campo `awaitingAcceptance` en el resumen o el detalle.
- Notificación `MESSAGE_REQUEST` (una por solicitud) en vez de la de mensaje. Sin push por mensaje mientras está pendiente.
- WebSocket: los mensajes de una solicitud llegan a la receptora por el canal de solicitudes, no por el de la bandeja (o con una marca que el front respete). Aceptar avisa a la emisora (desaparece el aviso de la regla 3).
- Pasar `security-reviewer` (permisos y datos personales).
#### Cómo quedó T130a (PR de T130a)
- **Estado en `conversation_participants`** (V71): `request_state` (`PENDING` | `DELETED`), `request_at` y `request_message_sent` (la emisora ya gastó su mensaje; es una marca y no un recuento para que borrar su mensaje no se lo devuelva, hallazgo del security-reviewer). No hace falta una tabla aparte para la regla 6: el chat privado entre las dos es único, así que «eliminada» es un estado de la participación de la receptora y el veto se mide desde `request_at`.
- **Eliminar es invisible para la emisora:** sigue viendo su chat «esperando» (`awaitingAcceptance`) y, si escribe, el mismo 403 que mientras está pendiente («Podrás escribir más cuando acepte tu mensaje.»). `POST /private` le devuelve el mismo chat con 200. Así no distingue «pendiente», «eliminada» ni el paso del tiempo. Pasados los 30 días, al escribir o abrir el chat empieza una solicitud nueva (o un chat normal si ya se conocen), con su aviso; si un bloqueo o la política lo impiden, sigue igual sin decir nada.
- **Regla 1** en `MessageRequestService.knows` (una consulta al abrir el chat). Las quedadas cuentan si no están canceladas ni en borrador y terminaron hace 30 días o menos (inicio + `duration_min`, o `ends_at`, o 3 h, como el resto del código).
- **Contadores:** una solicitud no suma `unread_count` ni entra en `unreadChats` ni en el badge del icono; `GET /requests/count` es aparte. Sin push por mensaje (`PushDeviceRepository.findEligibleByConversation`); el aviso es la notificación `MESSAGE_REQUEST` (con su push, título «X», cuerpo «quiere hablarte»).
- **Leer** no cambia nada para la emisora (ya era así: `chat.read` solo pone a cero el contador propio). `GET /messages` y `GET/POST /private` llevan `request` y `awaitingAcceptance`.
- **Bloquear** desde la solicitud la pasa a `DELETED` (listener de `UserBlocked`, sin tocar `BlockService`). Si es la emisora quien bloquea, la solicitud sigue en la lista de la receptora, como un chat normal con bloqueo (D-022.2: no se le avisa).
- **WebSocket:** los mensajes de una solicitud pendiente van a `/user/queue/message-requests` (nada si está eliminada); aceptar envía `{conversationId}` a `/user/queue/request-accepted` a las dos.
- **Para T130b:** texto de la notificación `MESSAGE_REQUEST` en el front («X quiere hablarte», abre `/messages?conversation=<id>`); suscribirse a las dos colas nuevas; `request` en el detalle para el modo solicitud.

### T130b — Frontend
- Mensajes: fila «Solicitudes (n)» arriba de la lista, solo si hay alguna. Lista de solicitudes con el mismo diseño de fila que la bandeja.
- Chat en modo solicitud: barra inferior con «Aceptar», «Eliminar», «Bloquear» y «Denunciar» en lugar del campo de texto (o el campo de texto con «Aceptar» encima: lo que mejor encaje con DESIGN.md §4 de Mensajes; se valida con `/ui-review`). Enlaces como texto, no clicables.
- Lado de la emisora: tras su primer mensaje, una línea bajo el campo: «Podrás escribir más cuando acepte tu mensaje.» Al aceptar desaparece sola.
- Notificación «X quiere hablarte» que abre la solicitud.
- Ajustes: el texto de la opción «Todas» de mensajes pasa a «Todas (las desconocidas, como solicitud)», o el texto más corto que valga (preferencia de Yago por textos de una línea).
- Textos de una línea; nada que explique lo que se aprende usándolo.
#### Cómo quedó T130b (PR de T130b)
- **Bandeja:** fila «Solicitudes» arriba, solo con alguna, con el número en gris (no es «no leído» y no suma al punto de Mensajes). Abre la lista con las mismas filas que la bandeja.
- **Chat de una solicitud:** en lugar del campo, «Eliminar» (con confirmación, es irreversible) y «Aceptar»; «Denunciar» y «Bloquear» en el ⋯ de esa barra (DESIGN: denunciar siempre en un menú). Los mensajes ya se pintaban como texto, así que los enlaces no son clicables en ningún chat. Leerla no manda `chat.read` ni `POST /read` (el proveedor lo bloquea para cualquier chat marcado como solicitud).
- **Emisora:** con `awaitingAcceptance` y su mensaje ya enviado, «Podrás escribir más cuando acepte tu mensaje.» bajo el campo y el botón de enviar apagado; desaparece con `/user/queue/request-accepted`.
- **Notificación** «X quiere hablarte» → `/messages?conversation=<id>`, que busca también entre las solicitudes cargadas (la primera página se carga al entrar, con el número).
- **Ajustes:** «Cualquier usuaria (las desconocidas, como solicitud)».

### Infra / BD
- La migración de T130a. Nada más.

## Fuera de alcance
- **Grupos:** añadir a una desconocida a un grupo sigue con `dm_policy` como hoy (T13). Si Yago quiere que también llegue como solicitud, será otra tarea.
- Chats de quedada y de comunidad: no cambian.
- Filtros automáticos de contenido ofensivo en solicitudes.
- Cambiar el valor por defecto de `dm_policy`: sigue siendo `EVERYONE`, que ahora significa «todas, las desconocidas a solicitudes».

## Criterios de aceptación
- [ ] Una desconocida escribe a una usuaria con «Todas»: el chat aparece en sus Solicitudes, no en la bandeja; un aviso «X quiere hablarte»; sin push por mensaje.
- [ ] Una conocida (la sigue, comparten comunidad o quedada) entra directa en la bandeja.
- [ ] La emisora no puede mandar un segundo mensaje hasta que se acepte; ve el aviso bajo el campo.
- [ ] Leer una solicitud no envía confirmación de lectura.
- [ ] Los enlaces de una solicitud no son clicables hasta aceptar.
- [ ] Aceptar (o responder) la pasa a la bandeja y desbloquea a la emisora.
- [ ] Eliminar la quita sin aviso; esa persona no puede abrirle otro chat en 30 días y recibe el mismo 403 neutro que con un bloqueo.
- [ ] Bloquear y denunciar desde la solicitud funcionan como desde un chat.
- [ ] Los chats anteriores a T130 no cambian.
- [ ] Ningún identificador interno sale en la API ni en el WebSocket (D-021).

## Tests requeridos
- T130a: IT de inicio de chat privado con cada caso de la regla 1 (sigue / comunidad / quedada / quedada antigua / desconocida) y cada `dm_policy`; IT del límite de un mensaje; IT de aceptar, eliminar y el veto de 30 días (403 indistinguible del de bloqueo); IT de la bandeja sin solicitudes y de `/requests` paginado; IT de que el historial de una solicitud no marca leído; IT de una sola notificación `MESSAGE_REQUEST`; test del canal WebSocket.
- T130b: tests de Mensajes (fila «Solicitudes» con y sin solicitudes), del chat en modo solicitud (acciones, enlace sin activar) y del aviso en el lado de la emisora; `/ui-review /messages` en claro y oscuro.

## Notas y riesgos
- El 403 neutro es importante: la emisora no debe poder saber si la eliminaron, la bloquearon o la usuaria cerró los mensajes.
- Contadores: el número de solicitudes no debe sumarse al punto de no leídos de la barra; si se quiere un indicador, que sea aparte y discreto (o ninguno: lo decide `/ui-review` con DESIGN.md).
- Rendimiento: la comprobación «comparten comunidad o quedada» se hace al abrir el chat, no en cada mensaje; con índices sobre las tablas de miembros y asistentes basta.

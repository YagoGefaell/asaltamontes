# T55 — Revisión de cuándo y dónde avisamos (campana, push y globo del icono)

- **Estado:** T55a, T55d, T55c y T55b hechos (T55b en `feat/T55b-in-app-banner`); respuestas de Yago en D-048, D-049 y D-050 (2026-11-20). Sigue T55e
- **Fase:** novena ronda (Yago revisando la app, 2026-11-19)
- **Depende de:** T49 y T49c (hechas), D-046
- **Rama sugerida:** `docs/T55a-notifications-audit` y después `fix/T55b-…`
- **Cierra bugs:** los que salgan del informe
- **Tamaño:** M (informe S + arreglos por partes)

## Objetivo
Yago quiere revisar de punta a punta tres cosas:
- cuándo se genera un aviso dentro de la app (campana y globos de Inicio);
- cuándo llega fuera (push al móvil) y en qué condiciones no debe llegar;
- si el **globo del icono** en la pantalla de inicio del móvil refleja de verdad lo que tiene pendiente.

Ante la duda, la referencia es **cómo lo hacen WhatsApp e Instagram**.

## Contexto
- Tipos: `notification/domain/NotificationType.java`, que aún no tiene «me gusta» (pregunta abierta de T50).
- Generación: `NotificationListener`; agrupación, T40; ocultación al leer (`NotificationRepository.VISIBLE`, BUG-88, bloqueos).
- Push: `PushDispatcher`, `PushContentFactory` (vista previa global, T42e), presencia y visibilidad (D-046, BUG-143). Service worker: `frontend/public/push-sw.js`.
- Globo del icono: `frontend/src/features/push/useAppBadge.js` (notificaciones no vistas más chats con no leídos) y el `setAppBadge` del service worker al llegar un push con la app cerrada.

## T55a — Informe (PR `docs/`)
Una tabla con una fila por evento: mensaje directo, mensaje de grupo, de comunidad y de quedada, chat silenciado, cada `NotificationType` y los «me gusta». Columnas:

| Evento | ¿Campana? | ¿Push con la app cerrada? | ¿Push con la app abierta en otra pantalla? | ¿Push con ese chat abierto? | ¿Suma al globo del icono? | ¿Agrupa o sustituye avisos anteriores (`tag`)? | WhatsApp / Instagram | Hoy en Asaltamontes | Propuesta |
|---|---|---|---|---|---|---|---|---|---|

Comportamiento de referencia que hay que contrastar (comprobar cada punto en la doc o en la app real antes de darlo por bueno):
- **WhatsApp**:
  - push de cada mensaje salvo si el chat está silenciado;
  - con la app abierta en otro chat, aviso dentro de la app (banner o sonido), no notificación del sistema;
  - los mensajes de un mismo chat se agrupan;
  - el globo cuenta los **chats** con no leídos (los silenciados no suman, configurable);
  - al leer en otro dispositivo, el aviso desaparece y el globo baja.
- **Instagram**:
  - push de mensajes y de actividad (me gusta, comentarios, seguidoras, menciones), con ajustes por tipo y ritmo («me gusta» agrupados: «A X y 5 más…»);
  - sin push de lo que ya está viendo;
  - el globo suma mensajes no leídos y actividad.
- Comprobar también:
  - qué pasa al leer en otro dispositivo: ¿se limpia el globo del móvil? Hoy solo se recalcula al abrir la app; ¿hace falta un push silencioso o un recalculado al recibir el siguiente push?
  - que el globo se borra al cerrar sesión;
  - iOS: solo con la PWA instalada y permiso de notificaciones.

Salida: la tabla con «hoy» y «propuesta» (y BUG-xxx para lo que esté roto), preguntas concretas para Yago y el reparto en sub-PRs T55b, T55c…

## Criterios de aceptación (T55a)
- [ ] Tabla completa, rellenada leyendo el código y no de memoria, con referencias `archivo:línea`.
- [ ] Cada diferencia con la referencia es una propuesta, un bug o una pregunta para Yago.
- [ ] Prueba en el stack `-dev` de las combinaciones que se puedan simular (presencia visible u oculta, chat abierto); lo que solo se pueda probar en iPhone queda en una lista de pasos para Yago.

## Notas
- No contradecir D-046 sin motivo nuevo; si el informe lo encuentra, se propone como cambio de decisión.
- La pregunta de T50 («¿notificación de "me gusta"?») entra aquí.

## T55a — Informe (2026-11-19, leyendo `main` en d778e0ad)

### Cómo funciona hoy
- **Campana:** `NotificationListener` crea la notificación y la manda por WebSocket (`/queue/notifications`). Antes respeta los interruptores de cada tipo (T18, `notification_preferences`), los bloqueos y las cuentas que se van (BUG-88). Luego publica `NotificationsDelivered` para el push.
- **Push de notificaciones** (`PushDispatcher.dispatchNotifications`): no se manda si la usuaria tiene **alguna sesión visible** en cualquier pantalla (`AppPresence.isVisible`, D-046.2). La vista previa la decide el interruptor global (T42e). El `tag` es `n:<TIPO>:<objetivo>`, así que la nueva sustituye a la anterior del mismo objetivo.
- **Push de chat** (`dispatchChatMessage`): no le llega a la autora, a quien tiene un bloqueo, a cuentas que se van o están suspendidas, a quien tiene **ese chat** abierto y visible (D-046.3), ni a quien ha apagado «Mensajes de chat» (T42d). En los chats de comunidad, como mucho un aviso cada 5 min por chat (`PushThrottle`). `tag = chat:<conversación>`: un aviso por chat que se sustituye y vuelve a sonar (`renotify`).
- **Globo del icono:** `PendingCounter` cuenta las notificaciones no leídas (grupos, T40c) más los **chats** con no leídos, y viaja en cada push (`badge`, `push-sw.js`). Con la app abierta lo mantiene `useAppBadge` con la misma suma.

### Tabla

| Evento | Campana | Push, app cerrada | Push, app abierta en otra pantalla | Push, viéndolo | Globo | Agrupa (`tag`) | WhatsApp / Instagram | Propuesta |
|---|---|---|---|---|---|---|---|---|
| Mensaje directo | no (va a su chat) | sí | **sí, aviso del sistema** | no | +1 chat | por chat | WA: banner dentro de la app y sonido; IG: banner dentro de la app | T55b: banner dentro de la app en vez de aviso del sistema |
| Mensaje de grupo | no | sí | sí | no | +1 chat | por chat | igual, con «Nombre @ Grupo» | igual que el directo |
| Chat de comunidad o de quedada | no | sí, como mucho 1 cada 5 min | sí, igual | no | +1 chat | por chat | grupos grandes: WA avisa de cada uno salvo silenciados | correcto; falta poder **silenciar un chat** (T55c) |
| Chat silenciado | — | **no existe** | — | — | — | — | WA/IG: sin aviso; WA: no suma al globo (configurable) | T55c: silenciar un chat (8 h / 1 semana / siempre) |
| Seguidora nueva, solicitud, aprobada | sí | sí | no (ya la ve en la campana) | no | +1 | por persona | IG: push de cada una, agrupadas | correcto |
| Comentario en publicación | sí | sí | no | no | +1 (agrupa por publicación) | por publicación | IG: push, «X y 3 más han comentado» | correcto |
| Me gusta (publicación o comentario) | **no** | no | no | — | — | — | IG: push agrupado («A X y 5 más les gusta…») con su interruptor | pregunta 1 (era la pregunta de T50) |
| Quedada: alguien se apunta | sí (organizadora) | sí | no | no | +1 | por quedada | — | correcto |
| Quedada cambiada o cancelada, sales de la lista de espera, recordatorio | sí | sí | no | no | +1 | por quedada y tipo | — | correcto |
| Te añaden a un grupo | sí | sí | no | no | +1 | por grupo | WA: aparece el chat, sin aviso aparte | correcto |
| Solicitud para unirse a comunidad, aprobada o rechazada | sí | sí | no | no | +1 | por comunidad | — | correcto |

### Lo que falla o falta
1. **Leído en otro dispositivo (T55d).** Si lee el chat en el portátil, en el móvil el aviso **sigue en la bandeja** y el globo no baja hasta que abre la app o llega otro push. Abrir el chat en el mismo móvil tampoco cierra sus avisos: solo se cierran todos al cerrar sesión (`webPush.js` `closeShownNotifications`). WhatsApp los quita.
   - **Propuesta:** al abrir un chat o leer las notificaciones, la página cierra los avisos de ese `tag` (`registration.getNotifications({ tag })`) y recalcula el globo.
   - No hay push silencioso en iOS (Safari exige mostrar algo en cada push), así que el caso «leído en otro dispositivo con la app cerrada» se queda como está; lo mismo pasa en las PWA de WhatsApp Web.
2. **Con la app abierta en otra pantalla, un mensaje sale como aviso del sistema (T55b).** Es lo que decidió D-046.3. WhatsApp e Instagram muestran un banner propio dentro de la app.
   - **Propuesta:** no mandar push si hay una sesión visible (como con las notificaciones), y que la app muestre un banner arriba («Nombre: texto», se toca para abrir el chat, se va solo a los 4 s). El mensaje ya llega por WebSocket (`useGlobalMessageListener`).
   - **Riesgo:** si la sesión «visible» no lo es de verdad, se pierde el aviso. Los latidos de 10 s de D-046.1 lo acotan.
3. **No se puede silenciar un chat (T55c).** Los grupos y los chats de comunidad no tienen otra salida que apagar todos los mensajes de chat. Necesita columna `muted_until` en `conversation_participants` (migración), un filtro en `findEligibleByConversation` y no sumar al globo.
4. **El globo cuenta chats, no mensajes,** igual que WhatsApp. Correcto; se deja.
5. **Pruebas solo en iPhone (Yago):**
   - globo con la PWA cerrada tras un push;
   - que el globo se borra al cerrar sesión;
   - que un aviso de chat sustituye al anterior del mismo chat y vuelve a sonar.

### Preguntas para Yago
1. ¿Notificación (campana y push) de «me gusta» en publicaciones y comentarios, agrupada al estilo Instagram y con su interruptor en Ajustes?
2. T55b: con la app abierta en otra pantalla, ¿banner dentro de la app en vez de aviso del sistema? Cambia D-046.3.
3. T55c: ¿silenciar chats? ¿Con qué opciones (8 h, 1 semana, siempre)? ¿Los silenciados suman al globo?

### Reparto propuesto
- **T55d** (S, sin preguntas): cerrar los avisos de un chat o de la campana al leerlos en el móvil, y recalcular el globo.
- **T55b** (S/M): banner dentro de la app. Depende de la pregunta 2.
- **T55c** (M): silenciar chats, con migración. Depende de la pregunta 3.
- **T55e** (M): «me gusta» como notificación. Depende de la pregunta 1.

## Respuestas (2026-11-20) y sub-PRs
1. «Me gusta» como notificación: **sí** (D-050). → T55e.
2. Banner dentro de la app con una sesión visible y sin push a ningún dispositivo: **sí** (D-048, sustituye a D-046.3). → T55b.
3. Silenciar chats: **sí** (D-049). Sin push ni banner, no leídos en gris y fuera del contador y del globo. Al revisar #388, Yago lo dejó en sí o no, sin plazos, desde la info del grupo o desde los tres puntos del perfil. → T55c.

### T55d — Cerrar los avisos ya leídos (S, frontend)
- Al abrir un chat, `registration.getNotifications({ tag: 'chat:<id>' })` y cerrar los avisos que haya. Al entrar en Notificaciones (o al marcarlas como vistas), cerrar los de `tag` `n:*`.
- Recalcular el globo en ese momento (`useAppBadge` ya lo hace al cambiar los contadores; comprobar que baja sin recargar).
- Tests: Vitest con un `registration` simulado.

### T55c — Silenciar chats (M, backend + frontend)
- **Backend:**
  - migración con `muted_until timestamptz` en `conversation_participants`;
  - `PUT` y `DELETE /api/conversations/{id}/mute` con `{ duration: "8h" | "1w" | "forever" }`;
  - `muted` en el DTO de la conversación;
  - `findEligibleByConversation` excluye a quien lo tiene silenciado;
  - `countUnreadChatsByUserId` (globo) no cuenta los silenciados.
- **Frontend:**
  - opción en la info del chat y en el menú de pulsación larga de la lista;
  - no leídos en gris;
  - el contador de la cabecera y `useAppBadge` sin silenciados;
  - sin banner (T55b).
- `security-reviewer`.

### T55b — Banner dentro de la app (S/M)
- **Backend:** `dispatchChatMessage` deja de mandar push si `presence.isVisible(userId)` (D-048).
- **Frontend:** `useGlobalMessageListener` muestra un banner arriba: avatar, «Nombre» y el texto, o sin texto si la vista previa está apagada. Se toca para abrir el chat, se va solo a los 4 s y se puede deslizar hacia arriba. No sale si ese chat está abierto ni si está silenciado.
- `security-reviewer` (push).

### T55e — Notificación de «me gusta» (M)
- **Backend:**
  - `POST_LIKED` y `COMMENT_LIKED` en `NotificationType`, agrupados como T40c;
  - eventos publicados al dar «me gusta»; nunca a una misma;
  - respeta bloqueos y cuentas que se van (BUG-88);
  - preferencia por tipo (T18);
  - push como mucho 1 por objetivo y destinataria cada hora (un `PushThrottle` por objetivo).
- **Frontend:** textos de la notificación y del push, e interruptor en Ajustes → Notificaciones («Me gusta»).
- `security-reviewer`.

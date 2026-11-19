# T55 — Revisión de cuándo y dónde avisamos (campana, push y globo del icono)

- **Estado:** pendiente: primero el informe (T55a, docs); Yago decide y luego se implementan los arreglos (T55b…)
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

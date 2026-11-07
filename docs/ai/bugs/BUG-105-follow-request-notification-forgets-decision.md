# BUG-105 — La notificación de solicitud de seguimiento vuelve a mostrar «Aceptar» tras aceptarla

- **Estado:** resuelto (PR fix/BUG-105)
- **Severidad:** media
- **Confianza:** confirmado (Yago en la app + lectura de código)
- **Área:** frontend/notifications · backend/notification
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia). Si T40b va antes, la pantalla de solicitudes lo resuelve de paso; aun así la fila de la notificación tiene que dejar de ofrecer la acción
- **Detectado:** 2026-11-06, Yago usando la app

## Dónde
- `frontend/src/features/users/components/FollowRequestActions.jsx`: el resultado («Solicitud aceptada») solo vive en el `useState` del componente.
- `frontend/src/pages/notifications/Notifications.jsx`: pinta `FollowRequestActions` en **toda** notificación `FOLLOW_REQUEST`, sin mirar si la solicitud sigue pendiente.
- `backend/.../notification/dto/ActorDto.java`: trae `followedByMe` y `followRequestedByMe` (lo que hizo la destinataria), pero no si **la actora** tiene una solicitud pendiente hacia ella.

## Qué pasa
Con perfil privado, alguien pide seguirte. En Notificaciones pulsas «Aceptar» y la fila cambia a «Solicitud aceptada». Sales y vuelves: la lista se pide de nuevo, la notificación no sabe que la solicitud ya se resolvió y vuelven a salir «Aceptar» y «Rechazar». Si pulsas otra vez, el backend responde que no había nada («Solicitud ya resuelta»), pero la pantalla es incoherente. Lo mismo pasa si la solicitud se resuelve desde otra pantalla o dispositivo, o si la actora la retira.

## Cómo reproducir
1. Usuaria A con perfil privado; B le pide seguirla.
2. A abre Notificaciones y pulsa «Aceptar» en la de B → «Solicitud aceptada».
3. A sale a Inicio y vuelve a Notificaciones → otra vez «Aceptar» / «Rechazar».

## Arreglo propuesto
- **Backend (retirado después, sin uso tras T40b):** `ActorDto` ganaba `followRequestPending` (la actora tiene una solicitud pendiente hacia la destinataria), calculado en el mismo enriquecimiento que `followedByMe`, en lote para la página (sin N+1).
- **Frontend:** solo se muestran los botones si `actor.followRequestPending`. Si no, la fila queda como texto: «X empezó a seguirte» si ya la sigue (`followsMe`, si hace falta otro campo) o sin acción si se rechazó o se retiró.
- Tras decidir, actualizar la notificación en el estado del provider (o en la caché de T36) para que no dependa del componente montado.
- Tests: IT del DTO (pendiente → true; aceptada, rechazada o retirada → false) y test de la página (sin botones cuando no está pendiente; al volver a montar sigue sin botones).

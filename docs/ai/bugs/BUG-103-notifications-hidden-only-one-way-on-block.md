# BUG-103 — Las notificaciones solo se ocultan cuando bloquea la destinataria, no cuando la bloquea el actor

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** probable (lectura de código)
- **Área:** backend/notification
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-05, revisión de seguridad (`security-reviewer`) de BUG-102

## Dónde
`backend/src/main/java/io/github/yagogefaell/asaltamontes/notification/repository/NotificationRepository.java` (`NOT_FROM_BLOCKED`).

## Qué pasa
Al leer, una notificación se oculta si la destinataria bloqueó al actor (T18), pero no en el sentido contrario.
- **Escenario:** B sigue a A y después bloquea a A. A sigue viendo la notificación antigua «B empezó a seguirte», con el nombre y la foto de B. Desde BUG-102 ve también si el perfil de B es privado. A ya no puede ver el perfil de B.

## Arreglo propuesto
Que `NOT_FROM_BLOCKED` oculte las notificaciones con un bloqueo en cualquier sentido (`b.blocker.id = n.actorId AND b.blocked.id = n.recipientId`), como hace el resto de la app (D-022). Test: tras el bloqueo inverso, la notificación desaparece de la lista de A.

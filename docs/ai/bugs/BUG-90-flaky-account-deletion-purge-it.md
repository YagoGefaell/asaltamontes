# BUG-90 — `AccountDeletionIT.purge_anonymisesTheAccount…` es intermitente (notificaciones asíncronas)

- **Estado:** resuelto
- **Severidad:** media (rompe el CI de PRs ajenas, p. ej. #175)
- **Confianza:** confirmado (falló en CI en #175 y una vez en local; pasa en solitario)
- **Área:** backend/tests, backend/notification
- **Detectado:** 2026-11-01

El test comprueba que tras la purga no queda ninguna fila en `notifications` con la cuenta como `recipient_id` o `actor_id` (línea ~270). `NotificationListener` crea las notificaciones con `@Async` + `AFTER_COMMIT`: las del `follow` de la preparación del test pueden insertarse **después** de la purga, y entonces el conteo no es 0.

Arreglo: en el test, esperar a que el ejecutor de notificaciones se vacíe antes de purgar (Awaitility o esperar al `NOTIFICATIONS_EXECUTOR`). Valorar además si la carrera existe en producción: una notificación asíncrona que llegue tras la purga dejaría una fila huérfana con `actor_id`/`recipient_id` de la cuenta anonimizada; el listener debería ignorar cuentas con borrado pedido.

## Resolución

- El test espera (Awaitility) a que `notificationExecutor` no tenga cola ni tareas activas antes de lanzar la purga.
- Producción: no se cambia el listener. La purga ocurre tras el periodo de gracia (días después de pedir el borrado) y las notificaciones asíncronas se insertan en milisegundos tras el commit, así que la carrera solo es alcanzable en tests que purgan al instante. Descartado por no compensar su coste.

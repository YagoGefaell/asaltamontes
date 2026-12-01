# BUG-153 — `CommentLikeIT` falla a veces: la purga se salta la cuenta si otra transacción tiene bloqueada su fila

- **Estado:** resuelto (#402)
- **Severidad:** baja (test intermitente; en producción la cuenta se purga en la siguiente pasada del job)
- **Confianza:** probable (lectura de código; un fallo en la CI de #398 con un cambio que no toca ese test)
- **Área:** backend/user (borrado de cuenta), tests
- **Tarea que lo resuelve:** #402 (`fix/BUG-153-flaky-purge-tests`): los tests esperan con `await()` a que la purga devuelva `true`; también `EventMaybeIT`, que contaba quedadas de otros tests en el job de recordatorios
- **Detectado:** 2026-12-01, CI de #398 (T59a)

## Dónde
- `backend/.../user/deletion/AccountPurgeService.java` (`purge`): `SELECT … FOR UPDATE SKIP LOCKED`. Si la fila de `users` está bloqueada, devuelve `false`.
- `backend/.../post/controller/CommentLikeIT.java:118` (`likesOfAnAccountThatIsLeaving_doNotCount_andThePurgeDeletesThem`): `assertThat(purgeService.purge(...)).isTrue()`.

## Qué pasa
El test hace peticiones como la cuenta que se va (dar «me gusta») y justo después llama a `purge`. Algo en segundo plano puede tener todavía bloqueada la fila de `users` de esa cuenta: por ejemplo `UserActivityRecorder.markActive` (`UPDATE users SET last_active_on …`) o un listener asíncrono de avisos. Con `SKIP LOCKED`, la purga no espera, devuelve `false` y el test falla. En producción no pasa nada: el job vuelve a intentarlo en la siguiente pasada.

## Cómo reproducir
Intermitente. Ocurrió en la ejecución 46641011547 de la CI (rama `feat/T59a-upcoming-near`), y el mismo test pasó en local con el mismo código.

## Arreglo propuesto
En los tests que llaman a `purge` justo después de peticiones de esa cuenta, esperar con `await()` a que `purge` devuelva `true` (o a que terminen los trabajos asíncronos) en lugar de afirmarlo a la primera. No cambiar `SKIP LOCKED`, que es lo correcto para el job.

# BUG-107 — `PostIT.deletingTheAccount_…` falla de vez en cuando en la CI

- **Estado:** resuelto
- **Severidad:** baja (test intermitente; si la causa es la del test, no es un bug de producción)
- **Confianza:** probable
- **Área:** backend/post · backend/user/deletion (test)
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-11-06, CI de la PR de T29ar (solo frontend): `PostIT.deletingTheAccount_removesHerProfilePosts_butHerCommunityPostsStay_withTheirPhotos:503` (`SELECT count(*) FROM posts WHERE public_id = …` no era 0 tras `purgeService.purge(...)`). Al relanzar el job, en verde.

## Dónde
- `backend/src/test/java/.../post/controller/PostIT.java:~499-503`: llama a `purgeService.purge(ana.getId())` **sin mirar el booleano que devuelve**.
- `backend/src/main/java/.../user/deletion/AccountPurgeService.java` (`purge`): empieza con `SELECT … FOR UPDATE SKIP LOCKED` y devuelve `false` sin hacer nada si no consigue la fila.

## Qué pasa
Hipótesis (sin reproducir): el job nocturno `AccountPurgeJob` o otro hilo del mismo contexto tiene bloqueada la fila de la cuenta justo en ese momento, `SKIP LOCKED` hace que `purge` devuelva `false` y el test, que no lo comprueba, sigue y encuentra la publicación aún presente. También podría ser un desfase entre `now()` de la BD y `LocalDateTime.now()` de Java en el corte de `deletion_requested_at`.

## Cómo reproducir
No reproducido en local. Pistas: el test pone `deletion_requested_at = now() - interval '15 days'` y llama a `purge`; mirar si `AccountPurgeJob` se dispara en el contexto de test.

## Arreglo propuesto
1. En el test, `assertThat(purgeService.purge(ana.getId())).isTrue()` para que el fallo diga el motivo real (y lo mismo en los demás ITs de borrado).
2. Si el job está activo en tests, desactivarlo en el perfil de test (propiedad de planificación) o usar un `await` sobre el estado.
3. Si no es eso, comparar la zona horaria de `deletion_requested_at` con `LocalDateTime.now()` en el corte.

## Resolución
Causa: `AccountPurgeJob` no se planifica en tests (`SchedulingConfig` es `!test`), pero los listeners `@Async` de notificaciones (p. ej. el aviso de nueva seguidora tras `follow(bea, ana)`) insertan filas con FK a `users(ana)` y toman un lock compartido sobre su fila; `FOR UPDATE SKIP LOCKED` la salta y `purge` devuelve `false`. Arreglo: `PostIT` y `NotificationRetentionIT` esperan (Awaitility, 10 s) a que `purge` devuelva `true`; si no llega, el fallo lo dice. Sin cambios en producción (el job reintenta en la siguiente pasada).

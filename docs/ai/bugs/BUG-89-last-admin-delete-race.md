# BUG-89 — Dos administradoras pueden borrarse a la vez y dejar el sistema sin ADMIN

- **Estado:** resuelto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

`AccountDeletionService.request` cuenta las ADMIN sin bloqueo. Arreglo: `SELECT ... FOR UPDATE` sobre las ADMIN o comprobar tras el UPDATE. También: al recuperar la cuenta, los access tokens anteriores al borrado vuelven a valer hasta caducar (TTL 15 min).


## Resolución
La parte de la carrera se arregla bloqueando las filas de las ADMIN activas (`SELECT ... FOR UPDATE`, en orden de id) antes de contarlas; el test de concurrencia está en `AccountDeletionIT`. La segunda parte (access tokens anteriores al borrado que vuelven a valer al recuperar la cuenta, máximo 15 min) se registra aparte como BUG-118.

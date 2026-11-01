# BUG-89 — Dos administradoras pueden borrarse a la vez y dejar el sistema sin ADMIN

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** confirmado
- **Área:** backend/account
- **Detectado:** 2026-11-01, revisión de seguridad de T24c

`AccountDeletionService.request` cuenta las ADMIN sin bloqueo. Arreglo: `SELECT ... FOR UPDATE` sobre las ADMIN o comprobar tras el UPDATE. También: al recuperar la cuenta, los access tokens anteriores al borrado vuelven a valer hasta caducar (TTL 15 min).

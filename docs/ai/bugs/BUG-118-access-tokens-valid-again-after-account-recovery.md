# BUG-118 — Al recuperar una cuenta, los access tokens anteriores al borrado vuelven a valer

- **Estado:** abierto
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/account
- **Detectado:** 2026-11-10, al arreglar BUG-89

## Qué pasa
Al pedir el borrado se revocan los refresh tokens, pero un access token emitido antes sigue siendo válido hasta caducar (TTL 15 min). Si ella recupera la cuenta iniciando sesión, ese token vuelve a valer aunque se hubiera filtrado. Hay que decidir (tocaría `JwtAuthFilter`, D-012) si se comprueba la fecha de emisión contra `deletionRequestedAt`/una marca de revocación.

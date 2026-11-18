# BUG-118 — Al recuperar una cuenta, los access tokens anteriores al borrado vuelven a valer

- **Estado:** aplazado (Yago, 2026-11-18): **se acepta por ahora**, no se implementa.
- **Severidad:** baja
- **Confianza:** probable
- **Área:** backend/account
- **Detectado:** 2026-11-10, al arreglar BUG-89
- **Decisión:** [D-038 punto 5](../DECISIONS.md)

## Qué pasa
Al pedir el borrado se revocan los refresh tokens, pero un access token emitido antes sigue siendo válido hasta caducar (TTL 15 min). Si ella recupera la cuenta iniciando sesión, ese token vuelve a valer aunque se hubiera filtrado. Hay que decidir (tocaría `JwtAuthFilter`, D-012) si se comprueba la fecha de emisión contra `deletionRequestedAt`/una marca de revocación.

## Spec propuesta (pendiente de OK de Yago)
**Requiere OK: toca `JwtAuthFilter` (D-012).** Cambio aditivo, sin sustituir nada.
- **Arreglo:** nueva columna `users.tokens_valid_after timestamp(6)` (migración Flyway nueva con `/new-migration`; siguiente número libre al implementar, hoy V36). `AccountDeletionService.request` (línea ~75, donde ya se llama a `revokeAllByUserId`) la pone a `now`. Los dos sitios que ya cargan la cuenta rechazan un access token cuyo `iat` (en segundos) sea anterior: `JwtAuthFilter` (línea ~84, junto a `isSuspended() || isDeactivated()`) y `WebSocketJwtInterceptor` (línea ~52, al conectar). La cuenta ya se carga con `loadUserById`: cero consultas nuevas. Los tokens emitidos tras recuperar la cuenta tienen `iat` posterior y valen.
- **Por qué en el borrado y no al recuperar:** un único `UPDATE` en el sitio que ya existe; el login (`AuthService.login`, `recoverIfPending`) no se toca. Se compara con el `iat` truncado a segundos, porque JJWT guarda `iat` sin milisegundos.
- **Alternativas descartadas:** (a) `jti` por access token con lista de revocados: tabla o caché nueva por una ventana de 15 min; (b) comparar con `deletionRequestedAt`: se pone a `NULL` al recuperar y se perdería la fecha; (c) no hacer nada y aceptar los 15 min (`JWT_EXPIRATION_MS=900000`): válida si Yago prefiere no tocar el filtro, la severidad es baja.
- **Riesgos:** una conexión STOMP abierta antes del borrado sigue viva tras recuperar (el principal solo lleva el id y los `SEND`/`SUBSCRIBE`, línea ~77, solo miran `isDeactivated`): queda fuera de este arreglo; anotarlo como límite.
- **Tests:** IT en `AuthTokensIT`: access token emitido antes de pedir el borrado, borrar, recuperar con login y reusar el token viejo da 401 (falla sin el arreglo); el token nuevo vale; una cuenta sin borrado no se ve afectada; el WebSocket rechaza el token viejo. Migración probada con filas existentes.
- **Tamaño:** S. `security-reviewer` obligatorio.

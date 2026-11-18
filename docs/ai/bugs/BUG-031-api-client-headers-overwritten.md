# BUG-031 — `api-client` pierde `Authorization` si una llamada pasa `headers`

- **Estado:** resuelto (PR `fix/BUG-031-api-client-headers`; OK de Yago 2026-11-18). Afectaba también a «Añadir al calendario» (`.ics` sin token).
- **Severidad:** baja
- **Confianza:** confirmado (lectura de código)
- **Área:** frontend/lib
- **Tarea que lo resuelve:** ninguna (PR `fix/` propia)
- **Detectado:** 2026-10-21, análisis inicial del código por Claude
- **Decisión:** [D-038 punto 5](../DECISIONS.md)

## Dónde
`frontend/src/lib/api-client.js` → `_makeRequest` (`...options` se esparce después de `headers`)

## Qué pasa
`config = { headers: {...auth, ...options.headers}, ...options }`: como `options` contiene `headers`, el último spread sustituye el objeto `headers` combinado por el del llamante → se pierden `Authorization`, `Content-Type` y `Accept`. Hoy solo afecta a `loginWithGoogleRequest` (que no necesita token), pero cualquier llamada futura con cabeceras propias fallará con 401.

## Cómo reproducir
Test Vitest: `apiClient.get('/x', { headers: { 'X-A': '1' } })` → el `fetch` no recibe `Authorization`.

## Arreglo propuesto
Separar `headers` del resto de `options` antes de construir `config`. Test incluido.

## Spec propuesta (pendiente de OK de Yago)
**No toca `JwtAuthFilter` ni el login**; es frontend, en el sitio por el que sale el `Authorization` (`frontend/src/lib/api-client.js`).
- **Hallazgo al leer el código:** ya no afecta solo a `loginWithGoogleRequest` (`auth.service.js:49`, que no necesita token). `getEventCalendarRequest` (`events.service.js:174`, la descarga del `.ics`) llama con `{ headers: { Accept: 'text/calendar' } }`: el `...fetchOptions` de `api-client.js:41` sustituye el objeto `headers` de las líneas 34-39 y la petición sale **sin `Authorization`**. El endpoint `.ics` exige token (contrato, `/api/events/{eventId}.ics`), así que «Añadir al calendario» da 401 y dispara un refresh inútil. Su test (`events.service.test.js:121`) mockea `apiClient.get` y no lo detecta. Probablemente la severidad sube a media.
- **Arreglo:** en `_makeRequest`, sacar `headers` junto a `responseType` (`const { responseType, headers: extraHeaders, ...fetchOptions } = options`) y construir `headers: { 'Content-Type', 'Accept', ...authHeader, ...extraHeaders }` **después** de `...fetchOptions`. Misma precedencia que se pretendía: las cabeceras del llamante ganan sobre las por defecto, incluida `Accept`.
- **Alternativas descartadas:** quitar `headers` de las llamadas (impide pedir `text/calendar`) o tocar solo `getEventCalendarRequest` (deja la trampa para las siguientes llamadas).
- **Riesgos:** mínimos; `_isTokenlessEndpoint` sigue sin enviar el token en login, registro y refresh. Un llamante que pasara `Authorization` a propósito lo seguiría pisando (comportamiento actual de `...options.headers`).
- **Tests (Vitest, `api-client.test.js`):** `get('/x', { headers: { 'X-A': '1' } })` conserva `Authorization` y `Content-Type` y añade `X-A` (falla hoy); `Accept: 'text/calendar'` sustituye al `Accept` por defecto y mantiene el token; en `/auth/login` sigue sin `Authorization`; un test de `getEventCalendarRequest` con el `ApiClient` real (mockeando solo `fetch`).
- **Tamaño:** XS (unas 6 líneas y tests).

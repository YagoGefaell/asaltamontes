# T49c — Diagnóstico y robustez del push

- **Estado:** hecho: T49c1 (#361, backend) y T49c2 (frontend y service worker). Falta la prueba real de Yago en el iPhone
- **Fase:** Octava ronda (2026-11-19). Sigue a T49
- **Depende de:** T42a–d, T49a, T49b (hechas)
- **Rama sugerida:** `feat/T49c-push-diagnostics` (T49c1), `feat/T49c2-push-diagnostics-front` (T49c2)
- **Cierra bugs:** ninguno. La causa de que no llegara ningún aviso era [BUG-144](../bugs/BUG-144-vapid-aud-claim-as-array.md) (JWT de VAPID con `aud` como lista), arreglado en su propia PR
- **Tamaño:** L → 2 PRs

## Objetivo
A Yago no le llega ningún aviso al iPhone aunque T42, T49a y T49b están mergeadas, y hoy no hay forma de saber por qué: el servidor no dice qué respondió el servicio de avisos ni por qué no envió, y la app no dice a la usuaria qué falla. Esta tarea añade observabilidad (logs, métricas, aviso de prueba, diagnóstico en Ajustes) y endurece los puntos donde un aviso se pierde en silencio.

## T49c1 — Backend: log, métricas, aviso de prueba, contacto VAPID
1. **Log por envío** sin datos personales: `Web Push result=DELIVERED|GONE|FAILED status=<n> host=<servicio> type=<chat|notification|test>` y, en fallo, `reason=` (cuerpo de la respuesta del servicio, tope 200 bytes, solo ASCII imprimible; el JSON de Apple da `BadJwtToken`, etc.). `PinnedHttpsTransport` ahora lee ese cuerpo (solo si no es 2xx). Cada 404/410 que borra un dispositivo deja una línea con el código. Nunca se registra endpoint, claves, payload ni usuaria. `host` es el dominio de la lista permitida (`push.apple.com`, `fcm.googleapis.com`...), no el nombre completo: así no crece la cardinalidad.
2. **Métricas:** `push.sent`, `push.failed` y `push.devices.removed` con etiquetas `channel`, `status`, `host`. Contador nuevo `asaltamontes.push.skipped{reason=presence|prefs|throttle|no_devices|disabled}`. README actualizado.
3. **Aviso de prueba:** `POST /api/push/devices/{publicId}/test`. Solo sobre un dispositivo propio (404 si no es suyo o no existe), 3 por minuto y usuaria, salta presencia y preferencias, envía un push fijo «Aviso de prueba» y devuelve `{result, status, reason, message}` con el resultado real y una frase en español. Si el servicio dice que el dispositivo ya no existe, se borra.
4. **Contacto VAPID:** `WEB_PUSH_SUBJECT` se valida al arrancar (`mailto:` con dirección de forma válida o `https:` con host); un dominio de relleno arranca con aviso en el log. `PRODUCTION_SETUP.md` §15: checklist de diagnóstico del VPS (logs, SQL de `push_devices`, métricas) y nota de que Apple puede rechazar contactos de relleno (**a verificar**, no confirmado).

## T49c2 — Frontend: diagnóstico y robustez del service worker
**Hipótesis A2, verificada en el código:** `registerType: 'prompt'` sin `skipWaiting`, y `subscribeAndRegister` usaba `serviceWorker.ready` sin mirar el worker en espera. El push lo recibe el worker **activo** del registro; si es anterior a T42c (sin `importScripts('push-sw.js')`), el aviso no se muestra y Safari acaba revocando la suscripción. Arreglo: `push-sw.js` responde a un ping (`asaltamontes:push-sw-ping`, con versión); «Activar» hace el ping al activo y, si no responde, busca una versión nueva, manda `SKIP_WAITING` al worker en espera y espera a que esté activo antes de suscribirse. Si no hay ninguno que pueda mostrar avisos, no se suscribe y lo dice. La recarga que vite-plugin-pwa hace al cambiar de worker espera a que termine el registro (`features/pwa/reloadGate.js`). La renovación al arrancar no hace el ping (la suscripción ya existe).
4. **Diagnóstico en Ajustes → Notificaciones** (T42d): soporte, permiso, app instalada en pantalla de inicio, suscripción local, si el servidor la tiene, si el service worker activo es el esperado. Mensajes claros («Instala la app en la pantalla de inicio», «Permiso bloqueado en Ajustes de iOS», «El servidor no tiene los avisos configurados», «El servicio de avisos ha rechazado…»). Botón «Enviar aviso de prueba» junto a cada dispositivo, que usa el endpoint de T49c1.
5. **Robustez del SW** (hipótesis A2 del informe, **a verificar en el código**): con `registerType: 'prompt'` un `sw.js` nuevo con el manejador de `push` puede quedar *waiting* y `navigator.serviceWorker.ready` devuelve el SW antiguo, sin manejador: suscripción creada, ningún aviso. Activar los avisos debe forzar la actualización y activación del SW nuevo antes de suscribirse, sin perder trabajo de la usuaria. Añadir `pushsubscriptionchange` con reintento de `renewPushDevice`, y aviso en Ajustes si el dispositivo ya no está en el servidor.

## Criterios de aceptación
- [x] Cada envío deja una línea de log con resultado, estado HTTP, servicio y tipo; los fallos, con la razón.
- [x] Una supresión (presencia, preferencias, límite, sin dispositivos, push apagado) se distingue de un fallo en las métricas.
- [x] El aviso de prueba solo funciona sobre un dispositivo propio y está limitado.
- [x] Un contacto VAPID mal formado impide arrancar y uno de relleno avisa.
- [x] (T49c2) Ajustes explica por qué no llegan los avisos y permite probar cada dispositivo.
- [x] (T49c2) Activar los avisos nunca deja una suscripción atada a un SW sin manejador de `push`.

## Tests requeridos
- Backend: `WebPushSenderTest` (estado, servicio y razón; razón acotada; subdominio hostil no pasa a etiqueta; validación del contacto), `PushDispatcherTest` (etiquetas y `skipped`), `PushTestNoticeIT` (propio / ajeno / 404 / sin presencia ni preferencias / GONE borra), `PushDeviceControllerTest` (límite 3/min).
- Frontend (T49c2): Vitest del diagnóstico y de la activación con SW en espera.

## Notas y riesgos
- Toca datos personales y permisos: `security-reviewer` en las dos PRs.
- La prueba real solo vale en un iPhone con la app instalada y por HTTPS: la hace Yago en el VPS.

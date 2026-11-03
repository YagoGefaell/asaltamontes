# T28 — Pruebas de carga con k6 y tuning

- **Estado:** pendiente (T28a, preparación, en PR: scripts, seed y receta listos; **falta ejecutarla contra el VPS (Yago), el informe y el tuning**)
- **Fase:** 4 — Demo privada
- **Depende de:** T07, T10, T15
- **Rama sugerida:** `perf/T28-load-testing`
- **Cierra bugs:** —
- **Tamaño:** M
- **Spec:** refinada el 2026-11-03 (sección «Refinamiento» al final; el resto es la spec original de alto nivel).

## Refinamiento (2026-11-03) — T28a: preparación contra el VPS público (D-029)
**Cambio de entorno:** la prueba ya no es contra la Pi sino contra el VPS público (`https://app.asaltamontesfemale.com`, HTTPS vía Caddy, `INVITE_ONLY`, límites de peticiones activos, backend y Postgres sin puertos públicos). El agente no tiene acceso al VPS: **deja preparado** y Yago ejecuta desde el portátil. Guía completa: [`../load-testing.md`](../load-testing.md).

**Alcance de T28a (esta PR)**
- `scripts/seed/` (`seed.sh` + `seed.sql`, `cleanup.sql`, `wipe.sql`): datos sintéticos por SQL parametrizables (por defecto 2 000 usuarias, 100 comunidades, 500 eventos + 1 popular, 100 000 mensajes, 20 000 seguimientos, 5 000 publicaciones), identificables (`@loadtest.invalid`) y borrables; esquema V1..V31, `public_id` UUID v7 (D-021).
- `load/`: `smoke.js`, `prepare-tokens.js`, `navigation.js`, `chat.js` (STOMP), `event-burst.js`; umbrales de la spec (100 VUs, REST p95 < 500 ms, entrega p95 < 1 s, 0 5xx).
- Receta de vaciado (BD e imágenes, sin tocar `caddy_data`, backend parado) en `docs/ai/load-testing.md` §5.
- Plantilla de informe: `docs/ai/reports/load-test-TEMPLATE.md`.

**Decisión de acceso (sin tocar el backend):** las cuentas se crean por SQL; el login real se hace una vez y despacio (4/min, por debajo del límite de 5/min por IP) para guardar refresh tokens, y los escenarios solo canjean refresh → access (`/auth/refresh`, 30/min por IP, escalonado). No hace falta relajar ningún límite ni añadir variables de entorno.

**Pendiente (T28b, cuando Yago haya medido):** ejecutar, rellenar `docs/ai/reports/load-test-<fecha>.md`, tuning según resultados (`DB_POOL_SIZE`, `BACKEND_JAVA_OPTS`, índices, N+1, `worker_connections`, broker WS) y vaciar el VPS antes de invitar.

## Objetivo
Comprobar con datos que el servidor aguanta la demo y saber cuál es el límite antes de pensar en hosting.

## Enfoque
- Script de seed con datos sintéticos realistas (`scripts/seed/`): 5.000 usuarias, 100 comunidades, 2.000 eventos, 500.000 mensajes y 50.000 follows. **Nunca contra la BD real**: se usa un entorno de pruebas en el mismo servidor con otro proyecto de compose.
- Escenarios k6 (`load/`): navegación (login → home → eventos → detalle), chat (N conexiones STOMP concurrentes enviando cada X s), ráfaga de inscripciones a un evento popular.
- Objetivos (D-017, Raspberry Pi 5): 100 usuarias virtuales concurrentes, p95 < 500 ms en REST, entrega de mensajes p95 < 1 s, 0 errores 5xx. **k6 se ejecuta desde el portátil**, no desde la Pi (D-016). Documentar también hasta dónde aguanta la Pi (punto de saturación) como dato para la futura migración a hosting.
- Seed reducido acorde a la Pi (p. ej. 2.000 usuarias, 200.000 mensajes) si el completo no cabe.
- Tuning según los resultados: pool de Hikari, índices, N+1 (activar `hibernate.generate_statistics` en el entorno de carga), límites de memoria de la JVM, `worker_connections` de nginx y el tamaño del broker WS.
- Informe en `docs/ai/reports/load-test-<fecha>.md` con los resultados y los cuellos de botella.

## Checklist del hito "Demo privada"
- [ ] T01–T27 en estado `hecho`.
- [ ] Sin bugs críticos ni altos abiertos.
- [ ] Backups automáticos verificados en la última semana.
- [ ] **Copia externa de los backups** fuera de la microSD funcionando y con una restauración probada desde ella (ver T25).
- [ ] Prueba de carga superada con los objetivos acordados.
- [ ] Yago ha hecho una prueba completa en el móvil y da el OK.

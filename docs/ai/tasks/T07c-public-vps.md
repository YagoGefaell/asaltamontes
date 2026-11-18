# T07c — Demo pública en un VPS con dominio y HTTPS

- **Estado:** en curso: T07c1 (#209), T07c2 (#210, #219) y T07c3 (#318) hechas; el VPS ya despliega por imagen (T47, v0.131.2) con las pruebas de humo en verde y las variables de `/etc/asaltamontes.env` puestas (STAFF_ADMIN_*, WEB_PUSH_*, GOOGLE_REAUTH_REDIRECT_URI registrada en Google, VERIFICATION_ENFORCE=true). Yago está montando en el VPS las copias externas (§11) y el monitor (§12). T07c4 pendiente: falta la política de privacidad con Hetzner (hoy dice «servidor situado en España» y nombra a Tailscale) en una PR aparte. (Spec refinada 2026-11-03; sustituye a la antigua T07c «HTTPS con Tailscale».)
- **Fase:** 4 — Demo privada, hito «Demo cerrada» (desbloquea T26d, T27d y T28; T25e la sustituye T07c3)
- **Depende de:** T07a y T07b (hechas). La parte de Yago está en [`PRODUCTION_SETUP.md`](../PRODUCTION_SETUP.md)
- **Rama sugerida:** `chore/T07c1-public-proxy`, `chore/T07c2-deploy-vps` (despliegue manual), `chore/T07c3-offsite-backups`, `docs/T07c4-go-live`
- **Cierra bugs:** BUG-041
- **Tamaño:** M → 4 sub-PRs

## Objetivo
Que las corredoras de la demo entren desde su móvil con una URL normal (`https://app.asaltamontesfemale.com`), sin VPN, en un servidor que no comparta recursos con el runner de pruebas ni con los agentes. Ver **D-029**.

## Reparto
- **Yago** (fuera del repo, guía en [`PRODUCTION_SETUP.md`](../PRODUCTION_SETUP.md)): crear el VPS (Hetzner CAX21, ARM64, UE), DNS del dominio, endurecer el sistema, instalar Docker, clonar el repo, rellenar `/etc/asaltamontes.env`, desplegar a mano con el script de T07c2, Google OAuth, Resend y el almacenamiento de las copias externas.
- **El agente** (estas sub-PRs): todo lo que vive en el repo. **No tiene acceso al VPS**: prueba con el stack de pruebas de la Pi (`-p asaltamontes-dev`, `WORKFLOW.md` §10) y deja en cada PR el checklist que Yago ejecuta en el VPS después de mergear.

## Contexto (estado actual, `main` a 2026-11-03)
- `docker-compose.yml`: `frontend` (nginx) publica `${FRONTEND_PORT:-80}:80`; `backend` solo en `127.0.0.1:8080`; `db` sin puertos públicos; servicio `backup` con dumps diarios en el volumen `postgres_backups`.
- `deploy.yml`: `runs-on: self-hosted`, despliega en la Pi en cada push a `main`. **Se queda así** (la Pi es staging, D-029).
- Cookie de refresh con `COOKIE_SECURE=false` por defecto; `APP_BASE_URL=http://localhost`; `REGISTRATION_MODE` OPEN en el compose hasta T25b (T25b ya está hecha).
- BUG-041: nginx sobrescribe `X-Forwarded-For` con `$remote_addr`; con un proxy delante, todas las usuarias compartirían el rate limit.

## Sub-PRs

### T07c1 — Proxy HTTPS delante de nginx (compose + nginx) · cierra BUG-041
**Alcance**
- Servicio **Caddy** (imagen oficial, verificar `linux/arm64`) en un fichero de compose aparte, `docker-compose.public.yml`, que solo usa el VPS: publica `80` y `443` (también `443/udp` para HTTP/3), certificado automático de Let's Encrypt para `${APP_DOMAIN}`, redirección de HTTP a HTTPS, proxy a `frontend:80` (WebSocket incluido) y volumen para sus certificados (`caddy_data`). Con este fichero, `frontend` deja de publicar puertos en el host.
- HSTS (empezar con `max-age` corto, p. ej. 1 día, y subirlo tras comprobarlo) y el resto de cabeceras de seguridad donde ya estén (nginx); sin duplicarlas.
- **BUG-041**: nginx con `realip` (`set_real_ip_from` la red del compose, `real_ip_header X-Forwarded-For`, `real_ip_recursive on`) **solo** cuando hay Caddy delante, p. ej. con un include que activa una variable o un fichero que monta el compose público. Sin Caddy (Pi, dev), nginx sigue siendo el primer salto y sobrescribe la cabecera como hoy.
- Variables nuevas en `.env.example`, `docker-compose.public.yml` y README: `APP_DOMAIN`, `ACME_EMAIL`. Documentar los valores de producción de las que ya existen: `COOKIE_SECURE=true`, `APP_BASE_URL=https://<dominio>`, `CORS_ALLOWED_ORIGINS` (vacío o el dominio, porque es same-origin), `REGISTRATION_MODE=INVITE_ONLY`, `VERIFICATION_ENFORCE` (lo decide Yago).
- README: sección «Servidor público (VPS)».

**Criterios de aceptación**
- [ ] `docker compose -f docker-compose.yml -f docker-compose.public.yml config` es válido y se comprueba en CI.
- [ ] En el stack de pruebas con Caddy en modo `tls internal` (certificado local, sin dominio): login, refresh (cookie `Secure`), WebSocket del chat y subida de una foto funcionan por HTTPS.
- [ ] Dos IP distintas tienen contadores de rate limit independientes; una cabecera `X-Forwarded-For` falsa enviada por la clienta no cambia la IP que ve el backend.
- [ ] Sin el fichero público, el compose de la Pi se comporta exactamente igual que hoy.

**Tests**: comprobación del compose en CI; script o checklist reproducible para el rate limit (patrón `scripts/backup/test/`); prueba manual documentada en la PR.

### T07c2 — Despliegue manual en el VPS (script + docs)
**Decisión de Yago (2026-11-03):** nada de deploy automático al VPS. `deploy.yml` sigue desplegando solo en la Pi (staging).

**Alcance**
- `deploy.yml` **sin cambios** respecto a `main`.
- Script `scripts/deploy/deploy-public.sh`, que Yago ejecuta en el VPS desde el clon del repo (`~/asaltamontes`):
  - Comprueba que el árbol está limpio y en `main` (o en el tag/commit que se le pase), hace `git pull --ff-only` y muestra qué commits entran.
  - Reutiliza los pasos de `deploy.yml`: `build` con la app antigua sirviendo, `up -d --remove-orphans --wait`, pruebas de humo y limpieza de imágenes y caché. Usa `COMPOSE` con los dos ficheros (`-f docker-compose.yml -f docker-compose.public.yml`) y `--env-file /etc/asaltamontes.env`; la ruta se puede cambiar con `ENV_FILE`.
  - Pruebas de humo dentro de la red del compose (nginx ya no publica el 80) y por `https://${APP_DOMAIN}`: `/actuator/health`, `/` y `POST /auth/refresh` → 401. Si fallan, sale con error y enseña `ps` y los logs.
  - Opción `--dry-run`, que dice qué haría sin tocar nada.
  - Antes de levantar, un backup inmediato de la BD (`docker compose exec backup`, o la receta que ya exista) para poder volver atrás si una migración sale mal.
- README, sección «Servidor público (VPS)»:
  - Cómo clonar y desplegar.
  - Cómo volver a una versión anterior (`git checkout <commit>` + script). Ojo: las migraciones de Flyway no se deshacen, por eso existe el backup previo.
  - La lista de variables de `/etc/asaltamontes.env` (sin valores), con permisos `600` y dueño `deploy`.

**Criterios**: [ ] `deploy.yml` idéntico a `main`; [ ] el script probado en el stack de pruebas de la Pi (`-p asaltamontes-dev`, con Caddy en `tls internal` y `APP_DOMAIN` local); [ ] falla con un mensaje claro si el árbol tiene cambios, si falta el fichero de variables o si una prueba de humo no pasa; [ ] `shellcheck` limpio.

### T07c3 — Copia externa de los backups (sustituye a T25e)
**Alcance**
- Script de host `scripts/backup/offsite-sync.sh` + timer de `systemd` que, cada noche después de `BACKUP_TIME`, lee el volumen `postgres_backups` en solo lectura y sube los dumps y las copias de imágenes **cifrados** con **restic** a un almacenamiento externo (recomendado: Hetzner Storage Box por SFTP; alternativa: Backblaze B2, región UE). Retención propia (p. ej. 14 diarios, 8 semanales, 6 mensuales) y fichero de estado `ok|failed <fecha>`.
- Contraseña de restic y credenciales fuera del repo (fichero `600` en el host, documentado).
- Verificación tras subir (`restic check` periódico) y receta de **restauración desde la copia externa** en una BD temporal.
- Reutiliza el servicio `backup` sin cambiarlo.

**Criterios**: [ ] probado con un repositorio restic local que simule el destino; [ ] falla ruidosamente si el destino no responde; [ ] README con la restauración; [ ] checklist para Yago en la PR: activar el timer, ver un ciclo completo y restaurar en una BD temporal desde la copia externa (fecha en `.ai/STATUS.md`).

**Tests**: script en `scripts/backup/test/` con destino simulado (rotación y fallo del destino).

### T07c4 — Puesta en marcha y verificación (docs)
- Checklist de salida a producción en `PRODUCTION_SETUP.md` (lo marca Yago): HTTPS A+ en SSL Labs, cookies `Secure`, login con Google desde el dominio, correo de verificación recibido (no en spam), registro solo con invitación, copia externa y restauración probadas, monitor externo activo.
- `WORKFLOW.md` §10 no cambia: la Pi sigue teniendo la app desplegada (ahora como staging) y los agentes siguen sin tocarla.
- Política de privacidad (T25c): Hetzner como encargado (en lugar de Tailscale) y el destino de las copias externas.
- T28 pasa al hito «Demo ampliada» (ROADMAP, 2026-11-11): se hace con la demo cerrada ya en marcha, así que **no** se vacía la BD del VPS. La receta de vaciado solo hace falta si Yago decide lanzar alguna prueba antes de invitar.
- T27d pasa a monitor externo real (p. ej. UptimeRobot o healthchecks.io sobre `https://<dominio>/actuator/health`); T26d y T28 se hacen contra el VPS.

## Fuera de alcance
- Construir imágenes en CI y publicarlas en GHCR, rollback automático (mejora del pipeline después de la demo).
- Migrar los datos de la Pi: son datos de prueba (D-014). El VPS empieza con la BD vacía y Yago crea la cuenta de admin y las invitaciones.
- Varias instancias del backend o BD gestionada.

## Riesgos
- **Docker se salta `ufw`** con los puertos publicados: el cortafuegos de verdad es el **Cloud Firewall de Hetzner** (fuera de la máquina), y en el compose solo Caddy publica puertos.
- El límite de Let's Encrypt si se repiten muchas emisiones fallidas: probar primero con el entorno de staging de Caddy.
- La pantalla de consentimiento de Google en modo *Testing* solo deja entrar a las cuentas añadidas a mano: hay que publicarla antes de invitar (guía, paso 7).

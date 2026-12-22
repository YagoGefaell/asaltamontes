# Asaltamontes Female - Community Web Platform

## Table of Contents

- [About The Project](#about-the-project)
- [Features & Roadmap](#features--roadmap)
- [Tech Stack](#tech-stack)
- [Architecture & Infrastructure](#architecture--infrastructure)
- [Quick Start](#quick-start)
- [Project Structure](#project-structure)
- [Documentation](#documentation)
- [Contributing](#contributing)

## About The Project

**Asaltamontes Female** is a modern social web application currently in its initial development phase, designed specifically as the digital home for the Asaltamontes Female community.

Born from the initiative to promote women's participation in trail running and mountain sports, this platform aims to provide a safe, motivating space for women to connect. The project is currently laying its foundational architecture. As it evolves, it will bridge the gap between digital connection and real-world outdoor adventure, allowing users to organize local meetups, register for races, and find training partners.

Built with a robust **Spring Boot 3.5.10** backend and a responsive **React 19** frontend, the platform is being engineered from the ground up to support scalable community building and event management.

## Features & Roadmap

The project is in an early stage. Core foundational features are implemented, while the primary social features are actively being developed.

### Currently Implemented

- **Secure Authentication:** JWT-based login and registration with role-based access control.
- **User Profiles:** Basic profile creation establishing the foundation for user identity on the platform.
- **Responsive UI:** Mobile-first design principles applied to the core layout.

### In Development (Roadmap)

- **Community Groups:** Creation and management of local groups for trail running meetups.
- **Event Discovery:** Search and registration functionality for upcoming trail running events.
- **Media Uploads:** Cloud storage integration for users to upload and share their trail running photos.
- **Direct Messaging:** Real-time peer-to-peer and group chats to coordinate training sessions directly within the app.
- **Push Notifications:** Real-time alerts for upcoming events and community interactions.

## Tech Stack

### Backend

- **Core:** Java 21, Spring Boot 3.5.10
- **Security:** Spring Security + JWT (JSON Web Tokens)
- **Data:** Spring Data JPA, Hibernate, PostgreSQL 15
- **Build:** Maven

### Frontend

- **Core:** React 19, Vite
- **Routing:** React Router
- **Styling:** CSS/Tailwind

### Infrastructure

- **Containerization:** Docker & Docker Compose
- **Environment Management:** Dotenv (.env)

## Architecture & Infrastructure

### Containerized Setup

The project is fully containerized, allowing for a seamless "one-command" setup. By using **Docker Compose**, we ensure that the database, backend, and frontend environments are identical for every developer, eliminating configuration drift.



## Quick Start

### Prerequisites

- **Docker** and **Docker Compose** installed.
- A `.env` file in the root directory with the required variables (`JWT_SECRET`, `DATABASE_PASSWORD`, etc.).

### 0. Prepare the .env file

```bash
cp .env.example .env
nano .env
```

### 1\. Launch the Full Stack

The easiest way to run the entire project (Frontend, Backend, and Database) is using Docker Compose from the root directory:

```bash
docker compose --env-file .env up --build
```

### 2\. Access the Services

Once the containers are healthy, the platform will be available at:

- **App:** `http://localhost` (nginx serves the frontend and proxies `/api`, `/auth`, `/ws-asaltamontes` and `/actuator/health` to the backend; `FRONTEND_PORT` changes the port)
- **Backend API (direct):** `http://127.0.0.1:8080`, only from the machine itself
- **PostgreSQL DB:** `127.0.0.1:5433`, only from the machine itself (from another computer: SSH tunnel, e.g. `ssh -L 5433:127.0.0.1:5433 administrador@<server>`, then DBeaver on `localhost:5433`)

### Server deployment (self-hosted runner)

Every push to `main` runs `.github/workflows/deploy.yml` on the server: it builds the new images while the current version keeps running, recreates only what changed, waits for the healthchecks and smoke-tests the app through nginx. A failing healthcheck fails the job (the logs are printed in it). Changes only in `docs/`, `*.md` or `.claude/` do not deploy. After a successful deploy it removes build cache older than 24 h and unused images older than 72 h (never volumes), and warns in the job when the disk passes 80 %.

- Variables: `/etc/github-runner.env` (permissions `600`, owned by the runner user). It needs every variable of `.env.example`.
- All services have `restart: unless-stopped`: they come back after a reboot of the server.
- **Memory limits**: Raspberry Pi OS boots with `cgroup_disable=memory`, so Docker ignores the `mem_limit` values (it prints a warning). The backend heap is capped anyway with `-Xmx512m` (`BACKEND_JAVA_OPTS`). To enforce the limits, add `cgroup_enable=memory cgroup_memory=1` to `/boot/firmware/cmdline.txt` and reboot.
- **Backups**: the `backup` service (`db_backup`) runs `pg_dump` every day at `BACKUP_TIME` (default `03:30`, `TZ` Europe/Madrid) and once on start if the newest dump is older than a day. It keeps 7 daily and 4 weekly (Sunday) dumps in the `postgres_backups` volume, and turns `unhealthy` if the newest dump is older than 26 h. If the database is not ready (e.g. after a restart) it waits up to `BACKUP_DB_WAIT_SECONDS` (300) and retries failed dumps after 1, 5, 15 and 60 min (`BACKUP_RETRY_DELAYS`, in seconds). Test: `bash scripts/backup/test/test-backup-retry.sh`.
  - List: `docker compose exec backup ls -lh /backups/daily /backups/weekly`
  - Copy one to the host: `docker compose cp backup:/backups/daily/<file>.dump .`
  - Check a dump by restoring it into a scratch database: `docker compose exec backup /scripts/restore.sh /backups/daily/<file>.dump restore_check`, then `docker compose exec backup dropdb restore_check`.
  - Restore over the live database (data loss since that dump!): `docker compose stop backend`, `docker compose exec backup /scripts/restore.sh /backups/daily/<file>.dump asaltamontes --force`, `docker compose start backend`. The script checks the dump first and restores it into `asaltamontes_restore`; the live database is replaced only if the whole restore succeeds, so it needs free disk for a second copy while it runs.
  - The dumps live on the same disk as the database. On the public server (VPS) they are copied off-site every night, encrypted (see "Off-site copy (VPS, T07c3)"); on the home server copy them elsewhere from time to time.
- **Uploaded images** (T17a, T17c): `POST /api/media` validates the real file type, re-encodes it as JPEG without EXIF/GPS and stores three sizes in the `media_data` volume (`MEDIA_DIR`, default `/data/media`, mounted read-write in the backend and read-only in nginx, which serves `/media/` with a one-year cache).
  - **Private images (T23d)**: post photos (`/media/post-image/...`) and event photos (`/media/event-photo/...`, T89a) are not public: the API returns signed URLs (`?e=<expiry>&s=<HMAC>`, valid 2-4 h, `MEDIA_SIGNED_URL_WINDOW`) and nginx checks them through `auth_request` against the backend's internal `/internal/media-auth` (no database). The key is derived from `JWT_SECRET` unless `MEDIA_SIGNING_SECRET` is set. They are served with `Cache-Control: private, max-age=3600` (not `immutable`): a removed image can still show for up to an hour on a device that had already loaded it, and stops being served to anyone else at once. The signed URL is a bearer credential: whoever holds it sees the photo until it expires, so privacy can last up to ~4 h after an account loses access (shorten `MEDIA_SIGNED_URL_WINDOW` if that is not acceptable). In production set your own `MEDIA_SIGNING_SECRET`; if empty the key derives from `JWT_SECRET`, and rotating that secret invalidates all signed URLs. nginx does not log the query string of these requests and limits them per IP (30 r/s, burst 60). Avatars, community covers and group images stay public (their visibility is public by design, D-025).
  - **References**: a profile, community or group points to its image by media id (`avatar_media_id`, `cover_media_id`, `group_media_id`). Free external image URLs are no longer accepted (BUG-057); an already stored external URL (e.g. Google's) is kept until changed.
  - **Orphan cleanup**: every day at `MEDIA_CLEANUP_CRON` (default `0 15 4 * * *`) the backend deletes, from disk and database, the images nobody references once they are older than `MEDIA_ORPHAN_GRACE_PERIOD` (default `24h`; keep it well above zero so an upload can still be linked). Replacing or removing a picture deletes the previous one right away.
  - **Quota**: `MEDIA_MAX_BYTES_PER_USER` (default `50MB`, sum of the stored variants per user); beyond it an upload gets `409` with a message in Spanish.
  - **Backup**: right after the database dump, the `backup` service archives `media_data` (mounted read-only) into `/backups/media/media-<date>.tar.gz`, keeping **only the newest `BACKUP_MEDIA_KEEP` (3)**. Before copying it checks that the disk has room for the whole folder plus `BACKUP_MIN_FREE_MB` (1024) of margin; if not, it copies nothing, keeps the old copies, logs `SKIPPED: not enough free disk space` and writes it in `/backups/media/status`. This does **not** make the service `unhealthy` (a skipped copy must not fail the deploy): watch it with `docker compose exec backup cat /backups/media/status` (first word `ok`, `skipped` or `failed`, then date), or `docker compose logs backup | grep backup-media`. Manual run: `docker compose exec backup bash /scripts/backup-media.sh`.
    - List: `docker compose exec backup ls -lh /backups/media; docker compose exec backup cat /backups/media/status`
    - **Restore** (images lost or volume replaced; the backend does not need the old files, so stop it to avoid uploads during the restore): `docker compose stop backend`, then extract the chosen copy over the volume with a one-off container (`<project>` is the compose project name, find the exact volume names with `docker volume ls | grep -e media_data -e postgres_backups`): `docker run --rm -v <project>_media_data:/m -v <project>_postgres_backups:/b:ro postgres:17 tar xzf /b/media/media-<date>.tar.gz -C /m`, then `docker compose start backend`. Add `find /m -mindepth 1 -delete &&` before `tar` for an exact copy of the backup (this removes images uploaded after it). The database and the images must come from the same day: after restoring a dump, images uploaded later are orphans and are collected by the cleanup; rows that point to images newer than the archive show a broken image until they are replaced. To verify an archive without touching anything: `docker compose exec backup tar -tzf /backups/media/media-<date>.tar.gz | head`.
    - Like the dumps, the copies live on the same disk as the data: copy them elsewhere from time to time.
- **PostgreSQL 17** (since T08) on the `postgres17_data` volume. The 13 → 17 move is a manual, guided step done once before deploying T08: `ENV_FILE=/etc/github-runner.env scripts/db/upgrade-13-to-17.sh` copies the data into the new volume and compares row counts table by table. The old `postgres_data` volume stays untouched for rollback (point `db` back to `postgres:13` + `postgres_data`).
- Test stack on the same server, never touching production: `docker compose -p asaltamontes-dev -f docker-compose.yml -f docker-compose.dev.yml --env-file <file> up -d --build` (app on `:8081`, backend `127.0.0.1:8091`, DB `127.0.0.1:5434`).

### Public server (VPS)

For the public demo (D-029) the stack runs on a VPS with a domain and HTTPS. `docker-compose.public.yml` adds **Caddy** (official image, `linux/arm64` too) in front of nginx: it gets and renews the Let's Encrypt certificate for `APP_DOMAIN`, redirects HTTP to HTTPS, proxies everything (SPA, API, WebSocket) to `frontend:80` and sends a short HSTS (`max-age=86400`; raise it once HTTPS is confirmed). With this file only Caddy publishes ports on the host (`80`, `443`, `443/udp`); `frontend` publishes none.

```bash
docker compose -f docker-compose.yml -f docker-compose.public.yml --env-file <env> up -d --build
```

Without that file nothing changes (home server, local development: nginx is the first hop).

- **New variables** (`.env.example`): `APP_DOMAIN` (public domain, its DNS A/AAAA record must point to the VPS before the first start) and `ACME_EMAIL` (Let's Encrypt contact); both are required by the public compose file. Optional: `CADDY_HTTP_PORT`, `CADDY_HTTPS_PORT` (only for tests).
- **Values of the existing variables in production**: `COOKIE_SECURE=true`, `APP_BASE_URL=https://<APP_DOMAIN>`, `CORS_ALLOWED_ORIGINS` empty or `https://<APP_DOMAIN>` (the browser is same-origin), `REGISTRATION_MODE=INVITE_ONLY`, `VERIFICATION_ENFORCE` (`true` only once emails really arrive), `MAIL_*` of a real SMTP provider.
- **Client IP and rate limits (BUG-041)**: Caddy replaces `X-Forwarded-For` with the address it sees (what the client sends is discarded) and nginx, only with this compose file (it mounts `frontend/realip-proxy.inc`), takes the client IP from that header when it comes from a private network (the compose network; nginx is not published). The backend therefore limits logins, registrations and refreshes per real IP, and a fake `X-Forwarded-For` has no effect. Without Caddy nginx keeps overwriting the header with the address it sees.
- **Certificates** live in the `caddy_data` volume: do not delete it (Let's Encrypt limits repeated issuance). To try a new domain first, add `acme_ca https://acme-staging-v02.api.letsencrypt.org/directory` to the global block of `caddy/Caddyfile`, then remove it.
- **Check the file**: `APP_DOMAIN=x.example ACME_EMAIL=a@b.c docker compose --env-file .env.example -f docker-compose.yml -f docker-compose.public.yml config -q` (also run in CI).
- **Test** (builds a throwaway stack with Caddy in `tls internal`, project `asaltamontes-dev-proxy`, never touches the deployed one): `bash scripts/public-proxy/test/test-public-proxy.sh`. It checks redirect and HSTS, login, refresh with a `Secure` cookie, STOMP over `wss`, photo upload and, from two client IPs, independent rate limits and an ignored fake `X-Forwarded-For`.

#### Manual deploy on the VPS (T07c2)

The VPS has **no GitHub runner and no automatic deploy** (D-029): the home server (Pi) keeps deploying every merge to `main` as staging, and Yago deploys the VPS by hand when he decides. The repo is **private**: on the VPS it is cloned over HTTPS with a **fine-grained personal access token** limited to this repository with only `Contents: Read-only` (GitHub → Settings → Developer settings → Fine-grained tokens), used as the password when git asks. Never use a token with write access and never commit it; `git config credential.helper store` keeps it in `~/.git-credentials` (permissions `600`) so later `git fetch` runs of the script do not ask again.

```bash
git clone https://github.com/YagoGefaell/asaltamontes.git ~/asaltamontes     # once; user = your GitHub login, password = the read-only token
echo "<token>" | docker login ghcr.io -u <your GitHub login> --password-stdin  # once, see below
cd ~/asaltamontes && scripts/deploy/deploy-public.sh --dry-run v1.2.3        # what it would do, changes nothing
cd ~/asaltamontes && scripts/deploy/deploy-public.sh v1.2.3                  # deploy that release (no argument: the newest)
```

**Deploys images, not code (T47b)**: CI publishes the `linux/arm64` images of every release in GHCR (see "Container images in GHCR") and the VPS only pulls them; the clone is needed for the compose files and scripts, which the script checks out at the same tag. **Login to GHCR** (once, by hand; the packages are private): create a token (only `read:packages`; ideally with an expiry. Anyone who can run jobs on the Pi's self-hosted runner can read it, so never allow pull-request jobs from outsiders there) and run `docker login ghcr.io` on the VPS with your GitHub login and that token as the password (`--password-stdin` so it stays out of the shell history). Docker keeps it in `~/.docker/config.json`; never put it in the repo or in `/etc/asaltamontes.env`.

`scripts/deploy/deploy-public.sh [--dry-run] [<vX.Y.Z>]` (variables file: `ENV_FILE`, default `/etc/asaltamontes.env`):
1. Refuses to continue (with a clear message) if the variables file is missing, the working tree has changes or the argument is not `vX.Y.Z`.
2. `git fetch --tags` and checks out the tag (detached). Without an argument it uses the newest `vX.Y.Z` tag. It prints the version currently running.
3. Validates the compose files and takes a **database backup** (`pg_dump` through the `backup` service) into `/backups/predeploy/` (newest 5 kept, outside the daily rotation). On the very first deploy there is no database yet and it says so.
4. `docker compose pull` of the `backend` and `frontend` images of that version (the current version keeps serving; one already on the server is not downloaded again; if the pull fails, nothing has been changed), then `up -d --no-build --remove-orphans --wait`. `APP_VERSION` is exported by the script.
5. Smoke tests, inside the compose network and through `https://$APP_DOMAIN`: `/actuator/health`, `/` and `POST /auth/refresh` = 401. If one fails the script exits with an error and prints `ps` and the logs.
6. Removes old image versions keeping the **3 newest** (`scripts/deploy/prune-images.sh`; never volumes) and warns when the disk is over 80 %.

**Going back to an older version**: `scripts/deploy/deploy-public.sh <previous version>` (e.g. `v1.2.2`; the failure message of a deploy already tells you which one). The 3 newest versions stay on the server, so it needs no network; an older one is pulled again from GHCR. The next deploy simply passes the new version. **Flyway migrations are not undone**: if the new version applied a migration, restore the backup taken just before it: `docker compose --env-file /etc/asaltamontes.env -f docker-compose.yml -f docker-compose.public.yml stop backend`, `... exec backup /scripts/restore.sh /backups/predeploy/<file>.dump asaltamontes --force`, then deploy the previous version as above (see "Backups" for the restore details).

**`/etc/asaltamontes.env`** (permissions `600`, owner `deploy`; check with `stat -c '%a %U' /etc/asaltamontes.env`). Names only, never commit values; it needs every variable of `.env.example` that has no default:
- Database and secrets: `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRATION_MS`, `JWT_REFRESH_EXPIRATION_MS`, optional `MEDIA_SIGNING_SECRET`.
- Public server: `APP_DOMAIN`, `ACME_EMAIL`, `APP_BASE_URL`, `COOKIE_SECURE=true`, `COOKIE_SAME_SITE`, `CORS_ALLOWED_ORIGINS`, `REGISTRATION_MODE=INVITE_ONLY`, `VERIFICATION_ENFORCE`.
- Google login: `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`.
- Hidden administration account (T45a): `STAFF_ADMIN_USERNAME`, `STAFF_ADMIN_PASSWORD` (see "Hidden administration account" below).
- Confirm an account deletion with Google (T24e, accounts without password): `GOOGLE_REAUTH_REDIRECT_URI=https://<domain>/settings/delete-account/google-return`, also added as an authorized redirect URI of the OAuth client. Empty: that account type cannot confirm (the endpoint answers 409).
- Web Push (T42b): `WEB_PUSH_VAPID_PUBLIC_KEY`, `WEB_PUSH_VAPID_PRIVATE_KEY`, `WEB_PUSH_SUBJECT` (see "Push notifications" below). Empty: no push.
- Email: `MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD`, `MAIL_FROM`, optional `MAIL_STARTTLS` (default `true`) and `MAIL_SSL` (default `false`; `true` with `MAIL_PORT=465` and `MAIL_STARTTLS=false` for implicit TLS).
- Runtime: `SPRING_PROFILES_ACTIVE` (`prod`), `DB_POOL_SIZE`, `BACKEND_JAVA_OPTS`, `TZ`, `BACKUP_TIME`.

**Secrets check**: the script refuses to deploy if `JWT_SECRET`, `DATABASE_PASSWORD` or `MEDIA_SIGNING_SECRET` (if set) contain `$(` or a backtick (the file is read as data, so `JWT_SECRET=$(openssl rand ...)` would be used literally) or have fewer than 32 characters. Generate the value first and paste it: `openssl rand -base64 48`.

**Hidden administration account (T45a, D-041)**: the way to get into the admin panel without a personal account. Set `STAFF_ADMIN_USERNAME` and `STAFF_ADMIN_PASSWORD` (at least 16 characters) in the server's variables file and deploy: at startup the backend creates an account of type `STAFF` (role `ADMIN`, verified, marker email `<username>@staff.invalid`, display name "Administración"). It logs in with the normal form (username and password), only reaches `/api/admin/**` and `GET /api/users/me` (every other API route answers 403), cannot open the WebSocket and is invisible to the users (profile 404, not in search or recommendations). Both variables empty: nothing is created. A weak password, an invalid username or the name of an existing person account **stop the backend from starting** with a message that says why (never printing the password). To change the password, edit the variable and redeploy: the hash is updated and the account's sessions are closed. If you change `STAFF_ADMIN_USERNAME`, a new account is created and the old `STAFF` account is suspended and loses its sessions automatically (it is not deleted). Already-issued access tokens (15 minutes) live until they expire. Choose a username nobody would guess: it is reserved only once the account exists. The account never receives email and cannot reset its password from the web.

**Real administrators (ordinary accounts with role `ADMIN`, optional)**: promoted by hand. To create the very first one (once, after the first deploy; with `REGISTRATION_MODE=INVITE_ONLY` there is no invitation yet to create it):
1. Set `REGISTRATION_MODE=OPEN` in `/etc/asaltamontes.env`, run `scripts/deploy/deploy-public.sh` and register the account in the app (or with Google) with the email you will use.
2. Promote it and mark the email as verified (replace the email):
   ```bash
   docker exec -i postgres_db sh -c 'psql -U "$POSTGRES_USER" -d asaltamontes' <<'SQL'
   UPDATE users SET role = 'ADMIN', is_verified = true WHERE email = 'you@example.com';
   SQL
   ```
3. Set `REGISTRATION_MODE=INVITE_ONLY` again and deploy again. From then on, create invitation codes in the admin panel (Ajustes → Moderación → Invitaciones). Log out and in so the session picks up the role.

**Test of the script** (throwaway stack, project `asaltamontes-dev-deploy`, Caddy in `tls internal`, local git origin, images built once and tagged as fake versions; never touches the deployed one; builds the backend, so it needs a few GB of free RAM): `bash scripts/deploy/test/test-deploy-public.sh`. Of the image cleanup: `bash scripts/deploy/test/test-prune-images.sh` (fake repository, a few seconds).

#### Off-site copy (VPS, T07c3)

Every night at 05:15 (after the dump at `BACKUP_TIME` and the image copy) a systemd timer on the VPS runs `scripts/backup/offsite-sync.sh`, which uploads an **encrypted** copy to a Hetzner Storage Box over SFTP with [restic](https://restic.net). restic runs in a container (`restic/restic:0.18.0`, pinned) that mounts the compose volumes **read-only**: `postgres_backups` (daily, weekly and predeploy dumps; the `media/*.tar.gz` copies are excluded) and `media_data` (the images, raw, so restic only uploads new ones). The `backup` service is not changed.

- **Retention** in the storage: 14 daily, 8 weekly and 6 monthly snapshots (`OFFSITE_KEEP_*`), applied after each copy with `forget --prune`.
- **Verification**: `restic check` after every copy; on Sundays it also re-reads 10 % of the data (`OFFSITE_CHECK_WEEKDAY`).
- **Fails loudly**: if the storage is unreachable, the password is wrong, the volumes are missing or the newest dump is older than 26 h (`OFFSITE_MAX_DUMP_AGE_HOURS`: copying a stale dump again would hide a broken daily backup), the script exits non-zero, the unit shows in `systemctl --failed` and `/var/lib/asaltamontes-offsite/status` says `failed <date> <step>` (`ok <date> snapshot <id>` when it works).
- **Configuration** (outside the repo): `/etc/asaltamontes-offsite/` (`700`, owner `deploy`) with `offsite.env` (`OFFSITE_REPOSITORY=sftp://uXXXXX@uXXXXX.your-storagebox.de:23/asaltamontes`; optional `OFFSITE_PROJECT` (compose project, default `asaltamontes`), `OFFSITE_KEEP_DAILY`/`_WEEKLY`/`_MONTHLY`, `OFFSITE_MAX_DUMP_AGE_HOURS`, `OFFSITE_CHECK_WEEKDAY`, `OFFSITE_PING_URL` (see "Monitoring")), `restic-password` (`600`; **keep a copy outside the server**, without it nothing can be restored), `id_ed25519` (SSH key accepted by the Storage Box) and `known_hosts` (its host key). Step-by-step setup: `docs/ai/PRODUCTION_SETUP.md`, section 11.
- **Units**: `scripts/backup/systemd/asaltamontes-offsite.{service,timer}` (copied to `/etc/systemd/system/`). Logs: `journalctl -u asaltamontes-offsite`. Next run: `systemctl list-timers asaltamontes-offsite.timer`.
- **Commands** (as `deploy`, from `~/asaltamontes`): `scripts/backup/offsite-sync.sh init` (once), `snapshots`, `check [--read-data]`, `restore <snapshot|latest> <empty dir>`; `run` is what the timer does (start it by hand with `sudo systemctl start asaltamontes-offsite`).

**Restore from the off-site copy** (the same recipe for a test and for a lost server; on a new server first rebuild `/etc/asaltamontes-offsite/` with the password from your password manager and a new SSH key):
```bash
cd ~/asaltamontes
C="docker compose --env-file /etc/asaltamontes.env -f docker-compose.yml -f docker-compose.public.yml"
scripts/backup/offsite-sync.sh snapshots                        # pick one, or use "latest"
scripts/backup/offsite-sync.sh restore latest ~/offsite-restore # -> ~/offsite-restore/backups/... and ~/offsite-restore/media/...
ls -l ~/offsite-restore/backups/daily
# Database, into a scratch database (the live one is not touched):
$C cp ~/offsite-restore/backups/daily/<file>.dump backup:/tmp/offsite.dump
$C exec backup /scripts/restore.sh /tmp/offsite.dump restore_check
$C exec backup psql -d restore_check -c 'select count(*) from users'
$C exec backup dropdb restore_check && $C exec backup rm /tmp/offsite.dump
rm -rf ~/offsite-restore
```
To really bring the data back (data loss since that copy!): `$C stop backend`, then the same `restore.sh` with `asaltamontes --force` instead of `restore_check`, the images with `docker run --rm -v asaltamontes_media_data:/m -v ~/offsite-restore/media:/r:ro postgres:17 cp -a /r/. /m/`, and `$C start backend`. The database and the images of one snapshot belong together (same night).

**Test** (throwaway volumes `asaltamontes-offsite-test_*` and a local restic repository as the simulated destination; needs Docker): `bash scripts/backup/test/test-offsite-sync.sh`. It covers a missing configuration, an uninitialised repository, the first copy, the rotation, the restore round trip, a stale dump and an unreachable storage.

#### Monitoring (VPS, T27d)

Two free external services watch the public server; nothing runs on it for this except the pings of the off-site copy. Setup: `docs/ai/PRODUCTION_SETUP.md`, section 12.

- **App** (UptimeRobot, every 5 min): a keyword monitor on `https://<APP_DOMAIN>/actuator/health` expecting `UP`. It goes through DNS, the certificate, Caddy, nginx and the backend, i.e. the path of the users. nginx answers `502` when the backend is down and the health endpoint answers `503` when the backend is up but not ready (e.g. no database); both alert.
- **Night** (healthchecks.io, cron `15 5 * * *` Europe/Madrid, 3 h grace): `scripts/backup/offsite-sync.sh run` pings `OFFSITE_PING_URL` (in `/etc/asaltamontes-offsite/offsite.env`) with `/start` when it begins, the plain URL with a summary when it ends well (snapshot, newest dump, status of the local image copy) and `/fail` with the failed step. Because the copy refuses a dump older than 26 h, this one check covers the daily dump, the off-site copy and the server being off at night. A missing configuration file cannot be reported (the URL is in it): the missing ping alerts after the grace time. An unreachable monitor only logs a warning, it never fails the copy.

**When an alert fires**:
- *App down*: `ssh asaltamontes-vps`, `cd ~/asaltamontes`, `C="docker compose --env-file /etc/asaltamontes.env -f docker-compose.yml -f docker-compose.public.yml"`, then `$C ps` (what is not `healthy`), `$C logs --tail 200 backend` (or `frontend`, `caddy`, `db`), `df -h` and `free -m`. Restart the service with `$C up -d --wait`. If the server does not answer at all, look at the Hetzner Cloud console (and reboot from there if needed). If a deploy just broke it, go back to the previous version ("Manual deploy on the VPS").
- *Night failed or missing*: `journalctl -u asaltamontes-offsite -n 100 --no-pager` and `cat /var/lib/asaltamontes-offsite/status` say which step failed. `checking the dumps` → the `backup` service (`$C ps backup`, `$C logs --tail 100 backup`); `opening the repository` → the Storage Box (reachable? the SSH key still installed?). Once fixed, run `sudo systemctl start asaltamontes-offsite.service` and check that the alert clears.

The Pi (staging) is not monitored: it is not public and its data is test data.

### PWA service worker (T26b)

The app is installable (manifest, T26a) and ships a deliberately small service worker (`vite-plugin-pwa`, `frontend/pwa.config.js`): it **only precaches the static shell** (HTML, hashed JS/CSS, icons, Inter font) so the app opens fast and shows "Sin conexión" when there is no network. There is **no runtime caching**: `/api`, `/auth`, `/ws-asaltamontes`, `/actuator` and `/media` (including signed photo URLs) always go to the network, so nothing private ends up in Cache Storage. It only registers on HTTPS or `localhost` (T07c).
- **Updating**: after a deploy, open tabs show "Hay una versión nueva" with "Actualizar" (reloads with the new version) and "Más tarde"; nothing reloads by itself, so nobody loses what they are typing. `sw.js` and `workbox-*.js` are served with `Cache-Control: no-cache`.
- **Disable**: set `PWA_DISABLED=true` in `.env` and recreate the frontend container (`docker compose up -d frontend`, no rebuild since T47a): the app does not register the worker. Browsers that already installed a worker keep it, so to **remove it from devices** use the kill switch instead. If both variables are `true`, the kill switch wins (the self-destroying `sw.js` is emitted).
- **Kill switch**: `PWA_KILL_SWITCH=true` and recreate the container. `sw.js` becomes a worker that clears all caches and unregisters itself on the next visit. Back to normal: remove the variable and recreate the container. **Limits**: an open tab only notices a new `sw.js` (a critical deploy or the kill switch) after its next check (every hour, when it returns to the foreground, or on reload), and a worker already installed keeps running until then.
- Tests: `cd frontend && npm test` (`pwa-sw.test.js` builds the app and fails if response caching appears). Nginx headers: `cd frontend && npm run build && bash scripts/test-nginx-pwa.sh` (ephemeral `nginx:alpine`, needs Docker).

### Container images in GHCR and frontend runtime config (T47a)

Every push to `main` publishes two `linux/arm64` images to GitHub Container Registry, after `release.yml` has computed the version: `ghcr.io/<owner>/asaltamontes-backend` and `ghcr.io/<owner>/asaltamontes-frontend`, each tagged `vX.Y.Z` and with the short commit SHA (never `latest`). Pull requests only check that both images build (`push: false`, no registry login). The workflow is `.github/workflows/images.yml` (called from `release.yml`, the only place that holds `packages: write`); it builds on GitHub's native arm64 runner. Both servers deploy these images (T47b, below); nothing is built on them.

The repository is private, so the packages are private too: the Pi and the VPS run `docker login ghcr.io` once, by hand, with a token that has `read:packages` (never stored in the repo). The images contain no secrets (`.dockerignore` in `backend/` and `frontend/` keeps `.env`, keys and local state out of the build context).

**Deploying by image (T47b).** `docker-compose.yml` runs `ghcr.io/yagogefaell/asaltamontes-{backend,frontend}:${APP_VERSION}` and keeps `build:` for development: without `APP_VERSION` the tag is `local`, so `docker compose build` and `up --build` work as always and never overwrite a release. The frontend gets `GOOGLE_CLIENT_ID`, `PWA_DISABLED` and `PWA_KILL_SWITCH` as container environment (no build args any more).
- **Pi (staging)**: `.github/workflows/deploy.yml` runs on every push to `main` (docs-only changes are ignored). It waits up to 25 minutes for the images of that commit (`docker manifest inspect` of the short-SHA tag, because `release.yml` publishes them a few minutes after the merge), resolves the release tag of the commit, then `docker compose pull` + `up -d --no-build --wait`, the memory-limit step (BUG-044) and the smoke test. Concurrency is unchanged (one deploy at a time). It then removes old versions keeping the 3 newest. **One-time setup on the Pi**: log in with the user that runs the runner: `docker login ghcr.io` (GitHub login + token with `read:packages`). If it expires or is missing, the job says so after the 25-minute wait.
- **VPS (production)**: `scripts/deploy/deploy-public.sh vX.Y.Z` (see "Manual deploy on the VPS").
- **Start a version by hand** (e.g. to test it): `APP_VERSION=v1.2.3 docker compose --env-file .env pull && APP_VERSION=v1.2.3 docker compose --env-file .env up -d --no-build`.
- **Roll back**: deploy the previous version (VPS: `deploy-public.sh v1.2.2`; Pi: re-run it with `APP_VERSION=v1.2.2 docker compose --env-file /etc/github-runner.env up -d --no-build --wait`, or revert the commit on `main`). Flyway migrations are not undone.

**Frontend configuration at runtime.** The frontend image is no longer tied to one environment: at start, `frontend/docker/40-runtime-config.sh` (an nginx entrypoint hook) writes `/config.js` from the container environment: `GOOGLE_CLIENT_ID`, `PWA_DISABLED`, `PWA_KILL_SWITCH`. The app reads it (`frontend/src/config/runtimeConfig.js`) and falls back to the build-time `VITE_*` values when a variable is empty, so `npm run dev` and `docker compose build` keep working. `/config.js` is served with `Cache-Control: no-store` and is not precached by the service worker. With `PWA_KILL_SWITCH=true` the container serves a self-destroying `sw.js` (restart without the variable and the built one comes back); with `PWA_DISABLED=true` the app does not register the worker. Invalid values (a client id with quotes, a flag that is not `true`/`false`) are ignored with a warning in the container log. Tests: `bash scripts/frontend/test/test-runtime-config.sh` (no Docker) and `cd frontend && npm test`.

### Metrics and logs (T27a)

- **Metrics:** the backend exposes Prometheus metrics on a separate **management port 8081** (`prod` profile), which docker-compose does **not** publish and nginx never proxies (`/actuator/prometheus` through nginx is a 404). Read them from the server: `docker exec backend_app curl -s localhost:8081/actuator/prometheus | head`. Included: HTTP server latency histogram (`http_server_requests_seconds_bucket`), Hikari pool, JVM, `asaltamontes_websocket_sessions_active` (open WebSockets) and `asaltamontes_messages_sent_total`; every series has the tags `application` and `env`. The liveness/readiness probes live on that port too (`/actuator/health` is still reachable from outside through nginx). Never add `8081` to `ports:`.
- **Logs:** do not enable `MAIL_LOG_BODY` during the demo: the logs are stored (rotated, 3 x 10 MB) and would keep the links with tokens. In `prod` every line is a JSON object (with `requestId`); with `dev` or no profile they stay readable text. Docker rotates each service's logs (3 files x 10 MB).

### Error reporting with Sentry (T27b, D-043)

The backend reports **unexpected errors (HTTP 5xx)** to Sentry cloud (EU region, free plan). It is off by default: with `SENTRY_DSN` empty or unset there is no Sentry client, no thread and no filter. Set in the server environment (`/etc/asaltamontes.env` on the VPS, the `.env` of the Pi):

- `SENTRY_DSN`: DSN of the backend project (never in the repo).
- `SENTRY_ENVIRONMENT`: `production` on the VPS, `staging` on the Pi (a runtime variable, not the Spring profile: both run `prod`).
- The `release` is `APP_VERSION` (the `vX.Y.Z` of the image; `local` for a local build). Nothing to set.

What goes out: the exception type, the stack, release and environment. Never: headers, cookies, request body, query or URL, user, IP, extras, breadcrumbs, or the message of any exception (it may quote a username or a token; only the exception type and the stack go out; see `SentryEventScrubber`). No tracing. 4xx (not found, validation, forbidden, domain errors) are never reported. Create an alert rule "new issue" by email in the Sentry web.

#### Frontend (T27c)

The browser reports **errors that break the app** (a render error caught by the root `ErrorBoundary`, unhandled errors and rejections). Off by default, and the same image serves the Pi and the VPS: nginx writes `/config.js` at start from the environment of the `frontend` container.

- `SENTRY_FRONTEND_DSN`: DSN of the **frontend** project (a second Sentry project, EU region). Empty or invalid = off: the app makes no request to Sentry and does not even download the SDK chunk.
- `SENTRY_ENVIRONMENT`: the same variable as the backend (`production` on the VPS, `staging` on the Pi). The release is `APP_VERSION`.
- What goes out: the error type, its stack, release and environment. Never the message, the URL (with or without query), user, cookies, headers, breadcrumbs (clicks, requests, navigation), extras or contexts. No identity at all: users have no `public_id` yet, so nothing identifies her. No Replay, no tracing.
- In both Sentry projects enable **Prevent Storing of IP Addresses** and Data Scrubbing (the request to Sentry carries her IP and User-Agent even if the SDK sends no user).
- Errors whose stack has no frame of our own bundles (browser extensions, injected scripts) are dropped, and file names that are not ours are redacted.
- CSP: the app does not set a Content-Security-Policy on its pages today (only `default-src 'none'; sandbox` on `/media/`). If one is added, `connect-src` needs `https://*.ingest.de.sentry.io` (no tunnel through nginx, D-043).
- **Source maps (optional):** with the GitHub secret `SENTRY_AUTH_TOKEN` (org token with release and source map permission) and the repository variables `SENTRY_ORG` and `SENTRY_PROJECT_FRONTEND`, `images.yml` uploads them to Sentry while it builds the `frontend` image of a release (BuildKit secret; never on pull requests). They are deleted before the final stage, so they are not in the image, and nginx answers 404 to any `*.map`. Without the secret the build is the same as before and stacks stay minified.

### Deleting an account (T24c)

`POST /api/users/me/deletion` (password, or a fresh Google code for Google-only accounts) deactivates and hides the account at once and revokes its sessions. **14 days later** the hourly job `AccountPurgeJob` anonymises it for good (the grace period is `asaltamontes.account-deletion.grace-period`, default `14d`; `purge-batch-size`, default 20 accounts per run). Logging in before that date cancels the deletion. The purge keeps an anonymous row in `users` so that the messages, events and communities of other people stay consistent; see `docs/ai/tasks/T24-account-lifecycle.md`.

### Email (T24a)

The backend sends emails (for now the "verify your email" link) through any SMTP server, configured with `MAIL_*` in the `.env` (see `.env.example`). **With `MAIL_HOST` empty (the default) nothing is sent.** Only the subject of each email is logged; to also see its body, links included (so the demo works without a provider), set `MAIL_LOG_BODY=true` (`docker compose logs backend | grep -A8 "email NOT sent"`). Since T24b those links include password-reset ones, which log in as anyone: use `MAIL_LOG_BODY=true` only on a private server (BUG-084).

Abuse limits (BUG-084): each destination address gets at most 3 account emails per hour and 6 per day (`asaltamontes.rate-limit.emails-per-address-per-hour|day`). On top of that, verification and email-change emails (not password reset, which is never blocked by these caps) have a cap per client IP and day (`EMAILS_PER_IP_PER_DAY`, default `20`; the /64 for IPv6) and a cap for the whole app per day (`EMAILS_GLOBAL_PER_DAY`, default `500`) to protect the sending domain's reputation and the provider's quota. Registration (anonymous) can only use the global cap up to `500 - 100`: `asaltamontes.rate-limit.emails-global-reserved-for-users-per-day` (100) stays for logged-in users (resend, email change), so someone draining the anonymous part cannot stop them. Over a limit the email is simply not sent, the answer is the usual one (only the per-address cap of an email change says "too many emails to that address") and the log gets one WARN per day when a global cap is reached. The counters live in memory and reset when the backend restarts.

Client IP behind the proxy: in `prod` Tomcat takes `request.getRemoteAddr()` from `X-Forwarded-For` only when the peer matches `TRUSTED_PROXIES` (regex; default loopback and private ranges). Narrow it to the nginx container's address if you pin one.

Setting up [Resend](https://resend.com) (free plan, sends through SMTP):

1. Create an account and add your domain in *Domains*. Resend shows the DNS records to create at your registrar (SPF `TXT`, DKIM `TXT`/`CNAME` and optionally DMARC); wait until the domain shows *Verified*. Without a verified domain Resend only delivers to your own address.
2. In *API Keys* create a key with the *Sending access* permission for that domain.
3. In the `.env` (and `/etc/github-runner.env` on the server): `MAIL_HOST=smtp.resend.com`, `MAIL_PORT=587`, `MAIL_USER=resend`, `MAIL_PASSWORD=<the API key>`, `MAIL_FROM=Asaltamontes Female <hola@yourdomain.com>` (an address of the verified domain) and `APP_BASE_URL=<the public URL of the app>` (e.g. `https://app.example.com`), which the links use.
4. Redeploy. Registering a user should now deliver the email.

`VERIFICATION_ENFORCE` (default `false`): when `true`, accounts with an unverified email cannot create communities or events, publish, or open new chats (they get `403` with `code: EMAIL_NOT_VERIFIED`). Turn it on only once emails really arrive, or nobody could verify. Google accounts are verified on creation. Existing accounts stay unverified until they use the link ("Resend" in the banner / `POST /api/users/me/verification-email`).

`REGISTRATION_MODE` (the application defaults to `INVITE_ONLY`, fail-closed, but `docker-compose.yml` defaults to `OPEN` until T25b, because the register form has no code field yet: **switch the server to `INVITE_ONLY` when T25b is deployed**; `OPEN` also in the `dev` profile and in tests): `INVITE_ONLY` only creates accounts (`POST /auth/register`, and `POST /auth/google` for an email without account) with a valid invitation code; `OPEN` asks for none. Existing accounts always log in. Codes are created by an ADMIN with `POST /api/admin/invites` (`maxUses`, `expiresInDays`, `note`); the plain code (10 characters) is returned only once, and the database keeps just its hash. Until the panel UI exists (T25b), create them with the API using the access token of an ADMIN. The public `GET /auth/registration-mode` tells the front which mode is on. **With `INVITE_ONLY` the current register form (no code field) cannot create accounts until T25b ships.**

**Legal texts (T25c, DRAFT pending legal review):** the pages `/legal/terminos|privacidad|cookies|normas` live in `frontend/src/features/legal/legalDocuments.js`. Sign-up (form and Google) must send `acceptedTermsVersion` equal to `asaltamontes.legal.terms-version` (`application.properties`); the account stores `users.terms_version` and `terms_accepted_at`. When any text changes, raise `TERMS_VERSION` in the front **and** `asaltamontes.legal.terms-version` in the backend together. Before the first invitation: replace the pending contact email in that file and have the texts reviewed, then remove the draft mark in `LegalPage.jsx` (with Yago's OK).

`VERIFICATION_REQUEST_COOLDOWN_DAYS` (default `30`): days an owner must wait to ask again for the community "Verificada" seal after a rejection (T33). The daily limit of requests per user (`asaltamontes.rate-limit.verification-requests-per-day`, 3) is a property, like the other per-user limits.

### Push notifications (T42b)
The backend sends Web Push (standard, VAPID, payload encrypted per RFC 8291) straight to the browser's push service, without third-party services in between. It is **off** unless both keys are set; without them the app starts and works as always (the log says "Web Push is off"). Generate the key pair once (needs only `openssl`, `tail` and `basenc`) and keep the private key out of the repository:
```bash
openssl ecparam -name prime256v1 -genkey -noout -out vapid.pem
echo "WEB_PUSH_VAPID_PRIVATE_KEY=$(openssl ec -in vapid.pem -outform DER 2>/dev/null | tail -c +8 | head -c 32 | basenc --base64url -w0 | tr -d '=')"
echo "WEB_PUSH_VAPID_PUBLIC_KEY=$(openssl ec -in vapid.pem -pubout -outform DER 2>/dev/null | tail -c 65 | basenc --base64url -w0 | tr -d '=')"
shred -u vapid.pem   # the keys are now only in the two lines above
```
(`npx web-push generate-vapid-keys` gives an equivalent pair.) Put both lines in the server's variables file together with `WEB_PUSH_SUBJECT=mailto:<contact of the association>`. **Do not change the keys once users have subscribed**: their subscriptions are tied to the public key and stop working (they would have to subscribe again). If only one of the two keys is set, or they are not a pair, or the subject is not a `mailto:`/`https:` URL, the backend refuses to start and says why (never printing a key). Who is notified: the recipients of the notifications of T18 (respecting their preferences and blocks) and the members of a chat when a message is sent, except its author, anyone with a block either way, accounts waiting for deletion or suspended, and anyone with the app open (an active WebSocket session; this check is per instance, so it assumes a single backend, D-007). In community chats, at most one push per person and chat every 5 minutes. A subscription that the push service reports as gone (404/410) is deleted. Metrics: `asaltamontes.push.sent`, `asaltamontes.push.failed` and `asaltamontes.push.devices.removed` (tags `channel`, `status` = HTTP status of the push service or 0, `host` = the push-service domain, never the endpoint) and `asaltamontes.push.skipped` (tag `reason`: `presence`, `prefs`, `throttle`, `no_devices`, `disabled`: a push suppressed on purpose, so it is not mistaken for a failure; T49c). Each delivery logs one line `Web Push result=DELIVERED|GONE|FAILED status=<n> host=<service> type=<chat|notification|test> [reason=<up to 200 chars from the push service>]`; the logs never include endpoints, keys, users or message text. `POST /api/push/devices/{publicId}/test` sends a fixed test notice to one of the caller's own devices (404 otherwise, 3 per minute per user, `ASALTAMONTES_RATE_LIMIT_PUSH_TESTS_PER_MINUTE`) and returns the real outcome. `WEB_PUSH_SUBJECT` must look like `mailto:name@domain.tld` or an `https:` URL, and a placeholder domain (example.com, .test...) starts with a warning: Apple may reject it.

### Web Push in the PWA (T42c)
The browser side of the notifications. `frontend/public/push-sw.js` holds the `push` and `notificationclick` handlers; `sw.js` loads it with `importScripts` (`pwa.config.js`) and nginx serves it always revalidated, like `sw.js`. It adds **no caching** (T26b still holds) and the kill switch (`PWA_KILL_SWITCH=true`) still removes the whole worker. The public VAPID key reaches the app through `GET /api/push/web-config` (`{ enabled, publicKey }`, authenticated; `enabled=false` when the server has no keys: the app then offers nothing). The permission is asked only after a tap on «Activar avisos» (card on Inicio); on iPhone only with the app added to the home screen from Safari (iOS 16.4 or later), where the card teaches how to install it. Logging out removes the device first (`POST /api/push/devices/unregister`) and then the browser subscription, so the next person on a shared device is not subscribed without asking. To try it on a phone you need HTTPS (T07c); push services do not deliver to plain `http://` origins other than `localhost`.

### Demo data (seed)

Fictional data for local work, the test stack or a demo (T02b): 24 users, 6 communities with members, follows, private chats and a group chat. No real personal data.

- Enable the `seed` profile next to the usual one: `SPRING_PROFILES_ACTIVE=prod,seed` (or `dev,seed`) in the `.env`, then start the backend. It runs once at startup and logs `Seed: created …`.
- Login: **`demo` / `Montana-2026`** (every seeded user has the same password; e.g. `lucia.trail`, `marta_monte`).
- Admin panel: **`admin_demo` / `Montana-2026-admin`** (a STAFF account, only `/admin`). Only with `ASALTAMONTES_SEED_STAFF=true` (off by default; put it in the test stack env file, `docker-compose.dev.yml` passes it through), and only on a database where every account is a seed one (email `@ejemplo.test`) and no other STAFF account is active: a real database never gets it, and the seed never suspends the server's STAFF account (`STAFF_ADMIN_USERNAME`). Created on every start, also on a database seeded before. On a shared stack set your own password with `ASALTAMONTES_SEED_STAFF_PASSWORD` (16 characters or more; the log then does not print it).
- It only seeds a database **without users**. To add the demo data to one that already has some (e.g. the test stack), also pass `-Dasaltamontes.seed.force=true` (`BACKEND_JAVA_OPTS=-Xms128m -Xmx512m -Dasaltamontes.seed.force=true`). If the `demo` user exists it does nothing, so restarting is safe.
- Reset the test stack database: `docker compose -p asaltamontes-dev down -v` (deletes its volumes), then `up` again with the `seed` profile.
- Never enable `seed` in production.

### 3\. Manual Development (Optional)

If you prefer to run services individually for debugging:

- **Backend:** Use VS Code's `F5` (Run and Debug) to load the `.env` file automatically via `launch.json`. Add `SPRING_PROFILES_ACTIVE=dev` (in `launch.json` or your `.env`) to get SQL logs and allow the Vite dev server origin.
- **Frontend:** Run `npm install` and `npm run dev` inside the `/frontend` folder.

## Project Structure

```text
asaltamontes/
├── backend/                # Spring Boot REST API (Dockerized)
│   ├── src/main/java/...   # Domain logic (Auth, Users, Communities)
│   ├── src/main/resources/ # Application properties & DB configurations
│   └── Dockerfile          # Backend container definition
├── frontend/               # React Single Page Application (SPA)
│   ├── src/                # React components, hooks, and views
│   ├── Dockerfile          # Frontend container definition
│   └── package.json        # Node dependencies
├── docs/                   # OpenAPI contracts & technical specs
├── docker-compose.yml      # Orchestration for all services
└── README.md               # Project overview (You are here)
```



## Documentation

For technical details and architecture of each part:

- **[Backend: installation & API](./backend/README.md)**
- **[Frontend: architecture & usage](./frontend/README.md)**
- **OpenAPI contract:** [docs/api-contract-v1.json](./docs/api-contract-v1.json).
- **Load tests (k6 scenarios in `load/`, synthetic seed in `scripts/seed/`, cleanup recipe):** [docs/ai/load-testing.md](./docs/ai/load-testing.md) (in Spanish). The seed is never run by the app or by CI; it is only piped by hand into `psql`.

## Contributing

We welcome contributions as we build this platform.

1. Fork the repository.
2. Create a feature branch (`git checkout -b feature/FeatureName`).
3. Commit your changes (`git commit -m 'feat: add FeatureName'`).
4. Push to the branch (`git push origin feature/FeatureName`).
5. Open a Pull Request.


---
*Last updated: May 2026*

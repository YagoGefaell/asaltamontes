
# Asaltamontes Backend - REST API & Real-Time Messaging

Backend REST API for the **Asaltamontes** platform. Built with **Java 21**, **Spring Boot 3.5**, and **PostgreSQL**, this API provides the foundation for user authentication, social networking, and high-performance real-time messaging.

## Table of Contents

- [About](#about)
- [Core Features](#core-features)
- [Architecture & Messaging Flow](#architecture--messaging-flow)
  - [1. Security Strategy](#1-security-strategy)
  - [2. Messaging Engine](#2-messaging-engine)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Installation & Running](#installation--running)
  - [1. Environment Configuration](#1-environment-configuration)
  - [2. Running with Docker (Recommended)](#2-running-with-docker-recommended)
  - [3. Local Development](#3-local-development)
  - [4. Tests](#4-tests)
  - [5. Database Migrations](#5-database-migrations)
- [API & WebSocket](#api--websocket)
- [Roadmap](#roadmap)

## About

Asaltamontes provides a secure and scalable foundation for a female-focused trail running community. It manages complex user relationships and real-time communication with a focus on data integrity and stateless security.

## Core Features

- **Stateless Authentication:** Dual-token strategy (JWT Access Token + HttpOnly Refresh Cookie).
- **Social Graph:** Robust follow/unfollow system and user profile management.
- **Scalable Messaging:** 1-to-1 and group-ready chat architecture using a 3-table schema.
- **Real-Time Communication:** Bi-directional messaging via WebSockets (STOMP).
- **Validation & Security:** Centralized exception handling and strict input validation.

## Architecture & Messaging Flow

### 1. Security Strategy

- **Access Token:** Short-lived, passed via `Authorization: Bearer` header.
- **Refresh Token:** Long-lived, delivered via `HttpOnly`, `Secure`, `SameSite=Strict` cookie for silent renewal.

### 2. Messaging Engine

The system uses a **Conversation-Participant-Message** pattern. This ensures:

- Fetching the "Inbox" (list of chats) is an $O(1)$ operation relative to the total number of messages.
- Support for group chats is native to the database schema.
- Unread message counters are tracked per participant for maximum performance.

## Tech Stack

- **Core:** Java 21 (LTS), Spring Boot 3.5.x
- **Security:** Spring Security, JJWT (JSON Web Tokens)
- **Messaging:** Spring WebSocket, STOMP Protocol
- **Persistence:** Spring Data JPA, Hibernate 6, PostgreSQL 15
- **Tooling:** Lombok, Maven, Docker & Docker Compose
- **Environment:** Spring Dotenv for secure variable management


## Project Structure

```text
backend/
├── src/main/java/.../asaltamontes/
│   ├── auth/                  # JWT logic, Login/Register controllers
│   ├── user/                  # Social Graph and Profile management
│   ├── message/               # Messaging domain
│   │   ├── domain/            # Entities: Conversation, Participant, Message
│   │   ├── dto/               # Immutable Java Records (PrivateMessage, ChatSummary)
│   │   ├── repository/        # Optimized JPQL for chat threading
│   │   └── controller/        # WebSocket handlers (@MessageMapping)
│   ├── infrastructure/        # WebSocketConfig, Security Filters, Global CORS
│   └── common/                # Global Exception Handlers & Constants
├── Dockerfile                 # Optimized multi-stage build
└── .env.example               # Environment template
```


## Installation & Running

### 1. Environment Configuration

Create a `.env` file in the root directory:

```env
DATABASE_URL=jdbc:postgresql://db:5432/asaltamontes
DATABASE_USERNAME=postgres
DATABASE_PASSWORD=your_secure_password
JWT_SECRET=your_minimum_32_characters_secret_key
JWT_EXPIRATION_MS=900000
JWT_REFRESH_EXPIRATION_MS=604800000
CORS_ALLOWED_ORIGINS=http://localhost,http://127.0.0.1
```

`CORS_ALLOWED_ORIGINS` is a comma-separated list of origins allowed to call the API **and to open the WebSocket**. Add any machine-specific origins (LAN IPs, browser extensions, etc.) to your local `.env` only — never hardcode them in source. With the `dev` profile the default already includes the Vite dev server (`http://localhost:5173`).

Optional variables (defaults in brackets):

| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` locally (SQL in logs, DEBUG), `prod` on the server (set by `docker-compose.yml`). With no profile the common config applies (no SQL logs). |
| `COOKIE_SECURE` [`false`] | Adds `Secure` to the refresh token cookie. Set to `true` only when the app is served over HTTPS. |
| `COOKIE_SAME_SITE` [`Strict`] | `SameSite` attribute of the refresh token cookie. |
| `DB_POOL_SIZE` [`10`] | Maximum connections in the Hikari pool. |

Health checks (public, no token): `GET /actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`. In `prod` they are served on the management port `8081` (not published, see the root README "Metrics and logs"), where `/actuator/prometheus` is also available. No other actuator endpoint is exposed.

Chat: messages are trimmed and limited to 2000 characters; groups to `asaltamontes.chat.max-group-size` participants (default 100). The STOMP `CONNECT` requires a valid access token.

Rate limiting (in memory, per minute): `POST /auth/login` 5 attempts per IP and 20 failed attempts per username (only failures count, so nobody can lock someone else out from a single IP; BUG-175), `/auth/register` 3 per IP, `/auth/refresh` 30 per IP → `429` with `Retry-After`. Tune with `asaltamontes.rate-limit.*` (`enabled`, `login-per-minute`, `login-failures-per-username-per-minute`, `register-per-minute`, `refresh-per-minute`); disabled in the `test` profile.

Per-user limits (in memory, same `429` + `Retry-After`; T18): `PATCH /api/events/{id}` 30 per hour (`event-edits-per-hour`), `POST /api/conversations/group` 10 per day (`groups-created-per-day`), `POST /api/conversations/{id}/participants` 60 per hour (`group-member-adds-per-hour`), `POST /api/users/follow/{username}` 100 per hour (`follows-per-hour`), `POST /api/posts` 20 per day (`posts-per-day`, T22a; in a community only its owner and moderators may post, anybody on her own profile: D-025), `PUT|DELETE /api/posts/{id}/like` 200 per hour (`post-likes-per-hour`, T22a2), `POST /api/posts/{id}/comments` 60 per hour (`post-comments-per-hour`, T22a2), all under `asaltamontes.rate-limit.*` (set via environment as `ASALTAMONTES_RATE_LIMIT_FOLLOWS_PER_HOUR`, etc.). After a rejected request to join a private community the user waits `asaltamontes.community.join-request-cooldown` (default `7d`; `0` disables it) before asking again (`429`).

The in-memory counters are bounded (BUG-176): at most 10 000 live windows per key family (the text before the second `:` of the key, e.g. `login:user`) and 200 000 in total; a new key over a cap is let through uncounted until expired windows are swept (logged as a warning). Keys longer than 200 characters are stored as a SHA-256 hash.

Every response carries an `X-Request-Id` header (the incoming one if valid, otherwise generated); the same id appears in every log line of that request.

### 2. Running with Docker (Recommended)

```bash
docker compose up --build
```

### 3. Local Development

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

### 4. Tests

```bash
./mvnw verify                          # unit tests (*Test) + integration tests (*IT)
./mvnw test -Dtest=<ClassName>Test     # a single unit test class
./mvnw verify -Dit.test=<ClassName>IT  # a single integration test class (plus the unit tests)
```

- Requires **Docker**: integration tests start a PostgreSQL 17 container with Testcontainers. No `.env` is needed; the `test` profile (`src/test/resources/application-test.properties`) provides fixed values.
- Integration tests extend `support/AbstractIntegrationTest` (shared container and Spring context) and create their own data with `TestDataFactory` (unique names, so tests never assume an empty database). `AuthTestHelper.bearer(user)` adds a valid access token to a MockMvc request.
- Scheduled maintenance jobs are disabled in the `test` profile (`SchedulingConfig`).
- CI runs `./mvnw verify` on every pull request.

### 5. Database Migrations

The schema is versioned with **Flyway** (`src/main/resources/db/migration`). Hibernate only validates the entities against it (`ddl-auto=validate`): if an entity and the schema disagree, the app refuses to start.

- New change → new file `V<next number>__short_description.sql` (e.g. `V2__add_events_table.sql`). One migration per pull request that changes the schema.
- **Never edit a migration that is already merged**: Flyway checks their checksums and the app would not start. Fix mistakes with a new migration.
- Name constraints and indexes explicitly (`pk_`, `fk_`, `uk_`, `ck_`, `idx_` prefixes, as in `V1__baseline.sql`).
- Test it on a database **with data**, not only on an empty one. `./mvnw verify` already runs every migration on an empty PostgreSQL (`FlywayMigrationIT`).
- `V1__baseline.sql` is the schema that Hibernate used to create. On a database that already had those tables, Flyway records V1 as applied without running it (`baseline-on-migrate`).

### 6. Public identifiers (D-021)

The `bigint` primary key of every table is **internal and never leaves the API**. A resource that the API, a URL or a WebSocket payload shows also has `public_id uuid` (version 7), and only that id goes out. To add one to a new entity:

1. Migration: `public_id uuid NOT NULL` plus a unique index `uk_<table>_public_id` (see `V9__public_ids.sql` for the backfill of existing rows).
2. The entity extends `PublicIdEntity` (assigns a UUID v7 from `UuidV7` when the object is created).
3. Repository: `Optional<X> findByPublicId(UUID)` (or a query returning the internal id). Controllers take `@PathVariable UUID` (a malformed id is a 400 for free), services translate it to the internal id once and keep working with it.
4. DTOs and STOMP payloads use `UUID id`, never `Long`. `PublicIdArchitectureTest` fails the build if a DTO has a `Long` field called `id` or `*Id`, or a controller takes a `Long` path variable or request parameter.

Users are addressed by `username`; communities by `slug` (and by their public UUID in join, leave, members and delete).

## API & WebSocket

The backend exposes REST endpoints and WebSocket channels for authentication, user management, and real-time messaging.

- See the [OpenAPI contract](../docs/api-contract-v1.json) for the full specification of endpoints, parameters, and responses.

### Main Example Endpoints

- `POST /api/auth/login` — Login and token issuance
- `GET /api/users/{username}` — Public user profile
- `POST /api/users/follow/{username}` — Follow user
- `PUT|DELETE /api/posts/{id}/like`, `GET|POST /api/posts/{id}/comments`, `DELETE /api/posts/{id}/comments/{commentId}`, `GET /api/explore/posts` — likes, comments and the Explore grid (T22a2; members like and comment, the muted only like, non-members only look; owner and moderators see and delete everything in their community through blocks: D-026)
- `GET /api/messages/chats` — List active conversations

### WebSocket (STOMP)

- `/app/chat.private` — Send private message
- `/user/queue/messages` — Receive private messages
- `/topic/**` — Public/group announcements

## Roadmap

- [ ] **Push Notifications:** Firebase Cloud Messaging for offline alerts.
- [ ] **Media Support:** Image and GPX file sharing in chats.
- [ ] **Events Module:** "Meetups" module (trail running events).

---
*Last updated: May 2026*

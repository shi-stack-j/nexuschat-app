<div align="center">

# NexusChat

**A full-stack real-time messaging platform built with Spring Boot, React, WebSockets (STOMP), and TiDB Cloud / MySQL.**

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.6-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black)](https://react.dev/)
[![Vite](https://img.shields.io/badge/Vite-8-646CFF?style=flat-square&logo=vite&logoColor=white)](https://vite.dev/)
[![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-4-06B6D4?style=flat-square&logo=tailwindcss&logoColor=white)](https://tailwindcss.com/)
[![TiDB Cloud](https://img.shields.io/badge/Database-TiDB%20Cloud%20%2F%20MySQL%208-4479A1?style=flat-square&logo=mysql&logoColor=white)](https://www.pingcap.com/tidb-cloud/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](LICENSE)

[Live Demo](#live-demo) · [Features](#key-features) · [Architecture](#system-architecture) · [API Overview](#api-and-backend-overview) · [Local Setup](#local-installation-and-setup) · [Deployment](#production-deployment)

</div>

---

NexusChat is a secure, one-on-one real-time chat application designed with production security practices, stateless JWT authentication across both REST and WebSocket connections, TOTP two-factor enrollment with one-time recovery codes, cursor-paginated chat history, and cloud-ready deployment on Cloudflare Pages, Render, and TiDB Cloud.

---

## Live Demo

| Component | URL |
| :--- | :--- |
| **Frontend (Cloudflare Pages)** | https://nexuschat-app.pages.dev/ |
| **Backend API (Render)** | https://nexuschat-backend-1h6n.onrender.com |
| **Backend Health Check** | https://nexuschat-backend-1h6n.onrender.com/chat-app/v1/actuator/health |
| **GitHub Repository** | https://github.com/shi-stack-j/nexuschat-app |

> **Note:** The backend runs on Render's Free tier and automatically spins down after 15 minutes of inactivity. The first request or WebSocket connection after sleep may take ~30–60 seconds while the container wakes up. The frontend STOMP client reconnects automatically every 5 seconds.

---

## Project Overview

NexusChat is structured as a monorepo containing a Spring Boot 4 backend (`chat-bakend/chat-bakend`) and a React 19 + Vite frontend (`chat-frontend`).

Core engineering goals implemented in the codebase:

- **Authenticated real-time messaging** over STOMP/SockJS with a REST fallback endpoint.
- **Account security without paid OTP services** using Google Authenticator-compatible TOTP (RFC 6238), AES-256-GCM secret encryption at rest, replay protection, and hashed single-use recovery codes.
- **Consistent backend authorization and IDOR protection** across conversations, messages, reactions, visibility controls, blocking, and WebSocket subscriptions.
- **Ordered, post-commit notification dispatch** via a bounded per-conversation serial executor (`ConversationSerialExecutor`).
- **Environment-driven configuration** with no hardcoded fallback credentials and automatic fresh-database bootstrapping prior to Hibernate `ddl-auto=validate`.

---

## Key Features

### Authentication & Account Security
- **User registration** with User ID validation (4–20 chars, alphanumeric/underscore), normalized email uniqueness, Indian mobile number parsing and E.164 normalization via Google `libphonenumber`, and BCrypt password hashing (cost factor 12).
- **Mandatory TOTP enrollment** during new registration (QR code + manual setup key); accounts remain `PENDING_TOTP` until verified.
- **One-time recovery codes** (10+ cryptographically random codes, stored as HMAC-SHA256 hashes, displayed once, consumed atomically, and regenerable after fresh TOTP verification).
- **Existing-user TOTP enrollment** flow from the Account Security modal.
- **Password change** (authenticated, requires current password + fresh TOTP code, increments `token_version` to invalidate existing JWTs).
- **Self-service password reset** without email or SMS OTP (requires User ID or email + fresh TOTP code or unused recovery code, with anti-enumeration responses and rate limiting).
- **Stateless JWT authentication** for both REST APIs and WebSocket `CONNECT` frames, with `purpose` claim separation (`ACCESS` vs. `TOTP_ENROLLMENT`) and `tv` (token version) revocation support.
- **Route guards** on the frontend (`INITIALIZING` / `AUTHENTICATED` / `UNAUTHENTICATED` state model) preventing authenticated users from accessing guest-only pages (`/`, `/login`, `/signup`, `/register`, `/forgot-password`) and protecting `/chat`.

### Real-Time Messaging & Conversations
- **Bidirectional 1-on-1 messaging** over STOMP/SockJS with REST fallback (`POST /messages/send/message`).
- **Three-state message delivery tracking** (`SENT` → `DELIVERED` → `READ`) with real-time delivery and read receipt notifications.
- **Online / offline presence** tracking with `last_seen_at` persistence in `online_presence_en`.
- **Typing indicators** scoped to active conversations.
- **Message editing and deletion** (`PUT /messages/edit`, delete for everyone within window, delete for me).
- **Emoji message reactions** (add/update and remove) with real-time sync.
- **Conversation management** including get-or-create, paginated conversation summaries with unread counts, cursor-based message history pagination, and per-user clear chat.
- **User blocking and unblocking** enforced on message delivery and conversation interactions.
- **WebSocket auto-reconnection** (`5s` reconnect delay), duplicate subscription cleanup, optimistic UI rendering, and client-side message deduplication.

### UI & Developer Experience
- Responsive layout with dark/light theme support, skeleton loaders, user avatars (DiceBear fallback), search/filter in the conversation list, and deduplicated toast notifications (`react-hot-toast`).
- Centralized backend exception handling (`@RestControllerAdvice`) returning sanitized JSON errors (`timestamp`, `status`, `error`, `message`, `path`) with `DispatcherType.ERROR` permitted in Spring Security.

### Media Uploads (Foundation / In Progress)
- Cloudinary configuration (`CloudinaryConfig`), `media_en` database table, `MediaRepo`, and `MediaValidator` (Apache Tika MIME validation, 50 MB validator cap) are implemented.
- **Current limitation:** `MediaSer.uploadFile()` and `CloudinaryMediaStorageSer` are currently scaffolding beans without an exposed REST upload endpoint. `CLOUDINARY_*` environment variables are still required at backend startup.

---

## Technology Stack

### Backend
| Technology | Version / Role |
| :--- | :--- |
| Java | `21` (Eclipse Temurin in Docker) |
| Spring Boot | `4.0.6` (`webmvc`, `security`, `data-jpa`, `validation`, `websocket`, `actuator`) |
| Hibernate ORM | `7.2.12.Final` (`ddl-auto=validate`, `open-in-view=false`) |
| HikariCP | `7.0.2` connection pool |
| Database Driver | `mysql-connector-j` `9.7.0` (MySQL 8 / TiDB Cloud TLS) |
| JWT | `jjwt` `0.12.7` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) |
| Password Hashing | Spring Security `BCryptPasswordEncoder(12)` |
| TOTP & QR | `dev.samstevens.totp` `1.7.1` (RFC 6238, HMAC-SHA1, 6-digit, 30s) |
| Phone Validation | `com.googlecode.libphonenumber` `8.13.52` |
| File / Emoji Validation | Apache Tika `3.3.2`, ICU4J `78.1` |
| Cloud Storage SDK | `cloudinary-http44` `1.39.0` |
| Build Tool | Maven (Wrapper `3.9.16`) |

### Frontend
| Technology | Version / Role |
| :--- | :--- |
| React | `19.2.6` |
| Vite | `8.0.12` (build tool & dev proxy) |
| Redux Toolkit / React Redux | `2.12.0` / `9.3.0` |
| React Router | `7.17.0` |
| Tailwind CSS | `4.3.0` (`@tailwindcss/vite`) |
| WebSocket Client | `@stomp/stompjs` `7.3.0` + `sockjs-client` `1.6.1` |
| Notifications | `react-hot-toast` `2.6.0` |
| Linting / Testing | ESLint `10.3.0`, Node.js built-in test runner (`node --test`) |

### Infrastructure
| Layer | Service |
| :--- | :--- |
| Frontend Hosting | Cloudflare Pages (static SPA with `public/_redirects`) |
| Backend Hosting | Render (Docker Web Service, Free tier) |
| Database | TiDB Cloud Starter (MySQL-compatible, TLS `VERIFY_IDENTITY`) |
| Media Storage | Cloudinary (configured via SDK; upload endpoint in progress) |

---

## System Architecture

```mermaid
flowchart LR
    Browser["Browser (React 19 SPA)"]
    Pages["Cloudflare Pages (Static Dist + SPA Fallback)"]
    Render["Render Web Service (Docker · Java 21 · Spring Boot 4.0.6)"]
    TiDB[("TiDB Cloud Starter (MySQL-compatible · TLSv1.3)")]
    Cloud["Cloudinary (Configured Media SDK)"]

    Browser -- "HTTPS (Static Assets & SPA Routes)" --> Pages
    Browser -- "HTTPS REST (/chat-app/v1/**) + Bearer JWT" --> Render
    Browser -- "WSS / SockJS + STOMP (/ws-sockjs, /ws)" --> Render
    Render -- "JDBC + HikariCP (sslMode=VERIFY_IDENTITY)" --> TiDB
    Render -. "HTTPS (SDK configured; upload API pending)" .-> Cloud
```

---

## Project Directory Structure

```text
chat-application/
├── LICENSE                                  # MIT License
├── README.md                                # Project documentation
├── .gitignore                               # Root Git ignore rules
├── chat-bakend/
│   └── chat-bakend/
│       ├── Dockerfile                       # Multi-stage Java 21 production container
│       ├── .dockerignore                    # Excludes secrets, target/, logs, IDE files
│       ├── .env.example                     # Backend environment variable template (44 keys)
│       ├── .gitignore
│       ├── pom.xml                          # Maven dependencies & packaging config
│       ├── mvnw / mvnw.cmd                  # Maven wrapper scripts
│       ├── sql/
│       │   ├── init-schema.sql              # Fresh MySQL 8 / TiDB schema bootstrap (11 tables)
│       │   └── migrations/
│       │       └── V2__auth_security_upgrade.sql # Legacy upgrade script (not run on fresh DB)
│       └── src/
│           ├── main/
│           │   ├── resources/
│           │   │   └── application.properties    # Env-var mapped defaults (no secrets)
│           │   └── java/com/shiv/chat_bakend/
│           │       ├── ChatBakendApplication.java
│           │       ├── configuration/       # Security, CORS, WebSocket, DB init, Cloudinary, Async
│           │       ├── controller/          # REST & STOMP controllers (11 files)
│           │       ├── dto/                 # Request/response/error DTOs
│           │       ├── enums/               # AccountStatus, MediaType, MessageType, WS events
│           │       ├── evenentPayloads/     # Application event payload classes
│           │       ├── event/               # Message lifecycle events (sent/delivered/read/edit/delete)
│           │       ├── exception/           # GlobalExceptionHandler & custom exceptions
│           │       ├── listeners/           # Block, unblock, reaction event listeners
│           │       ├── mapper/              # Entity-to-DTO mappers
│           │       ├── model/               # JPA entities (11 tables) & session model
│           │       ├── projection/          # JPA query projections
│           │       ├── repository/          # Spring Data JPA repositories + in-memory OnlineRepo
│           │       ├── security/            # JwtService, JwtFilter, JwtChannelInterceptor, PasswordPolicyValidator
│           │       ├── service/             # Auth, account security, TOTP, messaging, presence, executor
│           │       └── validation/          # MediaValidator (Apache Tika)
│           └── test/java/com/shiv/chat_bakend/
│               ├── ChatBakendApplicationTests.java
│               ├── configuration/           # CORS/JWT filter & DB initializer tests
│               ├── controller/              # REST fallback message send tests
│               ├── exception/               # GlobalExceptionHandler tests
│               ├── security/                # Auth exceptions, IDOR/authz, JWT token-version tests
│               └── service/                 # Account security, TOTP, phone, executor, pagination, notification tests
└── chat-frontend/
    ├── .env.example                         # Frontend Vite env template
    ├── index.html                           # App metadata & favicon
    ├── package.json
    ├── vite.config.js                       # Vite config & /chat-app/v1 dev proxy
    ├── public/
    │   ├── _redirects                       # Cloudflare Pages / Netlify SPA rewrite rule
    │   └── favicon.svg                      # NexusChat brand icon
    └── src/
        ├── app/store.js                     # Redux Toolkit store
        ├── components/                      # Chat UI, auth/TOTP/recovery modals, UI primitives
        ├── context/                         # ChatContext state & actions
        ├── features/                        # Redux slices (auth, chat, ui, websocket)
        ├── hooks/                           # useChat hook
        ├── layouts/                         # AppLayout, Sidebar
        ├── pages/                           # LandingPage, ChatPage, NotFoundPage
        ├── routes/                          # AppRoutes (ProtectedRoute, GuestRoute)
        ├── services/                        # apiClient, auth, accountSecurity, chat, conversation, message, reaction, user
        └── utils/                           # apiError, authValidation, jwtUtils, routeGuards, toastHelper (+ unit tests)
```

---

## Backend Architecture

- **Layered Spring Boot structure:** Controllers handle routing and Bean Validation (`@Valid`), services hold business logic and transactional boundaries, repositories handle JPA queries and projections, and mappers convert entities to DTOs.
- **Post-commit ordered notifications:** Message lifecycle events (`MessageSentEvent`, `MessageDeliveredEvent`, `MessageReadEvent`, `MessageEditedEvent`, `MessageDeletedEvent`) are dispatched through `ConversationSerialExecutor`, a bounded per-conversation worker queue that preserves message notification order per conversation.
- **Schema initialization:** `DatabaseSchemaInitializer` runs strictly before Hibernate `entityManagerFactory` (`dependsOn`). If the target database has `0` user tables and `DB_INIT_SCHEMA_ENABLED=true`, it executes `classpath:sql/init-schema.sql`; if tables already exist, it skips safely. Hibernate always runs `ddl-auto=validate`.
- **Operational hardening:**
  - `server.forward-headers-strategy=framework` for TLS-terminating proxies.
  - `server.shutdown=graceful` with configurable `SHUTDOWN_TIMEOUT` (`20s`).
  - `server.port=${PORT:8080}` for container/PaaS platforms.
  - Spring Boot Actuator exposes **only** `health` (`show-details=never`, readiness and liveness probes enabled).
  - Single validated `ALLOWED_ORIGINS` list shared across REST CORS, Spring Security preflight handling, and WebSocket endpoints (no wildcards with credentials).

---

## Frontend Architecture

- **Routing (`AppRoutes.jsx`):**
  - Guest-only routes (redirect logged-in users to `/chat`): `/`, `/login`, `/signup`, `/register`, `/forgot-password`.
  - Authenticated route: `/chat`.
  - Fallback route: `*` (`NotFoundPage`).
- **Auth state model:** `INITIALIZING` → verifies stored unexpired `ACCESS` JWT via `GET /user/current/user` before rendering redirects → `AUTHENTICATED` or `UNAUTHENTICATED`.
- **State management:** Redux Toolkit slices (`auth`, `chat`, `ui`, `websocket`) paired with `ChatContext` for active conversation orchestration and message operations.
- **API & error handling:** `apiClient.js` injects `Authorization: Bearer <token>`, clears auth state on `401`, and passes errors through `apiError.js` to extract meaningful backend validation/conflict messages without exposing SQL or stack traces. Duplicate toasts are suppressed by `toastHelper.js`.

---

## Database Design / Database Information

The schema is defined in [`chat-bakend/chat-bakend/sql/init-schema.sql`](chat-bakend/chat-bakend/sql/init-schema.sql) (`utf8mb4` / `utf8mb4_unicode_ci`, MySQL 8.0+ / TiDB Cloud compatible) and consists of **11 tables**, **11 primary keys**, **18 foreign keys**, and **10 unique constraints**:

| Table | Purpose | Key Constraints / Indexes |
| :--- | :--- | :--- |
| `user_en` | User accounts, normalized email & phone, account status, BCrypt password hash, `token_version`, encrypted TOTP secret, `last_used_totp_step` | `uk_user_en_user_id`, `uk_user_en_email`, `uk_user_en_phone_number` |
| `recovery_codes` | Hashed single-use account recovery codes | `idx_recovery_user_used`, `idx_recovery_user_hash`, FK → `user_en` |
| `conversation_en` | 1-on-1 conversations | `uk_conversation_user_pair`, `idx_conversation_updated` |
| `messages` | Message records, edit/delete flags, timestamps | `idx_message_conv_sent_id`, FKs → `conversation_en`, `user_en` |
| `message_delivery` | Per-recipient delivery/read status (`SENT`, `DELIVERED`, `READ`, `BLOCKED`) | `idx_delivery_user_status`, `idx_delivery_msg_user_status` |
| `conversation_visibility_en` | Per-user chat clear timestamps | `uk_conversation_user` |
| `message_visibility_en` | Per-user "delete for me" records | `uk_message_user` |
| `message_reaction_en` | One emoji reaction per user per message | `uk_message_reaction_user`, `idx_reaction_user` |
| `online_presence_en` | Persisted `last_seen_at` timestamp per user | `uk_online_presence_user` |
| `user_blocks` | Directed user block pairs | `uk_blocker_blocked`, `idx_blocked` |
| `media_en` | Metadata table for future media attachments | `uk_media_en_storage_key` |

- **Production database:** TiDB Cloud Starter (`8.0.11-TiDB-v8.5.3-serverless`) with `sslMode=VERIFY_IDENTITY` and `readOnlyPropagatesToServer=false` (prevents TiDB Error `1235` on Spring `@Transactional(readOnly = true)` methods).
- **Existing DB upgrades:** `sql/migrations/V2__auth_security_upgrade.sql` is preserved in the repo for upgrading legacy pre-v2 MySQL databases and is excluded from the packaged JAR and Docker image.

---

## Authentication and Security

- **Passwords:** Minimum 4 characters with uppercase, lowercase, digit, and special-character requirements, outer-whitespace rejection, and confirmation matching. Hashed with `BCryptPasswordEncoder(12)`.
- **JWT:** HS256+ signed with `JWT_SECRET_KEY` (Base64, ≥ 256-bit). Default lifetime is `20m`. Tokens carry `purpose` (`ACCESS` vs. `TOTP_ENROLLMENT`) and `tv` (token version) claims; password changes and resets bump `token_version` to revoke older tokens immediately.
- **TOTP (RFC 6238):** 6-digit codes, 30-second step, HMAC-SHA1, configurable drift tolerance (`TOTP_ALLOWED_DRIFT_STEPS=1`). Secrets are encrypted at rest with AES-256-GCM (`TOTP_ENCRYPTION_KEY`) and protected against replay attacks via `last_used_totp_step`.
- **Recovery codes:** Stored only as domain-separated HMAC-SHA256 hashes and consumed atomically on reset.
- **Phone validation:** Parsed and normalized to E.164 via Google `libphonenumber` (default region `IN`). *Note:* validation verifies numbering-plan plausibility only — email and phone ownership are **not** verified (no email/SMS OTP is sent).
- **Access control & IDOR protection:** Conversation/message ownership is enforced server-side on REST endpoints (including `TestCon`) and WebSocket `SUBSCRIBE`/`SEND` frames.
- **Error handling & logging hygiene:** `GlobalExceptionHandler` sanitizes all error responses; `JwtFilter` rejects invalid/malformed tokens cleanly without masking server errors; raw JWTs, passwords, TOTP secrets, and recovery codes are not logged by backend or frontend services.
- **Rate limiting:** Bounded in-memory sliding-window limiter (`RateLimiterService`) protects registration, TOTP confirmation, and password reset endpoints. *(Single-instance only; use Redis or an API gateway for multi-instance deployments.)*

---

## Real-Time Communication (WebSocket / STOMP)

- **Endpoints:**
  - `/chat-app/v1/ws-sockjs` (SockJS transport with fallback)
  - `/chat-app/v1/ws` (native WebSocket)
- **Authentication:** `JwtChannelInterceptor` validates `Authorization: Bearer <jwt>` on STOMP `CONNECT` and requires an authenticated principal on `SEND` and `SUBSCRIBE`.
- **Origin validation:** Both endpoints enforce the exact origins defined in `ALLOWED_ORIGINS`.
- **Allowed client subscriptions (allowlisted):**
  - `/user/queue/messages`
  - `/user/queue/notifications`
  - `/user/queue/notification`
- **Client → Server destinations (`/app` prefix):**
  - `/app/chat` — send message
  - `/app/chat.deliveryAck` — delivery receipt acknowledgment
  - `/app/chat.readAck` — read receipt acknowledgment
  - `/app/chat.typingAck` — typing status indicator

---

## API and Backend Overview

All REST endpoints are prefixed with `/chat-app/v1`.

### Authentication & Account Security
| Method | Endpoint | Auth | Description |
| :--- | :--- | :---: | :--- |
| `POST` | `/auth/register` | Public | Initialize registration & return pending TOTP enrollment data |
| `POST` | `/auth/totp/confirm` | Enrollment token | Verify initial TOTP code, activate account, return recovery codes once |
| `POST` | `/auth/login` | Public | Authenticate with User ID/email & password; returns JWT |
| `POST` | `/auth/password-reset/initiate` | Public | Start forgot-password flow (anti-enumeration response) |
| `POST` | `/auth/password-reset/complete` | Public | Reset password using fresh TOTP code or single-use recovery code |
| `GET` | `/auth/health` | Public | Lightweight plain-text server check |
| `GET` | `/account/security/status` | JWT | Fetch current user's TOTP/phone security status |
| `POST` | `/account/security/totp/enroll` | JWT | Start TOTP enrollment for an existing user |
| `POST` | `/account/security/totp/confirm` | JWT | Confirm existing-user TOTP enrollment & issue recovery codes |
| `POST` | `/account/security/password/change` | JWT | Change password (requires current password + fresh TOTP code) |
| `POST` | `/account/security/recovery-codes/regenerate` | JWT | Regenerate recovery codes (requires fresh TOTP code) |

### Users, Conversations, Messages & Reactions
| Method | Endpoint | Auth | Description |
| :--- | :--- | :---: | :--- |
| `GET` | `/user/get/{userId}` | JWT | Fetch user profile by User ID |
| `GET` | `/user/current/user` | JWT | Fetch authenticated user's profile |
| `POST` | `/conversation/create` | JWT | Get or create a 1-on-1 conversation |
| `GET` | `/conversation/get` | JWT | Fetch paginated conversations |
| `GET` | `/conversation/get/conversationSummary` | JWT | Fetch conversation summaries with last message & unread counts |
| `POST` | `/clearConversation/{conversationId}/clear` | JWT | Clear conversation history for the current user |
| `GET` | `/clearConversation/{conversationId}/clear` | JWT | Fetch clear timestamp info |
| `POST` | `/messages/get/latestMessages` | JWT | Fetch latest messages for a conversation |
| `POST` | `/messages/get/cursorMessages` | JWT | Fetch older messages via cursor pagination |
| `POST` | `/messages/send/message` | JWT | Send a message via REST fallback |
| `POST` | `/messages/mark/read` | JWT | Mark conversation messages as read |
| `POST` | `/messages/mark/delivered` | JWT | Mark pending messages as delivered |
| `GET` | `/messages/get/unreadCounts` | JWT | Get total unread count |
| `PUT` | `/messages/edit` | JWT | Edit a sent message |
| `DELETE` | `/messages/{messageId}/delete-for-everyone` | JWT | Delete a message for all participants |
| `DELETE` | `/delete-for-me` | JWT | Hide selected messages for the current user |
| `POST` | `/reactions/add-update` | JWT | Add or update an emoji reaction |
| `DELETE` | `/reactions/remove/{messageId}` | JWT | Remove the current user's reaction |
| `POST` | `/userBlock/{blockedUserId}` | JWT | Block a user |
| `DELETE` | `/userBlock/{blockedUserId}` | JWT | Unblock a user |

### Health Monitoring (Actuator)
| Method | Endpoint | Auth | Description |
| :--- | :--- | :---: | :--- |
| `GET` | `/actuator/health` | Public | Overall health status (`show-details=never`) |
| `GET` | `/actuator/health/readiness` | Public | Readiness probe (includes database check) |
| `GET` | `/actuator/health/liveness` | Public | Liveness probe |

---

## Environment Variables Configuration

Do **not** edit tracked `application.properties`. Local development loads `chat-bakend/chat-bakend/.env` via `spring.config.import=optional:file:.env[.properties]`. Both backend and frontend `.env` files are gitignored, and the backend `.env` is excluded from JARs and Docker images.

### Backend (`chat-bakend/chat-bakend/.env.example`)

| Variable | Required | Default | Purpose |
| :--- | :---: | :--- | :--- |
| `DB_URL` | **Yes** | — | JDBC URL (local MySQL or TiDB Cloud with `sslMode=VERIFY_IDENTITY&readOnlyPropagatesToServer=false`) |
| `DB_USERNAME` | **Yes** | — | Database username |
| `DB_PASSWORD` | **Yes** | — | Database password |
| `JWT_SECRET_KEY` | **Yes** | — | Base64-encoded HMAC signing key (≥ 256 bits) |
| `TOTP_ENCRYPTION_KEY` | **Yes** | — | Base64-encoded 32-byte AES-256-GCM key |
| `CLOUDINARY_CLOUD_NAME` | **Yes** | — | Cloudinary cloud name (required at startup) |
| `CLOUDINARY_API_KEY` | **Yes** | — | Cloudinary API key (required at startup) |
| `CLOUDINARY_API_SECRET` | **Yes** | — | Cloudinary API secret (required at startup) |
| `ALLOWED_ORIGINS` | Prod | `http://localhost:5173` | Comma-separated explicit origins for CORS & WebSocket (no wildcards) |
| `PORT` | No | `8080` | Server port (injected automatically by Render) |
| `SHUTDOWN_TIMEOUT` | No | `20s` | Graceful shutdown timeout |
| `SPRING_APPLICATION_NAME` | No | `NexusChat` | Application name |
| `JWT_EXPIRATION_TIME` | No | `20m` | Access JWT lifetime |
| `JPA_DDL_AUTO` | No | `validate` | Hibernate schema strategy |
| `JPA_SHOW_SQL` | No | `false` | SQL logging toggle |
| `DB_INIT_SCHEMA_ENABLED` | No | `true` | One-time empty-DB bootstrap (`false` recommended once prod DB is initialized) |
| `DB_INIT_SCHEMA_LOCATION` | No | `classpath:sql/init-schema.sql` | Fresh schema script path |
| `HIBERNATE_JDBC_BATCH_SIZE` | No | `50` | JDBC batch size (`UPDATE`/`DELETE`) |
| `HIKARI_POOL_NAME` | No | `NexusChatHikariPool` | HikariCP pool name |
| `HIKARI_MAX_POOL_SIZE` | No | `20` | Max pooled connections (recommend `5` on free cloud DBs) |
| `HIKARI_MIN_IDLE` | No | `5` | Min idle connections (recommend `1` on free cloud DBs) |
| `HIKARI_IDLE_TIMEOUT_MS` | No | `300000` | Idle connection timeout (ms) |
| `HIKARI_CONNECTION_TIMEOUT_MS` | No | `20000` | Borrow timeout (ms) |
| `HIKARI_MAX_LIFETIME_MS` | No | `1200000` | Max connection lifetime (ms) |
| `MULTIPART_MAX_FILE_SIZE` | No | `50MB` | Max upload file size (recommend `10MB` on 512 MB RAM) |
| `MULTIPART_MAX_REQUEST_SIZE` | No | `55MB` | Max multipart request size |
| `CHAT_EXECUTOR_POOL_SIZE` | No | `16` | Serial executor worker count (recommend `4` on free tier) |
| `CHAT_EXECUTOR_GLOBAL_QUEUE_CAPACITY` | No | `10000` | Global executor queue capacity |
| `CHAT_EXECUTOR_MAX_GLOBAL_PENDING` | No | `10000` | Max global pending tasks |
| `CHAT_EXECUTOR_MAX_PER_CONV` | No | `500` | Max pending tasks per conversation |
| `CHAT_EXECUTOR_MAX_SCHEDULE_RETRIES` | No | `3` | Drain reschedule retries |
| `CHAT_EXECUTOR_SCHEDULE_RETRY_DELAY_MS` | No | `25` | Base reschedule delay (ms) |
| `TOTP_ISSUER` | No | `NexusChat` | Issuer label shown in authenticator apps |
| `TOTP_ALLOWED_DRIFT_STEPS` | No | `1` | Allowed 30-second clock-drift steps |
| `TOTP_ENROLLMENT_TTL_MINUTES` | No | `30` | Pending registration enrollment lifetime |
| `SECURITY_RATE_LIMIT_MAX_ENTRIES` | No | `20000` | Max tracked rate-limit buckets |
| `RATE_LIMIT_REGISTER_MAX` / `RATE_LIMIT_REGISTER_WINDOW_SECONDS` | No | `10` / `300` | Registration rate limit |
| `RATE_LIMIT_TOTP_MAX` / `RATE_LIMIT_TOTP_WINDOW_SECONDS` | No | `5` / `300` | TOTP verification rate limit |
| `RATE_LIMIT_RESET_MAX` / `RATE_LIMIT_RESET_WINDOW_SECONDS` | No | `5` / `600` | Password-reset rate limit |
| `APP_LOG_LEVEL` | No | `INFO` | Application log level |
| `HIBERNATE_SQL_LOG_LEVEL` | No | `WARN` | Hibernate SQL log level |

Generate Base64 256-bit keys for `JWT_SECRET_KEY` and `TOTP_ENCRYPTION_KEY` using:

```bash
openssl rand -base64 32
```

### Frontend (`chat-frontend/.env.example`)

| Variable | Required | Example | Purpose |
| :--- | :---: | :--- | :--- |
| `VITE_API_BASE_URL` | Yes | `/chat-app/v1` (dev) · `https://<backend>/chat-app/v1` (prod) | REST API base URL |
| `VITE_WS_URL` | Yes | `http://localhost:8080/chat-app/v1/ws-sockjs` (dev) · `https://<backend>/chat-app/v1/ws-sockjs` (prod) | SockJS WebSocket endpoint |

---

## Local Installation and Setup

### Prerequisites
- **Java 21** (JDK)
- **MySQL 8.0+** (or a TiDB Cloud database)
- **Node.js 18+** and npm
- **Git**

### 1. Clone the repository

```bash
git clone https://github.com/shi-stack-j/nexuschat-app.git
cd nexuschat-app
```

### 2. Configure the database

Create an empty MySQL database (or let `createDatabaseIfNotExist=true` create it on local MySQL):

```sql
CREATE DATABASE IF NOT EXISTS chat_app CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

When starting against an empty database, `DatabaseSchemaInitializer` automatically applies `sql/init-schema.sql` before Hibernate `ddl-auto=validate`. You can also apply it manually beforehand if desired.

### 3. Configure backend environment variables

```bash
cd chat-bakend/chat-bakend
cp .env.example .env          # PowerShell: Copy-Item .env.example .env
```

Edit `.env` with your local database URL, credentials, Base64 keys (`JWT_SECRET_KEY`, `TOTP_ENCRYPTION_KEY`), and Cloudinary configuration.

### 4. Configure frontend environment variables

```bash
cd ../../chat-frontend
cp .env.example .env          # PowerShell: Copy-Item .env.example .env
```

---

## Running Backend

Run from `chat-bakend/chat-bakend/` so `spring.config.import=optional:file:.env[.properties]` resolves `.env`:

```bash
# macOS / Linux
./mvnw spring-boot:run

# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

Backend runs at `http://localhost:8080/chat-app/v1`. Health check: `http://localhost:8080/chat-app/v1/actuator/health`.

Run tests and package:

```bash
./mvnw clean test        # Run all unit & integration tests (69 tests)
./mvnw clean package     # Build production JAR in target/ (excludes .env & local overrides)
```

---

## Running Frontend

From `chat-frontend/`:

```bash
npm install
npm run dev
```

Frontend runs at `http://localhost:5173`. Vite proxies `/chat-app/v1` requests to `http://localhost:8080` in development.

Available scripts:

```bash
npm test          # Run unit tests (node --test src/utils/*.test.js)
npm run lint      # Run ESLint
npm run build     # Build production assets into dist/ (copies public/_redirects & favicon.svg)
npm run preview   # Preview production build locally
```

---

## Production Deployment

NexusChat is deployed using a zero-cost, separated architecture:

| Service | Configuration |
| :--- | :--- |
| **Frontend (Cloudflare Pages)** | Root directory: `chat-frontend` · Build command: `npm run build` · Output directory: `dist` · Build-time env vars: `VITE_API_BASE_URL`, `VITE_WS_URL` (`public/_redirects` handles SPA fallback `/* /index.html 200`). |
| **Backend (Render Web Service)** | Runtime: Docker · Root Directory: `chat-bakend/chat-bakend` · Dockerfile Path: `./Dockerfile` · Health Check Path: `/chat-app/v1/actuator/health/readiness` · Non-root `nexuschat` user · Dynamic `$PORT`. |
| **Database (TiDB Cloud Starter)** | Database `nexuschat` initialized from `sql/init-schema.sql` · JDBC URL includes `sslMode=VERIFY_IDENTITY&serverTimezone=UTC&rewriteBatchedStatements=true&readOnlyPropagatesToServer=false`. |
| **Media (Cloudinary)** | Credentials supplied via `CLOUDINARY_*` environment variables on Render. |

Recommended memory-safe Render Free overrides (512 MB RAM / 0.1 vCPU):

```properties
DB_INIT_SCHEMA_ENABLED=false
HIKARI_MAX_POOL_SIZE=5
HIKARI_MIN_IDLE=1
CHAT_EXECUTOR_POOL_SIZE=4
MULTIPART_MAX_FILE_SIZE=10MB
MULTIPART_MAX_REQUEST_SIZE=12MB
JAVA_TOOL_OPTIONS=-XX:+UseContainerSupport -XX:MaxRAMPercentage=45.0 -XX:MaxMetaspaceSize=112m -XX:ReservedCodeCacheSize=64m -Xss512k -XX:+ExitOnOutOfMemoryError
```

---

## Important Deployment Notes

- **Render Free cold starts:** Services sleep after 15 minutes of inactivity; expect ~30–60 seconds on the first request after idle.
- **Single-instance in-memory components:** The STOMP `SimpleBroker`, online presence map (`OnlineRepo`), rate limiter (`RateLimiterService`), and `ConversationSerialExecutor` are JVM-local. Scaling beyond 1 instance requires Redis / an external STOMP broker (e.g., RabbitMQ) and sticky sessions.
- **Local `.env` vs. production:** Never commit `.env`. On Render, configure all required variables directly in the service Environment tab (including `ALLOWED_ORIGINS=https://nexuschat-app.pages.dev` without a trailing slash).
- **Email & phone ownership:** Format and numbering-plan validation are enforced, but email and phone ownership are not verified (no email/SMS OTP).
- **SMTP ports:** No SMTP functionality is used, so Render Free's outbound block on ports `25`, `465`, and `587` does not affect NexusChat.
- **Schema migrations:** `DatabaseSchemaInitializer` only bootstraps empty databases. Future schema changes should be applied via versioned migrations (e.g., Flyway/Liquibase) or reviewed SQL scripts.

---

## Future Improvements

- Complete the media upload REST controller and Cloudinary storage service (`MediaSer` / `CloudinaryMediaStorageSer`).
- Add `HttpOnly` refresh-token cookie flow to support seamless token renewal beyond the 20-minute access JWT lifetime.
- Replace in-memory STOMP `SimpleBroker`, presence tracking, and rate limiting with Redis / RabbitMQ for horizontal scaling.
- Introduce Flyway or Liquibase for automated post-launch database migrations.
- Add group chat and end-to-end encryption.

---

## Contributing

1. Fork the repository and create a feature branch (`git checkout -b feature/your-feature`).
2. Keep changes focused and ensure tests/lint pass:
   - Backend: `cd chat-bakend/chat-bakend && ./mvnw test`
   - Frontend: `cd chat-frontend && npm test && npm run lint && npm run build`
3. Open a pull request describing your changes clearly.

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

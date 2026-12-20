<div align="center">

# 💬 NexusChat

### A Secure, Scalable, Real-Time Messaging Platform

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.6-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19-61DAFB?style=for-the-badge&logo=react&logoColor=black)](https://react.dev/)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?style=for-the-badge&logo=mysql&logoColor=white)](https://www.mysql.com/)
[![WebSocket](https://img.shields.io/badge/WebSocket-STOMP-010101?style=for-the-badge&logo=socketdotio&logoColor=white)](https://stomp.github.io/)
[![JWT](https://img.shields.io/badge/JWT-Auth-000000?style=for-the-badge&logo=jsonwebtokens&logoColor=white)](https://jwt.io/)
[![License](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)
[![Version](https://img.shields.io/badge/Version-2.0.0-brightgreen?style=for-the-badge)]()

---

**NexusChat** is a production-grade, full-stack real-time messaging platform built with **Spring Boot** and **React**. It delivers instant one-on-one messaging over **WebSockets (STOMP protocol)** with end-to-end **JWT authentication**, **delivery & read receipts**, **typing indicators**, and **online presence tracking** — all backed by a persistent **MySQL** database.

[Features](#-features) · [Architecture](#-architecture) · [Getting Started](#-getting-started) · [API Overview](#-api-overview) · [Roadmap](#-future-roadmap)

</div>

---

## 📋 Project Overview

NexusChat addresses the need for a **secure, low-latency messaging system** that can be self-hosted and extended. Unlike cloud-dependent chat solutions, NexusChat gives developers full control over their messaging infrastructure while maintaining a modern, production-quality user experience.

**Who is it for?**

- **Developers** looking for a reference implementation of real-time WebSocket messaging with Spring Boot and React
- **Teams** needing a self-hosted, privacy-first internal communication tool
- **Students & learners** exploring full-stack architecture patterns — JWT authentication, STOMP protocol, state management, and database design

**What makes it different?**

- 🔐 **Dual-layer JWT authentication** — HTTP REST APIs *and* WebSocket STOMP connections are independently secured
- 📨 **Three-state message tracking** — Every message transitions through `SENT → DELIVERED → READ` with real-time notifications
- 🟢 **Live presence system** — In-memory session tracking with instant online/offline broadcasts to conversation partners
- ⚡ **Optimistic UI updates** — Messages appear instantly in the UI before server confirmation, with automatic delivery acknowledgements

---

## ✨ Features

| Category | Feature | Description |
|:---------|:--------|:------------|
| 🔑 **Authentication** | JWT Authentication | Stateless token-based auth with HMAC-SHA signing and configurable expiration |
| 🔑 **Authentication** | User Registration | Secure account creation with BCrypt password hashing (strength 12) |
| 🔑 **Authentication** | Auto Token Refresh | Transparent background re-authentication on 401 responses using cached credentials |
| 🛡️ **Security** | Spring Security | Full security filter chain with CSRF disabled for REST API compatibility |
| 🛡️ **Security** | WebSocket Auth | JWT-validated STOMP CONNECT interceptor — unauthenticated connections are rejected |
| 🛡️ **Security** | Protected Routes | Frontend route guards redirect unauthenticated users to the landing page |
| 💬 **Messaging** | Real-Time STOMP Messaging | Bidirectional message delivery over SockJS + STOMP with automatic reconnect |
| 💬 **Messaging** | REST Fallback Messaging | HTTP-based message sending when WebSocket is unavailable |
| 💬 **Messaging** | Message Persistence | All messages stored in MySQL with conversation-level indexing |
| 📬 **Receipts** | Delivery Receipts | Automatic `DELIVERED` status when recipient is online; bulk delivery on reconnect |
| 📬 **Receipts** | Read Receipts | Per-conversation `READ` marking with real-time status broadcast to sender |
| ✍️ **Interaction** | Typing Indicators | Real-time typing status broadcast per conversation |
| 🟢 **Presence** | Online / Offline Tracking | In-memory ConcurrentHashMap-based session registry with WebSocket event listeners |
| 🟢 **Presence** | Presence Broadcast | Online/offline events pushed to all conversation partners instantly |
| 🟢 **Presence** | Last Seen | Server-side last-seen timestamp tracking via `OnlinePresenceEn` entity |
| 📋 **Conversations** | Conversation Management | Get-or-create conversation pattern with unique constraint enforcement |
| 📋 **Conversations** | Conversation Summaries | Paginated summaries with last message preview, unread counts, and receiver status |
| 📋 **Conversations** | Conversation Search | Client-side search/filter across conversation list |
| 🔔 **Notifications** | Toast Notifications | In-app notification banners for incoming messages and connection state changes |
| 🔔 **Notifications** | Unread Badges | Per-conversation unread message counters in the sidebar |
| 🎨 **UI/UX** | Dark Mode | System-level dark theme support via Tailwind CSS |
| 🎨 **UI/UX** | Responsive Design | Mobile-first responsive layout with collapsible sidebar |
| 🎨 **UI/UX** | Skeleton Loaders | Content placeholder animations during data fetching |
| 🎨 **UI/UX** | Avatar Generation | Automatic avatar generation via DiceBear API |

---

## 🛠️ Technology Stack

### Backend

| Technology | Version | Purpose |
|:-----------|:--------|:--------|
| **Java** | 21 | Language runtime |
| **Spring Boot** | 4.0.6 | Application framework |
| **Spring Security** | — | Authentication & authorization |
| **Spring WebSocket** | — | WebSocket/STOMP message broker |
| **Spring Data JPA** | — | ORM & repository abstraction |
| **Spring Validation** | — | Request DTO validation |
| **MySQL Connector** | — | Database driver |
| **JJWT** | 0.12.7 | JWT token generation & validation |
| **Lombok** | — | Boilerplate code reduction |
| **Maven** | — | Build & dependency management |

### Frontend

| Technology | Version | Purpose |
|:-----------|:--------|:--------|
| **React** | 19.2.6 | UI component library |
| **Vite** | 8.0.12 | Build tooling & dev server |
| **Redux Toolkit** | 2.12.0 | Global state management |
| **React Router** | 7.17.0 | Client-side routing |
| **STOMP.js** | 7.3.0 | WebSocket STOMP client |
| **SockJS Client** | 1.6.1 | WebSocket fallback transport |
| **Tailwind CSS** | 4.3.0 | Utility-first CSS framework |
| **React Hot Toast** | 2.6.0 | Toast notification system |

### Infrastructure

| Technology | Purpose |
|:-----------|:--------|
| **MySQL 8.0+** | Relational database |
| **SockJS** | WebSocket fallback (polling) |
| **BCrypt** | Password hashing (strength 12) |
| **HMAC-SHA** | JWT token signing |

---

## 🏗️ Architecture

NexusChat follows a **layered architecture** with clear separation of concerns between the React frontend, Spring Boot backend, and MySQL persistence layer. Real-time communication runs on a parallel WebSocket channel alongside traditional REST APIs.

### High-Level Architecture

```mermaid
graph TB
    subgraph Frontend["🖥️ Frontend (React 19 + Vite)"]
        UI["Components & Pages"]
        Redux["Redux Toolkit Store"]
        CTX["Chat Context"]
        STOMP_CLIENT["STOMP.js Client"]
        API_CLIENT["API Client (fetch)"]
    end

    subgraph Backend["⚙️ Backend (Spring Boot 4)"]
        REST["REST Controllers"]
        WS["WebSocket Controller<br/>(ChatCon)"]
        SEC["Security Layer<br/>(JWT Filter + Channel Interceptor)"]
        SVC["Service Layer"]
        NOTIF["Notification Service"]
        MAPPER["Mapper Layer"]
        REPO["Repository Layer"]
        ONLINE["Online Repo<br/>(ConcurrentHashMap)"]
    end

    subgraph Database["🗄️ MySQL"]
        DB[(MySQL Database)]
    end

    UI --> Redux
    UI --> CTX
    CTX --> API_CLIENT
    CTX --> STOMP_CLIENT
    API_CLIENT -->|"HTTP REST"| SEC
    STOMP_CLIENT -->|"WebSocket STOMP"| SEC
    SEC --> REST
    SEC --> WS
    REST --> SVC
    WS --> SVC
    SVC --> NOTIF
    SVC --> MAPPER
    SVC --> REPO
    SVC --> ONLINE
    NOTIF -->|"SimpMessagingTemplate"| STOMP_CLIENT
    REPO --> DB

    style Frontend fill:#1a1a2e,stroke:#16213e,color:#e0e0e0
    style Backend fill:#0f3460,stroke:#16213e,color:#e0e0e0
    style Database fill:#533483,stroke:#16213e,color:#e0e0e0
```

### WebSocket Message Flow

```mermaid
sequenceDiagram
    participant A as User A (Sender)
    participant S as Spring Boot Server
    participant B as User B (Receiver)

    Note over A,B: WebSocket Connection (STOMP over SockJS)

    A->>S: STOMP CONNECT (JWT in header)
    S->>S: JwtChannelInterceptor validates token
    S-->>A: CONNECTED
    S->>S: Register session in OnlineRepo
    S->>S: Mark pending messages as DELIVERED
    S->>B: Notify USER_ONLINE event

    A->>S: SEND /app/chat {receiver, content}
    S->>S: Persist MessageEn + MessageDeliveryEn
    S->>S: Update conversation lastMessageAt
    
    alt Receiver Online
        S->>B: /user/queue/messages {message}
        S->>A: Notify DELIVERED status
        B->>S: SEND /app/chat.deliveryAck {messageId}
        S->>A: /user/queue/notifications {DELIVERED}
    else Receiver Offline
        S->>S: Store with status=SENT
        Note over S: Delivered on next connect
    end

    B->>S: SEND /app/chat.readAck {conversationId}
    S->>S: Update status to READ
    S->>A: /user/queue/notifications {READ}

    A->>S: SEND /app/chat.typingAck {conversationId, isTyping}
    S->>B: /user/queue/notifications {USER_TYPING}
```

---

## 📁 Folder Structure

```
chat-application/
├── chat-bakend/                          # Backend module
│   └── chat-bakend/
│       ├── pom.xml                       # Maven build configuration
│       ├── mvnw / mvnw.cmd              # Maven wrapper scripts
│       ├── sql/
│       │   ├── init-schema.sql          # Fresh MySQL 8.0+ schema bootstrap script
│       │   └── migrations/
│       │       └── V2__auth_security_upgrade.sql # Non-destructive upgrade for existing DBs
│       └── src/main/
│           ├── resources/
│           │   ├── application.properties                # Tracked defaults (env-var placeholders only)
│           │   └── application-local.properties.example  # Copy to gitignored application-local.properties
│           └── java/com/shiv/chat_bakend/
│           ├── ChatBakendApplication.java       # Spring Boot entry point
│           ├── configuration/
│           │   ├── SecurityConfig.java          # Spring Security filter chain
│           │   ├── WebSocketConfig.java         # STOMP broker & endpoint config
│           │   └── CorsConfig.java              # Cross-origin configuration
│           ├── controller/
│           │   ├── AuthCon.java                 # Registration & login endpoints
│           │   ├── ChatCon.java                 # WebSocket message handlers
│           │   ├── ConversationCon.java          # Conversation CRUD endpoints
│           │   ├── MessageCon.java              # Message retrieval & status endpoints
│           │   └── UserCon.java                 # User profile endpoints
│           ├── dto/                             # Data Transfer Objects
│           │   ├── auth/                        # LogReqDto, LogResDto, RegisterReqDto
│           │   ├── message/                     # MessageReqDto, MessageResDto, etc.
│           │   ├── conversation/                # ConversationDto, ConversationSummaryResDto
│           │   ├── ack/                         # DeliveryAckReqDto, ReadAckReqDto, TypingAckReqDto
│           │   └── user/                        # UserResDto, OnlinePresenceResDto
│           ├── model/                           # JPA Entities
│           │   ├── UserEn.java                  # User entity
│           │   ├── ConversationEn.java          # Conversation entity
│           │   ├── MessageEn.java               # Message entity
│           │   ├── MessageDeliveryEn.java       # Delivery tracking entity
│           │   ├── OnlinePresenceEn.java        # Last-seen persistence
│           │   └── OnlineUserSession.java       # In-memory session POJO
│           ├── repository/                      # Spring Data JPA repositories
│           │   ├── UserRep.java
│           │   ├── ConversationRepo.java
│           │   ├── MessageRepo.java
│           │   ├── MessageDeliveryRepo.java
│           │   ├── OnlinePresenceRepo.java
│           │   └── OnlineRepo.java              # In-memory ConcurrentHashMap store
│           ├── security/                        # JWT & Auth components
│           │   ├── JwtService.java              # Token generation & validation
│           │   ├── JwtFilter.java               # HTTP request JWT filter
│           │   ├── JwtChannelInterceptor.java   # WebSocket STOMP JWT interceptor
│           │   ├── CustomUserDetailsService.java
│           │   └── CustomUserDetails.java
│           ├── service/                         # Business logic
│           │   ├── AuthSer.java                 # Login & registration logic
│           │   ├── ChatSer.java                 # Message routing orchestrator
│           │   ├── MessageSer.java              # Message persistence
│           │   ├── MessageDeliverySer.java       # Delivery status management
│           │   ├── ConversationSer.java         # Conversation lifecycle
│           │   ├── NotificationServ.java        # Real-time event broadcasting
│           │   ├── OnlinePresenceSer.java       # Online status management
│           │   ├── CurrentUserSer.java          # Security context user resolver
│           │   ├── UserSer.java                 # User profile service
│           │   └── WebSocketEventListeners.java # Connect/disconnect handlers
│           ├── mapper/                          # Entity ↔ DTO mappers
│           ├── enums/                           # MessageStatusEnum, RoleEnum, etc.
│           └── evenentPayloads/                 # WebSocket event payload POJOs
│
├── chat-frontend/                        # Frontend module
│   ├── package.json                      # NPM dependencies & scripts
│   ├── vite.config.js                    # Vite build + proxy configuration
│   ├── index.html                        # HTML entry point
│   ├── .env.example                      # Copy to gitignored .env for local development
│   └── src/
│       ├── main.jsx                      # React DOM render root
│       ├── App.jsx                       # Provider shell (Redux + Context + Router)
│       ├── index.css                     # Global styles
│       ├── app/
│       │   └── store.js                  # Redux store configuration
│       ├── features/                     # Redux slices
│       │   ├── auth/authSlice.js         # Authentication state
│       │   ├── chat/chatSlice.js         # Conversations, messages, presence, typing
│       │   ├── ui/uiSlice.js             # Theme, loading states
│       │   └── websocket/websocketSlice.js  # Connection state tracking
│       ├── context/
│       │   ├── ChatContext.jsx           # Chat operations context provider
│       │   └── ChatContextInstance.js    # Context instance export
│       ├── services/                     # API & WebSocket clients
│       │   ├── apiClient.js             # Centralized HTTP client with auto-refresh
│       │   ├── authService.js           # Registration & login API
│       │   ├── chatService.js           # STOMP WebSocket client
│       │   ├── conversationService.js   # Conversation API
│       │   ├── messageService.js        # Message API
│       │   └── userService.js           # User profile API
│       ├── components/                   # Reusable UI components
│       │   ├── ChatWindow.jsx           # Main chat area container
│       │   ├── ChatHeader.jsx           # Conversation header with status
│       │   ├── MessageList.jsx          # Scrollable message feed
│       │   ├── MessageBubble.jsx        # Individual message component
│       │   ├── MessageInput.jsx         # Text input with typing detection
│       │   ├── ConversationList.jsx     # Sidebar conversation listing
│       │   ├── ConversationItem.jsx     # Individual conversation row
│       │   ├── OnlineUsersList.jsx      # Online users panel
│       │   ├── OnlineIndicator.jsx      # Green dot presence indicator
│       │   ├── SearchBar.jsx            # Conversation search/filter
│       │   ├── UserAvatar.jsx           # Avatar with online indicator
│       │   ├── EmptyState.jsx           # No-selection placeholder
│       │   ├── Loader.jsx               # Full-screen loading spinner
│       │   └── SkeletonLoader.jsx       # Content placeholder animations
│       ├── pages/
│       │   ├── LandingPage.jsx          # Login / Register portal
│       │   ├── ChatPage.jsx             # Main chat workspace
│       │   └── NotFoundPage.jsx         # 404 page
│       ├── layouts/
│       │   ├── AppLayout.jsx            # Split-pane layout wrapper
│       │   └── Sidebar.jsx              # Left sidebar container
│       ├── routes/
│       │   └── AppRoutes.jsx            # Route definitions + guards
│       ├── hooks/
│       │   └── useChat.js               # Chat context consumption hook
│       └── utils/
│           └── toastHelper.js           # Styled toast notification utilities
│
└── README.md                            # This file
```

---

## 🚀 Getting Started

### Prerequisites

Ensure the following are installed on your system:

| Prerequisite | Minimum Version | Verify Command |
|:-------------|:----------------|:---------------|
| **Java JDK** | 21 | `java -version` |
| **Maven** | 3.9+ | `mvn -version` |
| **Node.js** | 18+ | `node -v` |
| **npm** | 9+ | `npm -v` |
| **MySQL** | 8.0+ | `mysql --version` |

---

### 🗄️ Database Setup (Fresh Database Initialization)

Because the backend defaults to `spring.jpa.hibernate.ddl-auto=validate` (`JPA_DDL_AUTO=validate`), Hibernate validates tables on startup instead of creating them automatically. Initialize an empty database before starting the backend for the first time:

1. Start your MySQL 8.0+ server.

2. Create an empty database (UTF-8 / `utf8mb4`):

```sql
CREATE DATABASE IF NOT EXISTS chat_app CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

3. Apply the schema bootstrap script from the repository root:

```bash
# macOS / Linux / Git Bash
mysql -u <db_username> -p chat_app < chat-bakend/chat-bakend/sql/init-schema.sql
```

```powershell
# Windows PowerShell
Get-Content -Raw chat-bakend\chat-bakend\sql\init-schema.sql | mysql -u <db_username> -p chat_app
```

> [!NOTE]
> `chat-bakend/chat-bakend/sql/init-schema.sql` uses `CREATE TABLE IF NOT EXISTS`, so it is safe to re-run and will never drop or overwrite existing tables. It is intentionally stored outside `src/main/resources/` so Spring Boot never runs it automatically against production databases.

> [!TIP]
> Alternatively, for local-only development against an empty database, you may temporarily set `spring.jpa.hibernate.ddl-auto=update` in your gitignored `application-local.properties` (never in tracked `application.properties`). Production and default startup remain `validate`.

---

### ⚙️ Backend Setup

Do **not** edit the tracked `src/main/resources/application.properties` file. It intentionally contains environment-variable placeholders with no fallback secrets.

1. **Navigate to the backend directory:**

```bash
cd chat-bakend/chat-bakend
```

2. **Choose how to supply configuration (Option A for local dev, Option B for env vars / CI / production):**

   **Option A — Local development via gitignored `application-local.properties` (recommended):**

   Copy the template to `src/main/resources/application-local.properties` (already ignored by `.gitignore`):

   ```bash
   # macOS / Linux
   cp src/main/resources/application-local.properties.example src/main/resources/application-local.properties

   # Windows PowerShell
   Copy-Item src\main\resources\application-local.properties.example src\main\resources\application-local.properties
   ```

   Edit `src/main/resources/application-local.properties` with your local values:

   ```properties
   spring.datasource.url=jdbc:mysql://localhost:3306/chat_app?useSSL=false&serverTimezone=UTC&rewriteBatchedStatements=true
   spring.datasource.username=your_db_username
   spring.datasource.password=your_db_password

   # Optional for local dev only (defaults to validate)
   spring.jpa.hibernate.ddl-auto=validate

   # Base64-encoded HMAC-SHA256+ secret key (minimum 256 bits / 32 random bytes)
   jwt.secret-key=your_base64_encoded_jwt_secret_key

   # Required by CloudinaryConfig at startup
   cloudinary.cloud-name=your_cloudinary_cloud_name
   cloudinary.api-key=your_cloudinary_api_key
   cloudinary.api-secret=your_cloudinary_api_secret
   ```

   **Option B — Environment variables (required for CI/CD and production):**

   ```bash
   # Linux / macOS
   export DB_URL="jdbc:mysql://localhost:3306/chat_app?useSSL=false&serverTimezone=UTC&rewriteBatchedStatements=true"
   export DB_USERNAME="your_db_username"
   export DB_PASSWORD="your_db_password"
   export JWT_SECRET_KEY="your_base64_encoded_jwt_secret_key"
   export CLOUDINARY_CLOUD_NAME="your_cloudinary_cloud_name"
   export CLOUDINARY_API_KEY="your_cloudinary_api_key"
   export CLOUDINARY_API_SECRET="your_cloudinary_api_secret"
   # Optional overrides (showing actual defaults)
   export JPA_DDL_AUTO="validate"
   export JPA_SHOW_SQL="false"
   ```

   ```powershell
   # Windows PowerShell
   $env:DB_URL="jdbc:mysql://localhost:3306/chat_app?useSSL=false&serverTimezone=UTC&rewriteBatchedStatements=true"
   $env:DB_USERNAME="your_db_username"
   $env:DB_PASSWORD="your_db_password"
   $env:JWT_SECRET_KEY="your_base64_encoded_jwt_secret_key"
   $env:CLOUDINARY_CLOUD_NAME="your_cloudinary_cloud_name"
   $env:CLOUDINARY_API_KEY="your_cloudinary_api_key"
   $env:CLOUDINARY_API_SECRET="your_cloudinary_api_secret"
   ```

> [!IMPORTANT]
> - Generate a strong random Base64-encoded `JWT_SECRET_KEY` (at least 256 bits / 32 random bytes), e.g., `openssl rand -base64 32`.
> - `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, and `CLOUDINARY_API_SECRET` are **required at startup** by `CloudinaryConfig`.
> - Do **not** leave `src/main/resources/application-local.properties` present when building a release JAR, or Maven will bundle it into `target/classes/`. Supply environment variables instead (or pass an external `file:application-local.properties` next to the JAR).

3. **Start the backend:**

```bash
# macOS / Linux (Maven Wrapper)
./mvnw spring-boot:run

# Windows (Maven Wrapper)
.\mvnw.cmd spring-boot:run

# Or using Maven directly
mvn spring-boot:run
```

The backend will start on **`http://localhost:8080`** with context path **`/chat-app/v1`**.

---

### 🎨 Frontend Setup

1. **Navigate to the frontend directory:**

```bash
cd chat-frontend
```

2. **Install dependencies:**

```bash
npm install
```

3. **Create `.env` from `.env.example`:**

```bash
# macOS / Linux
cp .env.example .env

# Windows PowerShell
Copy-Item .env.example .env
```

Default values in `.env.example` (non-secret local URLs):

```env
VITE_API_BASE_URL=/chat-app/v1
VITE_WS_URL=http://localhost:8080/chat-app/v1/ws-sockjs
```

4. **Start the development server:**

```bash
npm run dev
```

The frontend will start on **`http://localhost:5173`** with API proxy configured to the backend.

---

## ⚙️ Environment Variables

### Backend (resolved by `src/main/resources/application.properties`)

All sensitive settings are **required** via environment variables or gitignored `application-local.properties` (there are no hardcoded fallback credentials).

| Environment Variable | Property Mapped | Description | Default |
|:---------------------|:----------------|:------------|:--------|
| `DB_URL` | `spring.datasource.url` | MySQL JDBC connection URL | **Required** |
| `DB_USERNAME` | `spring.datasource.username` | MySQL username | **Required** |
| `DB_PASSWORD` | `spring.datasource.password` | MySQL password | **Required** |
| `JWT_SECRET_KEY` | `jwt.secret-key` | Base64-encoded HMAC signing key (≥ 256 bits) | **Required** |
| `JWT_EXPIRATION_TIME` | `jwt.expiration-time` | JWT token lifetime (supports `m`, `h`, `d`) | `20m` |
| `TOTP_ENCRYPTION_KEY` | `totp.encryption-key` | Base64-encoded 32-byte (256-bit) AES-GCM key for TOTP secrets at rest (`openssl rand -base64 32`) | **Required** |
| `TOTP_ISSUER` | `totp.issuer` | Issuer label shown in Google Authenticator | `NexusChat` |
| `TOTP_ALLOWED_DRIFT_STEPS` | `totp.allowed-drift-steps` | Allowed 30-second clock-drift steps (`0`–`3`) | `1` |
| `TOTP_ENROLLMENT_TTL_MINUTES` | `totp.enrollment-ttl-minutes` | Pending TOTP enrollment session TTL (minutes) | `30` |
| `RATE_LIMIT_REGISTER_MAX` | `security.rate-limit.register.max-attempts` | Max registration attempts per window (per IP) | `10` |
| `RATE_LIMIT_REGISTER_WINDOW_SECONDS` | `security.rate-limit.register.window-seconds` | Registration rate-limit window (seconds) | `300` |
| `RATE_LIMIT_TOTP_MAX` | `security.rate-limit.totp.max-attempts` | Max TOTP verification attempts per window | `5` |
| `RATE_LIMIT_TOTP_WINDOW_SECONDS` | `security.rate-limit.totp.window-seconds` | TOTP rate-limit window (seconds) | `300` |
| `RATE_LIMIT_RESET_MAX` | `security.rate-limit.reset.max-attempts` | Max password-reset attempts per window | `5` |
| `RATE_LIMIT_RESET_WINDOW_SECONDS` | `security.rate-limit.reset.window-seconds` | Password-reset rate-limit window (seconds) | `600` |
| `CLOUDINARY_CLOUD_NAME` | `cloudinary.cloud-name` | Cloudinary cloud name | **Required** |
| `CLOUDINARY_API_KEY` | `cloudinary.api-key` | Cloudinary API key | **Required** |
| `CLOUDINARY_API_SECRET` | `cloudinary.api-secret` | Cloudinary API secret | **Required** |
| `JPA_DDL_AUTO` | `spring.jpa.hibernate.ddl-auto` | Hibernate schema strategy | `validate` |
| `JPA_SHOW_SQL` | `spring.jpa.show-sql` | Log SQL queries to console | `false` |
| `HIBERNATE_JDBC_BATCH_SIZE` | `spring.jpa.properties.hibernate.jdbc.batch_size` | Hibernate JDBC batch size (`UPDATE`/`DELETE`) | `50` |
| `HIKARI_POOL_NAME` | `spring.datasource.hikari.pool-name` | HikariCP pool name | `NexusChatHikariPool` |
| `HIKARI_MAX_POOL_SIZE` | `spring.datasource.hikari.maximum-pool-size` | Max DB connections per instance | `20` |
| `HIKARI_MIN_IDLE` | `spring.datasource.hikari.minimum-idle` | Minimum idle DB connections | `5` |
| `HIKARI_IDLE_TIMEOUT_MS` | `spring.datasource.hikari.idle-timeout` | Idle connection timeout (ms) | `300000` |
| `HIKARI_CONNECTION_TIMEOUT_MS` | `spring.datasource.hikari.connection-timeout` | Connection borrow timeout (ms) | `20000` |
| `HIKARI_MAX_LIFETIME_MS` | `spring.datasource.hikari.max-lifetime` | Max connection lifetime (ms) | `1200000` |
| `CHAT_EXECUTOR_POOL_SIZE` | `chat.executor.thread-pool-size` | Serial notification worker pool size | `16` |
| `CHAT_EXECUTOR_GLOBAL_QUEUE_CAPACITY` | `chat.executor.global-queue-capacity` | Worker pool queue capacity | `10000` |
| `CHAT_EXECUTOR_MAX_GLOBAL_PENDING` | `chat.executor.max-global-pending-tasks` | Max global queued notification tasks | `10000` |
| `CHAT_EXECUTOR_MAX_PER_CONV` | `chat.executor.max-pending-per-conversation` | Max queued tasks per conversation | `500` |
| `CHAT_EXECUTOR_MAX_SCHEDULE_RETRIES` | `chat.executor.max-schedule-retries` | Max drain reschedule retries | `3` |
| `CHAT_EXECUTOR_SCHEDULE_RETRY_DELAY_MS` | `chat.executor.schedule-retry-delay-ms` | Base retry backoff delay (ms) | `25` |
| `APP_LOG_LEVEL` | `logging.level.com.shiv.chat_bakend` | Application package log level | `INFO` |
| `HIBERNATE_SQL_LOG_LEVEL` | `logging.level.org.hibernate.SQL` | Hibernate SQL logger level | `WARN` |

*(Fixed non-secret default: `server.servlet.context-path=/chat-app/v1`, `spring.jpa.open-in-view=false`.)*

### Frontend (`.env`, copied from `.env.example`)

| Variable | Description | Default |
|:---------|:------------|:--------|
| `VITE_API_BASE_URL` | REST API base path (proxied via Vite in dev) | `/chat-app/v1` |
| `VITE_WS_URL` | WebSocket SockJS endpoint URL | `http://localhost:8080/chat-app/v1/ws-sockjs` |

---

## 🏃 Running the Application

### Quick Start (All Services)

**Terminal 1 — MySQL:**
```bash
# Ensure MySQL is running
mysql.server start    # macOS
sudo systemctl start mysql  # Linux
net start mysql       # Windows
```

**Terminal 2 — Backend:**
```bash
cd chat-bakend/chat-bakend
# Ensure application-local.properties exists OR required env vars are exported
./mvnw spring-boot:run    # Windows: .\mvnw.cmd spring-boot:run
```

**Terminal 3 — Frontend:**
```bash
cd chat-frontend
# Ensure .env exists (copied from .env.example)
npm run dev
```

**Open your browser:** Navigate to `http://localhost:5173`

### Production Build

```bash
# Backend (ensure src/main/resources/application-local.properties is absent before packaging)
cd chat-bakend/chat-bakend
./mvnw clean package -DskipTests
# Supply DB_*, JWT_SECRET_KEY, and CLOUDINARY_* via environment variables
java -jar target/chat-bakend-0.0.1-SNAPSHOT.jar

# Frontend
cd chat-frontend
npm run build
npm run preview
```

---

## 🔐 Authentication & Account Security

NexusChat uses a **zero-cost authentication stack** (no email OTP, SMS OTP, or paid verification APIs) built on JWTs, Google Authenticator-compatible TOTP (RFC 6238), and single-use recovery codes.

### Registration & Google Authenticator Enrollment Flow
1. User submits **Full Name**, **User ID** (`4–20` chars, letters/numbers/`_`), **Email** (trimmed & lowercased, case-insensitively unique), **Mobile Number** (India `+91`, validated & E.164-normalized via Google `libphonenumber`), **Password** (`4–72` chars with upper, lower, digit, special char, no leading/trailing spaces), and **Confirm Password**.
2. Backend stores the account in **`PENDING_TOTP`** status (`isActive=false`, `totpEnabled=false`, `phoneVerified=false`), encrypts a unique CSPRNG Base32 TOTP secret using **AES-256-GCM** (`TOTP_ENCRYPTION_KEY`), and returns a single-purpose enrollment token plus a QR code (`otpauth://totp/NexusChat:...`) and manual setup key.
3. User scans the QR code in Google Authenticator and submits the 6-digit code to `POST /auth/totp/confirm`.
4. Only after atomic, replay-protected TOTP verification succeeds does the account become `ACTIVE` and return **10 single-use recovery codes** (displayed **once**; only domain-separated HMAC-SHA256 hashes are stored).

### Password Policy
* `4–72` characters (BCrypt max input safe limit).
* At least one uppercase letter, one lowercase letter, one digit, and one special character.
* No leading or trailing whitespace.
* Password confirmation must match; password change/reset rejects reusing the current password.
* Password change and reset increment `token_version` atomically, invalidating all previously issued JWTs.

### Password Change & Forgot Password (No Email/SMS)
* **Password Change** (`POST /account/security/password/change`, authenticated via JWT): requires current password, fresh 6-digit Google Authenticator code, new password, and confirmation.
* **Forgot Password** (`POST /auth/password-reset/initiate` + `POST /auth/password-reset/complete`): anti-enumeration uniform initiation response; requires either a fresh 6-digit TOTP code OR a single-use recovery code along with the new password and confirmation.
* **Recovery Codes** (`POST /account/security/recovery-codes/regenerate`): generates 10 new single-use codes after fresh TOTP verification and invalidates all previous codes.

### Existing Users & Database Upgrade
* For existing databases, run the **non-destructive migration**:
  ```bash
  mysql -u <db_username> -p chat_app < chat-bakend/chat-bakend/sql/migrations/V2__auth_security_upgrade.sql
  ```
* Existing users default to `account_status='ACTIVE'`, `totp_enabled=0`, `phone_verified=0`, and `token_version=0` — they are **not** locked out of normal login or chat access.
* Existing users can enroll Google Authenticator anytime from **Sidebar menu → Account Security**.

### Security & Verification Limitations
* **Email and phone ownership are NOT verified yet** — `libphonenumber` validates Indian numbering plans and plausibility only; it cannot verify reachability or ownership (`phoneVerified` always defaults to `false`).
* **Rate limiting is in-memory** — protects a single application instance only. Multi-instance horizontal deployments require a shared store (e.g., Redis) or API gateway rate limiting.
* **TOTP Encryption Key** — generate with `openssl rand -base64 32` (exact 32-byte key). The application fails securely at startup if `TOTP_ENCRYPTION_KEY` is missing or invalid.

---

## 🔐 Authentication Flow (JWT Architecture)

NexusChat implements a **dual-layer stateless authentication system** that secures both REST API endpoints and WebSocket STOMP connections independently.

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant S as Spring Boot
    participant DB as MySQL

    Note over C,DB: 1. Registration
    C->>S: POST /auth/register {userId, password, nickName}
    S->>S: BCrypt hash password (strength 12)
    S->>DB: Save UserEn entity
    S-->>C: 201 Created

    Note over C,DB: 2. Login
    C->>S: POST /auth/login {userId, password}
    S->>S: AuthenticationManager.authenticate()
    S->>S: JwtService.generateToken() — HMAC-SHA signed
    S-->>C: 200 OK {jwtToken}
    C->>C: Store token in localStorage

    Note over C,DB: 3. Authenticated REST Request
    C->>S: GET /user/current/user [Authorization: Bearer <token>]
    S->>S: JwtFilter extracts & validates token
    S->>S: Set SecurityContextHolder
    S-->>C: 200 OK {user profile}

    Note over C,DB: 4. WebSocket Authentication
    C->>S: STOMP CONNECT [Authorization: Bearer <token>]
    S->>S: JwtChannelInterceptor validates token
    S->>S: Set UsernamePasswordAuthenticationToken on accessor
    S-->>C: STOMP CONNECTED

    Note over C,DB: 5. Auto Token Refresh
    C->>S: Any request returns 401
    C->>C: Retrieve cached credentials from sessionStorage
    C->>S: POST /auth/login (background re-auth)
    S-->>C: New JWT token
    C->>C: Update localStorage + Redux store
    C->>S: Retry original request with new token
```

### Security Configuration Summary

| Aspect | Implementation |
|:-------|:---------------|
| **Password Hashing** | BCrypt with strength factor 12 |
| **Token Algorithm** | HMAC-SHA (via jjwt library) |
| **Token Expiry** | Configurable (default: 20 minutes) |
| **Session Policy** | `STATELESS` — no server-side sessions |
| **CSRF** | Disabled (stateless REST API) |
| **Public Endpoints** | `/auth/**`, `/ws/**`, `/ws-sockjs/**` |
| **Protected Endpoints** | All other endpoints require valid JWT |
| **WebSocket Security** | `JwtChannelInterceptor` on STOMP CONNECT frames |
| **Duplicate Login Prevention** | Server rejects login if user already has active WebSocket session |

---

## 🔌 WebSocket Flow

### Connection Lifecycle

1. **CONNECT** — Client sends STOMP CONNECT with JWT in `Authorization` header
2. **VALIDATE** — `JwtChannelInterceptor` validates token and sets authentication principal
3. **SESSION REGISTER** — `WebSocketEventListeners` registers session in `OnlineRepo` (ConcurrentHashMap)
4. **BULK DELIVER** — All pending `SENT` messages are marked `DELIVERED` for the connecting user
5. **PRESENCE BROADCAST** — `USER_ONLINE` event sent to all conversation partners
6. **SUBSCRIBE** — Client subscribes to `/user/queue/messages` and `/user/queue/notifications`

### STOMP Destinations

| Direction | Destination | Purpose |
|:----------|:------------|:--------|
| **Client → Server** | `/app/chat` | Send a new message |
| **Client → Server** | `/app/chat.deliveryAck` | Acknowledge message delivery |
| **Client → Server** | `/app/chat.readAck` | Acknowledge messages read |
| **Client → Server** | `/app/chat.typingAck` | Send typing indicator status |
| **Server → Client** | `/user/queue/messages` | Receive incoming messages |
| **Server → Client** | `/user/queue/notifications` | Receive events (presence, typing, delivery/read status) |

### WebSocket Event Types

| Event | Payload | Trigger |
|:------|:--------|:--------|
| `USER_ONLINE` | `{userId, online: true}` | User connects via WebSocket |
| `USER_OFFLINE` | `{userId, online: false}` | User disconnects |
| `USER_MESSAGE` | `{messageId, conversationId, status}` | Delivery or read status update |
| `USER_TYPING` | `{conversationId, senderId, typing}` | User starts/stops typing |

---

## 🗃️ Database Design

### Entity Relationship Diagram

```mermaid
erDiagram
    USER_EN {
        bigint id PK
        varchar userId UK "Unique login ID"
        varchar nickName "Display name"
        varchar password "BCrypt hashed"
        varchar avatarUrl "Profile image URL"
        boolean isActive "Account active flag"
        boolean deleted "Soft delete flag"
        datetime createdAt "Auto-generated"
        datetime updatedAt "Auto-updated"
        datetime deactivatedOn
        datetime deletedOn
        varchar role "USER_ROLE"
    }

    CONVERSATION_EN {
        bigint id PK
        bigint user_one_id FK
        bigint user_two_id FK
        boolean active "Default true"
        datetime lastMessageAt "Latest message timestamp"
        datetime createdAt
        datetime updatedAt
    }

    MESSAGE_EN {
        bigint id PK
        bigint conversation_id FK
        bigint sender_id FK
        bigint receiver_id FK
        text content "Message body"
        datetime sentAt "Auto-generated"
        datetime createdAt
    }

    MESSAGE_DELIVERY_EN {
        bigint id PK
        bigint message_id FK
        bigint user_id FK "Recipient"
        varchar status "SENT | DELIVERED | READ"
        datetime deliveredAt
        datetime readAt
    }

    ONLINE_PRESENCE_EN {
        bigint id PK
        bigint user_id FK UK "One-to-One"
        datetime lastSeenAt
    }

    USER_EN ||--o{ CONVERSATION_EN : "participates in"
    USER_EN ||--o{ MESSAGE_EN : "sends"
    USER_EN ||--o{ MESSAGE_EN : "receives"
    USER_EN ||--o| ONLINE_PRESENCE_EN : "has presence"
    CONVERSATION_EN ||--o{ MESSAGE_EN : "contains"
    MESSAGE_EN ||--|| MESSAGE_DELIVERY_EN : "has delivery"
    USER_EN ||--o{ MESSAGE_DELIVERY_EN : "delivery recipient"
```

### Database Indexes

| Table | Index Name | Columns | Purpose |
|:------|:-----------|:--------|:--------|
| `conversation_en` | `idx_conversation_users` | `user_one_id, user_two_id` | Fast conversation lookup |
| `messages` | `idx_message_conversation` | `conversation_id` | Efficient message fetching |
| `messages` | `idx_message_created` | `created_at` | Chronological ordering |
| `message_delivery` | `idx_delivery_message` | `message_id` | Delivery status lookup |
| `message_delivery` | `idx_delivery_user` | `user_id` | Per-user delivery queries |

### Message Status Lifecycle

```mermaid
stateDiagram-v2
    [*] --> SENT : Message created
    SENT --> DELIVERED : Receiver connects OR is online
    DELIVERED --> READ : Receiver opens conversation
    
    note right of SENT
        Stored when receiver is offline.
        Bulk-transitioned on next connect.
    end note
    
    note right of DELIVERED
        Set automatically when receiver
        is online at send time, or on
        WebSocket connect event.
    end note
    
    note right of READ
        Set when receiver explicitly
        opens the conversation view.
    end note
```

---

## 🛡️ Security

### Defense Layers

```
┌─────────────────────────────────────────────────────────────┐
│                     CORS Configuration                       │
│  Allowed: http://localhost:5173 | Methods: GET, POST         │
├─────────────────────────────────────────────────────────────┤
│                   Spring Security Filter Chain                │
│  CSRF: Disabled | Session: STATELESS | Form Login: Disabled  │
├─────────────────────────────────────────────────────────────┤
│                      JwtFilter (REST)                         │
│  Extracts Bearer token → Validates → Sets SecurityContext    │
├─────────────────────────────────────────────────────────────┤
│              JwtChannelInterceptor (WebSocket)                │
│  Intercepts STOMP CONNECT → Validates JWT → Sets Principal   │
├─────────────────────────────────────────────────────────────┤
│               CustomUserDetailsService                        │
│  Loads user from DB → Checks active/deleted → Returns details│
├─────────────────────────────────────────────────────────────┤
│                BCrypt Password Encoder                         │
│  Hashing Strength: 12 rounds                                  │
└─────────────────────────────────────────────────────────────┘
```

### Key Security Features

- **Stateless JWT** — No server-side session storage; all auth state travels with the token
- **Dual Auth Layer** — REST APIs and WebSocket connections have independent JWT validation pipelines
- **Duplicate Login Prevention** — Server rejects login if the user already has an active WebSocket session (`OnlineRepo.isOnline()`)
- **Soft Delete** — Users are never hard-deleted; `deleted` flag prevents authentication while preserving message history
- **Account Deactivation** — `isActive` flag blocks authentication without deleting the account

---

## 📡 API Overview

### Authentication APIs

| Method | Endpoint | Auth | Description |
|:-------|:---------|:-----|:------------|
| `POST` | `/auth/register` | ❌ | Register a new user account |
| `POST` | `/auth/login` | ❌ | Authenticate and receive JWT token |
| `GET` | `/auth/health` | ❌ | Server health check |

### User APIs

| Method | Endpoint | Auth | Description |
|:-------|:---------|:-----|:------------|
| `GET` | `/user/get/{userId}` | ✅ | Fetch user profile by ID |
| `GET` | `/user/current/user` | ✅ | Fetch current authenticated user |

### Conversation APIs

| Method | Endpoint | Auth | Description |
|:-------|:---------|:-----|:------------|
| `POST` | `/conversation/create` | ✅ | Get or create a 1-on-1 conversation |
| `GET` | `/conversation/get` | ✅ | Fetch user conversations (paginated) |
| `GET` | `/conversation/get/conversationSummary` | ✅ | Fetch conversation summaries with last message & unread counts |

### Message APIs

| Method | Endpoint | Auth | Description |
|:-------|:---------|:-----|:------------|
| `POST` | `/messages/get/latestMessages` | ✅ | Fetch latest messages for a conversation (paginated) |
| `POST` | `/messages/send/message/` | ✅ | Send a message via REST (fallback) |
| `POST` | `/messages/mark/read` | ✅ | Mark conversation messages as read |
| `POST` | `/messages/mark/delivered` | ✅ | Mark all pending messages as delivered |
| `GET` | `/messages/get/unreadCounts` | ✅ | Get total unread message count |

### WebSocket Endpoints

| Endpoint | Transport | Description |
|:---------|:----------|:------------|
| `/ws-sockjs` | SockJS | Primary WebSocket endpoint with SockJS fallback |
| `/ws` | Native WS | Raw WebSocket endpoint |

> [!NOTE]
> All REST endpoints are prefixed with the context path `/chat-app/v1`. For example, the full login URL is `http://localhost:8080/chat-app/v1/auth/login`.

---

## ✅ Current Features

- [x] JWT-based stateless authentication
- [x] Secure user registration with BCrypt password hashing
- [x] Automatic JWT token refresh on expiry
- [x] Spring Security filter chain with protected endpoints
- [x] WebSocket STOMP authentication via JWT Channel Interceptor
- [x] Duplicate login prevention
- [x] Real-time bidirectional messaging over STOMP/SockJS
- [x] REST API fallback for message sending
- [x] Three-state message delivery tracking (SENT → DELIVERED → READ)
- [x] Real-time delivery receipt notifications
- [x] Real-time read receipt notifications
- [x] Live typing indicators per conversation
- [x] Online / Offline presence tracking & broadcasting
- [x] Last seen timestamp persistence
- [x] Automatic bulk message delivery on user reconnect
- [x] Conversation get-or-create management
- [x] Paginated conversation summaries with unread counts
- [x] Paginated message history retrieval
- [x] Conversation search & filtering (client-side)
- [x] Unread message badge counters
- [x] In-app toast notifications for messages & connection status
- [x] Dark mode theme support
- [x] Responsive layout with collapsible sidebar
- [x] Skeleton loading placeholders
- [x] Auto-generated user avatars (DiceBear)
- [x] Optimistic UI message rendering
- [x] WebSocket auto-reconnect (5-second interval)
- [x] Database indexing for performance-critical queries
- [x] CORS configuration for cross-origin development
- [x] Protected frontend routes with authentication guards

---

## 🗺️ Future Roadmap

| Priority | Feature | Description |
|:---------|:--------|:------------|
| 🔴 High | **Group Chat** | Multi-participant conversations with admin controls |
| 🔴 High | **Media Sharing** | Image, video, and file attachments in messages |
| 🔴 High | **Push Notifications** | Browser push + mobile push notifications for offline users |
| 🟡 Medium | **Edit Messages** | Allow users to edit sent messages within a time window |
| 🟡 Medium | **Delete for Everyone** | Retract messages from all participants' views |
| 🟡 Medium | **Message Search** | Full-text search across conversation history |
| 🟡 Medium | **Voice Messages** | Record and send audio messages |
| 🟡 Medium | **Clear Chat** | Clear conversation history for a single user |
| 🟡 Medium | **Delete Conversation** | Remove conversation from the sidebar |
| 🟢 Low | **Message Reactions** | Emoji reactions on individual messages |
| 🟢 Low | **Message Forwarding** | Forward messages to other conversations |
| 🟢 Low | **Message Pinning** | Pin important messages within a conversation |
| 🟢 Low | **Archived Chats** | Archive and restore conversations |
| 🟢 Low | **User Profiles** | Editable profile pages with bio and status |
| 🟢 Low | **End-to-End Encryption** | Client-side encryption for message privacy |
| 🟢 Low | **Message Broker Scaling** | Replace SimpleBroker with RabbitMQ / Kafka for horizontal scaling |

---

## 📸 Screenshots

> Screenshots will be added in a future release. To preview the application, follow the [Getting Started](#-getting-started) guide and run the project locally.

---

## ⚡ Performance Considerations

### Current Optimizations

| Area | Implementation |
|:-----|:---------------|
| **Lazy Loading** | All JPA entity relationships use `FetchType.LAZY` to prevent N+1 queries |
| **Database Indexing** | Composite and single-column indexes on conversations, messages, and deliveries |
| **Pagination** | All list endpoints use Spring Data `Pageable` with configurable page size (default: 20) |
| **In-Memory Presence** | Online user sessions stored in `ConcurrentHashMap` — O(1) lookups with thread safety |
| **Optimistic UI** | Messages render instantly on send; delivery confirmation updates asynchronously |
| **Deduplication** | Client-side message deduplication prevents duplicate renders on reconnect |
| **Subscription Cleanup** | Active STOMP subscriptions are tracked and cleaned up to prevent memory leaks |
| **Vite Proxy** | Development API proxy eliminates CORS overhead during local development |

### Future Optimizations

| Area | Planned Improvement |
|:-----|:--------------------|
| **Message Broker** | Migrate from `SimpleBroker` to RabbitMQ or Kafka for horizontal WebSocket scaling |
| **Connection Pooling** | Add HikariCP tuning for high-concurrency database access |
| **Caching** | Redis-based caching for conversation summaries and user profiles |
| **CDN** | Static asset delivery via CDN for production deployments |
| **Database** | Read replicas for message history queries; write-optimized primary for message insertion |

---

## 🤝 Contributing

We welcome contributions! Here's how to get started:

### Development Workflow

1. **Fork** the repository

2. **Create a feature branch:**
   ```bash
   git checkout -b feature/your-feature-name
   ```

3. **Make your changes** and ensure they follow the project structure

4. **Test your changes** locally:
   ```bash
   # Backend
   cd chat-bakend/chat-bakend
   ./mvnw test

   # Frontend
   cd chat-frontend
   npm run lint
   ```

5. **Commit with a descriptive message:**
   ```bash
   git commit -m "feat: add message reactions support"
   ```

6. **Push and open a Pull Request:**
   ```bash
   git push origin feature/your-feature-name
   ```

### Contribution Guidelines

- Follow existing code style and naming conventions
- Write descriptive commit messages using [Conventional Commits](https://www.conventionalcommits.org/)
- Update documentation for any new features or API changes
- Ensure all existing tests pass before submitting a PR
- One feature per pull request — keep changes focused

### Reporting Issues

- Use [GitHub Issues](https://github.com/shi-stack-j/chat-application/issues) to report bugs or request features
- Include steps to reproduce, expected behavior, and actual behavior
- Attach screenshots or logs when applicable

---

## 📄 License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.

```
MIT License

Copyright (c) 2026 NexusChat Contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
```

---

## 👤 Author

<div align="center">

**Built with ❤️ by the NexusChat team**

[![GitHub](https://img.shields.io/badge/GitHub-shi--stack--j-181717?style=for-the-badge&logo=github)](https://github.com/shi-stack-j)

---

<sub>If you found this project useful, please consider giving it a ⭐ on GitHub!</sub>

</div>

# APIShield — Enterprise API Gateway

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.16-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16+-blue.svg)](https://www.postgresql.org/)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

**Production-grade centralized API Gateway** providing secure routing, JWT authentication, rate limiting, and observability for microservice-based applications.

---

## 🎯 Features

### Core Capabilities
- ✅ **Reverse Proxy** — Dynamic routing to downstream microservices
- ✅ **JWT Authentication** — Stateless auth with access + refresh token rotation
- ✅ **Authorization** — Role-based access control (RBAC) with Spring Security
- ✅ **Rate Limiting** — Configurable per-endpoint limits (anti-brute-force)
- ✅ **Audit Logging** — Persistent request/response logging with search API
- ✅ **Resilience** — Per-route circuit breakers, timeouts and connection limits
- ✅ **Metrics & Observability** — Prometheus metrics, health checks, centralized logging
- ✅ **OpenAPI Documentation** — Interactive Swagger UI with Bearer auth

### Security Hardening
- 🔒 **Strong JWT Secrets** — Required at startup; weak or published values are refused
- 🔒 **BCrypt Strength 13** — GPU-resistant password hashing (2026 standard)
- 🔒 **Soft-Delete Users** — Preserves audit trail integrity
- 🔒 **No PII in Logs** — Uses user IDs instead of emails
- 🔒 **Authorization Header Stripping** — Prevents JWT leakage to downstream
- 🔒 **Refresh Token Protection** — Stored as digests; reuse of a rotated token ends all sessions
- 🔒 **Request Body Size Limits** — 10 MB by default (DoS prevention)
- 🔒 **X-Forwarded-For Validation** — Honoured only from configured proxies
- 🔒 **Rate Limit Memory Safety** — Auto-cleanup prevents memory leaks

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                       API Gateway (Port 8080)                │
│  ┌────────────────────────────────────────────────────────┐ │
│  │  Filters: Request Logging → JWT Auth → Rate Limit     │ │
│  └────────────────────────────────────────────────────────┘ │
│  ┌────────────────────────────────────────────────────────┐ │
│  │  Routes:                                                │ │
│  │    /api/v1/auth/**       → Auth Service (register/login)│ │
│  │    /api/v1/users/**      → User Management             │ │
│  │    /api/v1/routes/**     → Route Admin (ADMIN only)    │ │
│  │    /api/v1/proxy/**      → Downstream Microservices    │ │
│  │    /api/v1/audit-logs/** → Audit Search (ADMIN only)   │ │
│  └────────────────────────────────────────────────────────┘ │
│  ┌────────────────────────────────────────────────────────┐ │
│  │  Database: PostgreSQL (Flyway migrations)              │ │
│  │    - users, roles, user_roles                          │ │
│  │    - refresh_tokens (rotation + revocation)            │ │
│  │    - gateway_routes (dynamic routing config)           │ │
│  │    - audit_logs (append-only request history)          │ │
│  └────────────────────────────────────────────────────────┘ │
└─────────────────────────────────────────────────────────────┘
                              ↓
            ┌─────────────────┴─────────────────┐
            ↓                                    ↓
    ┌──────────────┐                    ┌──────────────┐
    │ User Service │                    │ Order Service│
    │ (Port 8081)  │                    │ (Port 8082)  │
    └──────────────┘                    └──────────────┘
```

---

## 📋 Prerequisites

- **Java 21+** (OpenJDK or Oracle JDK)
- **PostgreSQL 14+** (with database `api_gateway_db`)
- **Maven 3.9+** (bundled via Maven Wrapper)
- **Git** (for version control)

---

## 🚀 Quick Start

### 1. Clone the Repository

```bash
git clone https://github.com/yourusername/api-gateway.git
cd api-gateway
```

### 2. Create PostgreSQL Database

```sql
CREATE DATABASE api_gateway_db;
CREATE USER gateway_user WITH ENCRYPTED PASSWORD 'your_secure_password';
-- Flyway creates the tables, so the user must own the database (required on PostgreSQL 15+)
ALTER DATABASE api_gateway_db OWNER TO gateway_user;
```

### 3. Configure Environment Variables

**Windows (PowerShell):**
```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/api_gateway_db"
$env:DB_USERNAME="gateway_user"
$env:DB_PASSWORD="your_secure_password"
$bytes = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
# Creates the first administrator; only needed on the first start
$env:BOOTSTRAP_ADMIN_EMAIL="admin@example.com"
$env:BOOTSTRAP_ADMIN_PASSWORD="at-least-12-characters"
```

**Linux/macOS (Bash):**
```bash
export DB_URL="jdbc:postgresql://localhost:5432/api_gateway_db"
export DB_USERNAME="gateway_user"
export DB_PASSWORD="your_secure_password"
export JWT_SECRET="$(openssl rand -base64 48)"
# Creates the first administrator; only needed on the first start
export BOOTSTRAP_ADMIN_EMAIL="admin@example.com"
export BOOTSTRAP_ADMIN_PASSWORD="at-least-12-characters"
```

> Keep the same `JWT_SECRET` across restarts and instances: changing it invalidates all access tokens.

> **⚠️ SECURITY WARNING:** Never commit `JWT_SECRET` to version control. Use environment variables or a secret manager (AWS Secrets Manager, HashiCorp Vault, etc.).

### 4. Run the Application

```bash
# Using Maven Wrapper (Windows)
.\mvnw.cmd spring-boot:run

# Using Maven Wrapper (Linux/macOS)
./mvnw spring-boot:run
```

The application starts on **http://localhost:8080**

---

## 📖 API Documentation

Once running, access the interactive API documentation:

- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **OpenAPI JSON:** http://localhost:8080/api-docs

### Authentication Flow

1. **Register:** `POST /api/v1/auth/register`
   ```json
   {
     "email": "user@example.com",
     "password": "SecurePass123!",
     "firstName": "Ebi",
     "lastName": "Samuel"
   }
   ```
   Response includes `accessToken` and `refreshToken`.

2. **Login:** `POST /api/v1/auth/login`
   ```json
   {
     "email": "user@example.com",
     "password": "SecurePass123!"
   }
   ```

3. **Use Access Token:** Add header to all protected endpoints:
   ```
   Authorization: Bearer <accessToken>
   ```

4. **Refresh Token:** `POST /api/v1/auth/refresh` (when access token expires)
   ```json
   {
     "refreshToken": "<refreshToken>"
   }
   ```

5. **Logout:** `POST /api/v1/auth/logout` (revokes all refresh tokens)

---

## 🔧 Configuration

### Key Configuration Files

| File | Purpose |
|------|---------|
| `src/main/resources/application.yaml` | Main configuration (database, JWT, rate limiting) |
| `src/main/resources/application-prod.yaml` | Overrides for `SPRING_PROFILES_ACTIVE=prod` |
| `src/main/resources/db/migration/V1_*.sql` | Flyway database migrations |
| `pom.xml` | Maven dependencies and build configuration |

### Environment Variables

| Variable | Default | Description |
|----------|---------|-------------|
| `DB_URL` | `jdbc:postgresql://localhost:5432/api_gateway_db` | Database connection URL |
| `DB_USERNAME` | `postgres` | Database username |
| `DB_PASSWORD` | *(none)* | Database password |
| `DB_POOL_SIZE` | `10` | Maximum database connections per instance |
| `JWT_SECRET` | *(none, required)* | HMAC signing key (min 32 bytes) |
| `JWT_ACCESS_EXPIRATION` | `900000` | Access token TTL in ms (15 min) |
| `JWT_REFRESH_EXPIRATION` | `604800000` | Refresh token TTL in ms (7 days) |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | *(none)* | First administrator, created only if none exists |
| `SERVER_PORT` | `8080` | HTTP server port |
| `MANAGEMENT_PORT` | `9090` | Health and metrics port (`prod` profile only) |
| `TRUSTED_PROXIES` | `127.0.0.1,::1` | Load balancer IPs/CIDRs whose `X-Forwarded-For` is believed |
| `CORS_ALLOWED_ORIGINS` | localhost:3000, :4200 | Allowed browser origins (none by default in `prod`) |
| `RATE_LIMIT_DEFAULT_PER_MINUTE` | `60` | Limit per user, or per IP when unauthenticated |
| `RATE_LIMIT_AUTH_PER_MINUTE` | `10` | Limit per IP on `/api/v1/auth/**` |
| `USER_SERVICE_URL`, `ORDER_SERVICE_URL` | *(none)* | Override the target URI stored for that route |
| `PROXY_CONNECT_TIMEOUT`, `PROXY_RESPONSE_TIMEOUT` | `5s`, `30s` | Downstream timeouts |
| `PROXY_MAX_CONNECTIONS_PER_HOST` | `50` | Concurrent requests per downstream host |
| `PROXY_MAX_REQUEST_BODY` | `10MB` | Larger requests get a 413 |
| `LOG_LEVEL` | `INFO` | Level for this application's own loggers |

### Rate Limiting

Each user (or IP, when unauthenticated) may burst up to the per-minute limit, which then refills
steadily. Authentication endpoints have a separate per-IP budget.

**Note:** Counters are held in memory per instance. With N instances the effective limit is up to
N times the configured one; use a shared store such as Redis if you need an exact global limit.

> Behind a load balancer you **must** set `TRUSTED_PROXIES`. Otherwise every client appears to have
> the balancer's IP and they all share one limit.

### Dynamic Routes

A request goes to the route with the most specific matching `path_pattern`. If no pattern matches,
the first segment after `/proxy/` is tried as a route ID. `strip_prefix` is the number of leading
path segments to remove: with `3`, `/api/v1/proxy/users/1` is forwarded as `/users/1`.

Downstream services receive these headers and never the JWT. Client-supplied values are discarded,
but the headers are only trustworthy if the services are **unreachable except through the gateway**:

| Header | Content |
|--------|---------|
| `X-Auth-User-Id`, `X-Auth-Roles` | Authenticated user and comma-separated roles |
| `X-Forwarded-For`, `-Proto`, `-Host` | Original client IP, scheme and host |
| `X-Request-ID` | Correlation ID, also returned to the client and written to the logs |

| Gateway response | Meaning |
|------------------|---------|
| `502` / `504` | Service unreachable / did not respond in time |
| `503` | Route disabled, circuit breaker open, or connection limit reached |

Routes are stored in the `gateway_routes` table and can be managed via:

- **Admin API:** `POST /api/v1/routes` (requires `ROLE_ADMIN`)
- **Direct DB Insert** (picked up within 10 seconds):
  ```sql
  INSERT INTO gateway_routes (route_id, service_name, uri, path_pattern, strip_prefix, enabled)
  VALUES ('payment-service', 'Payment Service', 'http://localhost:8083', '/api/v1/proxy/payments/**', 3, true);
  ```

---

## 📊 Monitoring & Observability

### Actuator Endpoints

| Endpoint | Purpose | Access |
|----------|---------|--------|
| `/actuator/health` | Health check | Public |
| `/actuator/info` | App info | Public |
| `/actuator/metrics` | Application metrics | Admin only |
| `/actuator/health/liveness`, `/readiness` | Orchestrator probes | Public |
| `/actuator/prometheus` | Prometheus metrics | Admin only; open on the management port |

With the `prod` profile all of these move to `MANAGEMENT_PORT` (9090). Do not expose that port publicly.

### Centralized Logging

Application logs are written to:
- **Default profile:** console and `logs/api-gateway.log` (rotated automatically)
- **`prod` profile:** JSON (ECS) on `STDOUT` only

### Audit Logs

All HTTP requests except health probes and metric scrapes are logged to the `audit_logs` table:

```sql
SELECT * FROM audit_logs 
WHERE user_email = 'user@example.com' 
  AND created_date_time >= NOW() - INTERVAL '24 hours'
ORDER BY created_date_time DESC;
```

**Admin API:** `GET /api/v1/audit-logs?userEmail=...&statusCode=...&from=...&to=...`

---

## 🗄️ Database Schema

### Core Tables

- **`users`** — User accounts with soft-delete support
- **`roles`** — Authority definitions (ROLE_ADMIN, ROLE_USER, ROLE_VIEWER)
- **`user_roles`** — Many-to-many user ↔ role mapping
- **`refresh_tokens`** — Persisted tokens supporting rotation and revocation
- **`gateway_routes`** — Dynamic reverse-proxy routing configuration
- **`audit_logs`** — Immutable request history (append-only)

### Migrations

Flyway automatically applies migrations on startup:

```
src/main/resources/db/migration/
├── V1_001__create_roles_table.sql
├── V1_002__create_users_table.sql
├── V1_003__create_user_roles_table.sql
├── V1_004__create_refresh_tokens_table.sql
├── V1_005__create_gateway_routes_table.sql
├── V1_006__create_audit_logs_table.sql
├── V1_007__harden_refresh_tokens.sql
├── V1_008__allow_email_reuse_after_soft_delete.sql
└── V1_009__relax_audit_log_method_check.sql
```

**Important:** Never modify applied migrations. Create new migrations for schema changes.

---

## 🧪 Testing

### Run All Tests

Integration tests start their own PostgreSQL; neither Docker nor a local database is needed.

```bash
# Windows
.\mvnw.cmd test

# Linux/macOS
./mvnw test
```

### Build Without Tests

```bash
.\mvnw.cmd package -DskipTests
```

The packaged JAR is created at: `target/api-gateway-0.0.1-SNAPSHOT.jar`

---

## 🐳 Docker Deployment

```bash
cp .env.example .env      # then set DB_PASSWORD, JWT_SECRET and the bootstrap admin
docker compose up --build
```

The image runs as a non-root user with the `prod` profile: Swagger is disabled, and health and
metrics are on port 9090.

---

## 🔐 Security Best Practices

### Production Checklist

- [ ] **Use the `prod` profile** — `SPRING_PROFILES_ACTIVE=prod` (the Docker image does this)
- [ ] **Remove the bootstrap admin variables** after the first start
- [ ] **Terminate HTTPS** at the load balancer and set `TRUSTED_PROXIES` to its address range
- [ ] **Set `CORS_ALLOWED_ORIGINS`** to your frontends
- [ ] **Keep port 9090 and the downstream services internal**
- [ ] **Secrets Management** — Use AWS Secrets Manager, HashiCorp Vault, or Azure Key Vault
- [ ] **Database Encryption** — Enable PostgreSQL TLS connections
- [ ] **Audit log retention** — `audit_logs` grows with every request; partition or archive it
- [ ] **Rate Limiting** — Move counters to Redis if running several instances

### Vulnerability Disclosure

Report security issues to: **security@yourcompany.com**  
Do **not** create public GitHub issues for vulnerabilities.

---

## 📦 Project Structure

```
api-gateway/
├── src/main/java/ebi/api_gateway/
│   ├── auth/                  # Authentication module (register, login, refresh)
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── entity/
│   │   ├── repository/
│   │   └── service/
│   ├── user/                  # User management module
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── entity/
│   │   ├── mapper/
│   │   ├── repository/
│   │   └── service/
│   ├── gateway/               # Reverse proxy routing
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── entity/
│   │   ├── mapper/
│   │   ├── repository/
│   │   └── service/
│   ├── logging/               # Audit logging
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── entity/
│   │   ├── mapper/
│   │   ├── repository/
│   │   └── service/
│   ├── filter/                # Rate limiting, request logging
│   ├── security/              # JWT, authentication filters
│   ├── config/                # Spring configuration
│   ├── common/                # Shared DTOs, entities
│   ├── exception/             # Global exception handling
│   └── scheduler/             # Background jobs (token cleanup)
├── src/main/resources/
│   ├── db/migration/          # Flyway SQL migrations
│   └── application.yaml       # Configuration
├── src/test/java/             # Unit and integration tests
├── pom.xml                    # Maven build configuration
└── README.md                  # This file
```

---

## 🛠️ Technology Stack

| Layer | Technology |
|-------|-----------|
| **Language** | Java 21 |
| **Framework** | Spring Boot 3.5.16 |
| **Security** | Spring Security 6.x + JWT (JJWT 0.12.7) |
| **Database** | PostgreSQL 16+ |
| **ORM** | Spring Data JPA + Hibernate |
| **Migrations** | Flyway |
| **Validation** | Jakart Bean Validation |
| **Mapping** | MapStruct 1.6.3 |
| **API Docs** | Springdoc OpenAPI 2.8.17 |
| **Metrics** | Micrometer + Prometheus |
| **Build Tool** | Maven 3.9+ |
| **Testing** | JUnit 5 + Mockito + embedded PostgreSQL |

---

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/amazing-feature`
3. Commit changes: `git commit -m 'Add amazing feature'`
4. Push to branch: `git push origin feature/amazing-feature`
5. Open a Pull Request

### Code Standards

- Follow existing code style (see `requirements.md`)
- Write unit tests for new features
- Update API documentation (Swagger annotations)
- Add Flyway migration for schema changes
- Never commit secrets or credentials

---

## 📄 License

This project is licensed under the **MIT License**. See [LICENSE](LICENSE) file for details.

---



---

## 🙏 Acknowledgments

Built following enterprise-grade standards inspired by:
- Spring Cloud Gateway
- Netflix Zuul
- Kong Gateway
- AWS API Gateway

---

**Made with ❤️ by the Ebi**


# APIShield — Enterprise API Gateway

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.4-brightgreen.svg)](https://spring.io/projects/spring-boot)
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
- ✅ **Metrics & Observability** — Prometheus metrics, health checks, centralized logging
- ✅ **OpenAPI Documentation** — Interactive Swagger UI with Bearer auth

### Security Hardening
- 🔒 **Strong JWT Secrets** — Validates 256-bit minimum at startup
- 🔒 **BCrypt Strength 13** — GPU-resistant password hashing (2026 standard)
- 🔒 **Soft-Delete Users** — Preserves audit trail integrity
- 🔒 **No PII in Logs** — Uses user IDs instead of emails
- 🔒 **Authorization Header Stripping** — Prevents JWT leakage to downstream
- 🔒 **Request Body Size Limits** — 10 MB hard limit (DoS prevention)
- 🔒 **X-Forwarded-For Validation** — IP spoofing protection
- 🔒 **Rate Limit Memory Safety** — Auto-cleanup prevents memory leaks

---

## 🏗️ Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                       API Gateway (Port 8080)                │
│  ┌────────────────────────────────────────────────────────┐ │
│  │  Filters: Rate Limit → Request Logging → JWT Auth     │ │
│  └────────────────────────────────────────────────────────┘ │
│  ┌────────────────────────────────────────────────────────┐ │
│  │  Routes:                                                │ │
│  │    /api/v1/auth/**       → Auth Service (register/login)│ │
│  │    /api/v1/users/**      → User Management             │ │
│  │    /api/v1/routes/**     → Route Admin (ADMIN only)    │ │
│  │    /api/v1/proxy/{id}/** → Downstream Microservices    │ │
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
GRANT ALL PRIVILEGES ON DATABASE api_gateway_db TO gateway_user;
```

### 3. Configure Environment Variables

**Windows (PowerShell):**
```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/api_gateway_db"
$env:DB_USERNAME="gateway_user"
$env:DB_PASSWORD="your_secure_password"
$env:JWT_SECRET="ThisMustBeAtLeast32CharactersLongForHMACSHA256Security!!"
```

**Linux/macOS (Bash):**
```bash
export DB_URL="jdbc:postgresql://localhost:5432/api_gateway_db"
export DB_USERNAME="gateway_user"
export DB_PASSWORD="your_secure_password"
export JWT_SECRET="ThisMustBeAtLeast32CharactersLongForHMACSHA256Security!!"
```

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
| `src/main/resources/db/migration/V1_*.sql` | Flyway database migrations |
| `pom.xml` | Maven dependencies and build configuration |

### Environment Variables

| Variable | Default | Description |
|----------|---------|-------------|
| `DB_URL` | `jdbc:postgresql://localhost:5432/api_gateway_db` | Database connection URL |
| `DB_USERNAME` | `postgres` | Database username |
| `DB_PASSWORD` | `postgres` | Database password |
| `JWT_SECRET` | *(See warning below)* | HMAC-SHA256 signing key (min 32 chars) |
| `JWT_ACCESS_EXPIRATION` | `900000` | Access token TTL in ms (15 min) |
| `JWT_REFRESH_EXPIRATION` | `604800000` | Refresh token TTL in ms (7 days) |
| `SERVER_PORT` | `8080` | HTTP server port |

> **⚠️ JWT_SECRET MUST BE CHANGED IN PRODUCTION!**  
> The default value in `application.yaml` is for development only. Generate a strong secret:
> ```bash
> openssl rand -base64 32
> ```

### Rate Limiting

Configure in `application.yaml`:

```yaml
rate-limiting:
  enabled: true
  default-requests-per-minute: 60     # General endpoints
  auth-requests-per-minute: 10        # Auth endpoints (anti-brute-force)
```

**Note:** Current implementation uses in-memory storage. For multi-instance deployments, replace with Redis.

### Dynamic Routes

Routes are stored in the `gateway_routes` table and can be managed via:

- **Admin API:** `POST /api/v1/routes` (requires `ROLE_ADMIN`)
- **Direct DB Insert:**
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
| `/actuator/prometheus` | Prometheus metrics | Admin only |

### Centralized Logging

Application logs are written to:
- **Console:** `STDOUT` (structured format)
- **File:** `logs/api-gateway.log` (rotated automatically)

### Audit Logs

All HTTP requests are logged to the `audit_logs` table:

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
└── V1_006__create_audit_logs_table.sql
```

**Important:** Never modify applied migrations. Create new migrations for schema changes.

---

## 🧪 Testing

### Run All Tests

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

### Build Docker Image

```dockerfile
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/api-gateway-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

```bash
docker build -t api-gateway:latest .
docker run -p 8080:8080 \
  -e DB_URL=jdbc:postgresql://host.docker.internal:5432/api_gateway_db \
  -e DB_USERNAME=gateway_user \
  -e DB_PASSWORD=your_password \
  -e JWT_SECRET=your_secret \
  api-gateway:latest
```

### Docker Compose

```yaml
version: '3.8'
services:
  postgres:
    image: postgres:16-alpine
    environment:
      POSTGRES_DB: api_gateway_db
      POSTGRES_USER: gateway_user
      POSTGRES_PASSWORD: gateway_pass
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data

  api-gateway:
    build: .
    ports:
      - "8080:8080"
    environment:
      DB_URL: jdbc:postgresql://postgres:5432/api_gateway_db
      DB_USERNAME: gateway_user
      DB_PASSWORD: gateway_pass
      JWT_SECRET: YourProductionSecretKeyMustBeAtLeast32Characters!!
    depends_on:
      - postgres

volumes:
  pgdata:
```

Run with: `docker-compose up`

---

## 🔐 Security Best Practices

### Production Checklist

- [ ] **Change JWT_SECRET** — Generate strong 256-bit key
- [ ] **Enable HTTPS** — Use TLS 1.3 with valid certificate
- [ ] **Configure Trusted Proxies** — Update `X-Forwarded-For` validation in `ProxyService` and `RateLimitFilter`
- [ ] **Review CORS Origins** — Set allowed origins in `application.yaml`
- [ ] **Enable WAF** — Use AWS WAF, Cloudflare, or similar
- [ ] **Rotate Secrets** — Implement key rotation strategy
- [ ] **Database Encryption** — Enable PostgreSQL TLS connections
- [ ] **Secrets Management** — Use AWS Secrets Manager, HashiCorp Vault, or Azure Key Vault
- [ ] **Rate Limiting** — Replace in-memory implementation with Redis for multi-instance
- [ ] **Circuit Breaker** — Add Resilience4j for downstream service resilience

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
| **Framework** | Spring Boot 3.3.4 |
| **Security** | Spring Security 6.x + JWT (JJWT 0.12.6) |
| **Database** | PostgreSQL 16+ |
| **ORM** | Spring Data JPA + Hibernate |
| **Migrations** | Flyway |
| **Validation** | Jakart Bean Validation |
| **Mapping** | MapStruct 1.5.5 |
| **API Docs** | Springdoc OpenAPI 2.6.0 |
| **Metrics** | Micrometer + Prometheus |
| **Build Tool** | Maven 3.9+ |
| **Testing** | JUnit 5 + Mockito + H2 (in-memory) |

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


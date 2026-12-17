# Secure AI Gateway

### Multi-Tenant AI Agent & High-Concurrency API Gateway with Sliding-Window Rate Limiting and Outbound PII Firewall

A self-hosted AI API gateway designed to provide centralized authentication, tenant-level usage control, request management, privacy protection and monitoring between client applications and AI providers.

Built using **Java 21, Spring Boot, Redis, PostgreSQL, Docker, Nginx, Prometheus and Ollama**.

> **Project Status:** Active development. This project demonstrates a working gateway implementation and its core security and operational features. It is not yet independently security-audited or certified for production deployment.

**GitHub Repository:** https://github.com/selvamaruthi1152-hub/secure-ai-gateway

---

## 1. Project Overview

As AI applications become increasingly common, organizations may need to manage multiple applications, users or customers accessing AI services.

Allowing every application to communicate directly with an AI provider can make it difficult to maintain centralized authentication, control resource consumption, protect sensitive information and monitor usage.

**Secure AI Gateway addresses this architectural problem by introducing an intermediate gateway layer between client applications and AI providers.**

Instead of allowing clients to communicate directly with an AI service, requests pass through the gateway, where authentication, rate limiting, concurrency management and sensitive-data redaction are applied before the request reaches the provider.

The gateway also maintains request metadata and exposes monitoring information through an administrative dashboard.

### Primary Objectives

- Implement a multi-tenant authentication mechanism.
- Control API usage through distributed sliding-window rate limiting.
- Manage simultaneous requests using distributed concurrency control.
- Redact supported sensitive information before sending requests to AI providers.
- Provide centralized API-key and tenant management.
- Maintain request-level operational audit records.
- Monitor gateway activity through Prometheus.
- Support local AI inference using Ollama.

---

## 2. Key Features

### 2.1 Multi-Tenant Authentication

The gateway supports multiple independent tenants.

Each tenant can have its own API keys and usage limits.

Features:
- Tenant registration and management.
- Individual API keys for tenants.
- API-key authentication using bearer tokens.
- Secure API-key generation.
- SHA-256 hash storage instead of storing raw API keys.
- Tenant activation, suspension and revocation.
- API-key revocation.

The full API key is displayed only once during creation.

### 2.2 Sliding-Window Rate Limiting

The gateway uses Redis to implement distributed sliding-window rate limiting.

Instead of relying only on a fixed time interval, request timestamps are tracked in Redis to calculate usage within configured time windows.

Implementation:
- Redis sorted sets maintain request timestamps.
- Lua scripts perform rate-limit operations atomically.
- Short-window and sustained-window limits are checked.
- Limits are applied per tenant.
- Rejected requests receive HTTP 429 responses.

This helps prevent individual tenants from consuming excessive gateway resources.

### 2.3 Distributed Concurrency Control

Rate limiting controls how frequently requests arrive. Concurrency control manages how many requests can execute simultaneously.

The gateway uses Redis-based concurrency leases.

Features:
- Global concurrency limit.
- Tenant-specific concurrency limit.
- Atomic lease acquisition and release.
- Lease expiration to recover from interrupted requests.

Current development defaults:
- Global concurrency: 2 requests.
- Per-tenant concurrency: 1 request.

These are development configuration values, not guaranteed production capacity limits.

### 2.4 Outbound PII Firewall

Before a request reaches the AI provider, the gateway processes message content through its PII detection and redaction layer.

The current implementation uses pattern-based detection for supported information, including:

- Email addresses.
- Indian mobile-number patterns and international phone-number patterns.
- Aadhaar-like 12-digit number patterns.
- Payment-card-like numbers that pass a Luhn checksum.

Detected information is replaced with redaction labels.

Examples:

| Detected Information | Replacement |
|---|---|
| Email address | `[EMAIL_REDACTED]` |
| Phone number | `[PHONE_REDACTED]` |
| Aadhaar-like number | `[AADHAAR_REDACTED]` |
| Card-like number | `[CARD_REDACTED]` |

The gateway also records the number of redactions performed for each request.

**Important:** This is a pattern-based PII protection mechanism, not a complete Data Loss Prevention (DLP) solution. It may miss sensitive information or incorrectly identify non-sensitive values. It should not be treated as a guarantee of privacy or regulatory compliance.

### 2.5 AI Provider Integration

The gateway uses a provider abstraction layer to separate request processing from provider-specific communication.

Currently supported providers:

**Mock Provider**
- Returns simulated responses.
- Useful for testing the gateway without running an AI model.

**Ollama Provider**
- Connects to a locally hosted Ollama service.
- Sends sanitized messages to the configured model.
- Supports local AI inference without requiring a paid external AI API.

Current example model:

`qwen3:4b-instruct`

The model runs through Ollama on the host machine. It is not packaged inside the backend container.

### 2.6 Request Auditing

The gateway records operational metadata for requests under the `/v1/` API route.

Recorded information includes:

- Request ID.
- Tenant ID, when available.
- HTTP method.
- Endpoint.
- HTTP response status.
- Processing duration.
- Provider and model information.
- PII redaction count.
- Request outcome category.

The audit system is designed to record metadata rather than prompt contents or raw API keys.

### 2.7 Monitoring and Admin Dashboard

A browser-based administrative dashboard provides centralized visibility and management.

Dashboard modules:

| Module | Functionality |
|---|---|
| Overview | Request statistics and gateway metrics |
| Request Activity | Request history, status filters and pagination |
| Tenants | Register, view, suspend and activate tenants |
| API Keys | Create and revoke tenant API keys |
| Monitoring | Access Prometheus metrics |

The dashboard uses HTML, CSS and JavaScript without requiring an external frontend framework.

---

## 3. System Architecture

The gateway acts as an intermediate layer between client applications and AI services.

```text
                 CLIENT APPLICATIONS
                          |
                          |
                          v
                +-------------------+
                |       NGINX       |
                | Reverse Proxy     |
                | Dashboard Hosting |
                +---------+---------+
                          |
                          v
                +-------------------+
                |  SPRING BOOT API  |
                |                   |
                | Authentication    |
                | Request Validation|
                | Rate Limiting     |
                | Concurrency       |
                | PII Firewall      |
                | Provider Layer    |
                | Request Auditing  |
                +----+----+----+----+
                     |    |    |
          +----------+    |    +------------+
          |               |                 |
          v               v                 v
    +------------+  +-----------+     +------------+
    | PostgreSQL |  |   Redis   |     |  Ollama    |
    |            |  |           |     |            |
    | Tenants    |  | Rate Limit|     | Local AI   |
    | API Keys   |  | Windows   |     | Inference  |
    | Audit Data |  | Leases    |     |            |
    +------------+  +-----------+     +------------+

                +-------------------+
                |    PROMETHEUS     |
                | Metrics Collection|
                +-------------------+
```

### Component Responsibilities

| Component | Responsibility |
|---|---|
| Nginx | Serves the frontend and forwards API requests to the backend |
| Spring Boot | Main gateway application and request-processing pipeline |
| PostgreSQL | Stores tenant information, API-key metadata and audit records |
| Redis | Handles distributed rate limiting and concurrency management |
| Ollama | Provides local AI model inference |
| Prometheus | Collects and stores backend metrics |
| Docker Compose | Manages the application services and networking |

---

## 4. Request Processing Workflow

A typical request follows this sequence:

**Step 1 – Client Request**

The client sends a chat-completion request through the Nginx reverse proxy.

**Step 2 – Request Identification**

The request-context filter generates a unique request ID and starts measuring processing time.

**Step 3 – Authentication**

The authentication filter validates the tenant API key and identifies the associated tenant.

Invalid credentials are rejected.

**Step 4 – Rate Limiting**

The rate-limit filter checks the tenant's request history in Redis.

If the configured limit is exceeded, the gateway rejects the request.

**Step 5 – Concurrency Control**

The concurrency filter attempts to acquire global and tenant-specific concurrency leases.

If capacity is unavailable, the request is rejected.

**Step 6 – Request Validation**

The controller validates the incoming request structure and required fields.

**Step 7 – PII Detection and Redaction**

Message content is processed by the PII firewall.

Supported sensitive information is replaced before provider communication.

**Step 8 – AI Provider Communication**

The sanitized request is forwarded to the configured provider, such as Ollama.

**Step 9 – Response Handling**

The provider response is processed and returned to the client.

**Step 10 – Request Auditing**

The gateway records request metadata, processing duration, response status and redaction information.

Audit writes are queued on a bounded asynchronous executor so database latency is not added to the client response path. Audit failures are logged and never replace the original API response.

---

## 5. Technology Stack

| Category | Technology | Purpose |
|---|---|---|
| Programming Language | Java 21 | Backend development |
| Backend Framework | Spring Boot 3.5.7 | REST API and application architecture |
| Security | Spring Security | Authentication and security filters |
| Database | PostgreSQL 17 | Persistent application data |
| Database Migration | Flyway | Database schema versioning |
| ORM | Spring Data JPA | Tenant and API-key persistence |
| SQL Access | Spring JDBC | Request audit operations |
| Distributed Cache | Redis 7 | Rate limiting and concurrency control |
| Reverse Proxy | Nginx | Request routing and frontend hosting |
| Monitoring | Prometheus 3.5.0 | Metrics collection |
| Metrics Integration | Spring Boot Actuator and Micrometer | Application monitoring |
| AI Runtime | Ollama | Local AI inference |
| AI Model | Qwen3 4B Instruct | Local language model |
| Frontend | HTML5, CSS3, JavaScript | Administrative dashboard |
| Containerization | Docker | Service containerization |
| Orchestration | Docker Compose | Multi-container management |
| Testing | JUnit and Spring Boot Test | Backend testing |

---

## 6. Project Structure

```text
secure-ai-gateway/
│
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/securegateway/
│       │   │   ├── controller/
│       │   │   ├── tenant/
│       │   │   ├── security/
│       │   │   ├── ratelimit/
│       │   │   ├── concurrency/
│       │   │   ├── pii/
│       │   │   ├── provider/
│       │   │   ├── audit/
│       │   │   └── service/
│       │   │
│       │   └── resources/
│       │       ├── application.properties
│       │       └── db/migration/
│       │
│       └── test/
│
├── frontend/
│   ├── index.html
│   ├── style.css
│   └── app.js
│
├── monitoring/
│   └── prometheus.yml
│
├── nginx/
│   └── nginx.conf
│
├── .env.example
├── .gitignore
├── compose.yaml
└── README.md
```

---

## 7. Installation and Setup

### Prerequisites

- Docker Engine.
- Docker Compose plugin.
- Git.
- Internet connection for downloading Docker images and dependencies.

For local AI inference:

- Ollama installed on the host machine.
- The required model downloaded.
- Sufficient CPU and memory for the selected model.

The backend is built inside a Docker Maven build stage, so installing Java and Maven on the host is not required for the normal Docker Compose deployment.

### Step 1 – Clone the Repository

```bash
git clone https://github.com/selvamaruthi1152-hub/secure-ai-gateway.git

cd secure-ai-gateway
```

### Step 2 – Configure Environment Variables

Create your environment file:

```bash
cp .env.example .env
chmod 600 .env
```

Edit the file:

```bash
nano .env
```

Replace every placeholder password and secret with unique, strong values.

You can generate random secrets on Linux using:

```bash
openssl rand -hex 32
```

Generate separate values for:

- PostgreSQL password.
- Redis password.
- Gateway administrator key.

**Never upload `.env` to GitHub.** Only `.env.example` containing placeholder values should be committed.

### Step 3 – Select the AI Provider

For the first run, use the mock provider:

```env
GATEWAY_PROVIDER=mock
```

This allows the gateway to run without installing an AI model.

For actual AI inference, configure Ollama as explained in the next section.

### Step 4 – Build and Start Services

```bash
docker compose up -d --build
```

Check the containers:

```bash
docker compose ps
```

View backend logs:

```bash
docker compose logs -f backend
```

### Step 5 – Access the Application

| Service | Address |
|---|---|
| Admin Dashboard | http://localhost:8081 |
| Gateway Health | http://localhost:8081/health |
| Prometheus | http://localhost:9090 |

The dashboard requires the administrator key configured in `.env`.

---

## 8. Ollama Configuration

Ollama runs separately on the host machine in the current development setup.

### Install Ollama

Official download:

https://ollama.com/download

Download the example model:

```bash
ollama pull qwen3:4b-instruct
```

Verify the installed model:

```bash
ollama list
```

Configure `.env`:

```env
GATEWAY_PROVIDER=ollama
OLLAMA_MODEL=qwen3:4b-instruct
OLLAMA_BASE_URL=http://host.docker.internal:11434
```

**Important networking consideration:**

`host.docker.internal` resolves to the Docker host through the `extra_hosts` entry in `compose.yaml`. It is more portable than a hard-coded bridge IP such as `172.21.0.1`.

The backend container cannot access Ollama on the host through `localhost:11434`, because localhost inside the container refers to the container itself.

Configure `OLLAMA_BASE_URL` to an address reachable from the backend container.

Also ensure that Ollama is listening on an appropriate interface and that host firewall rules restrict access to trusted systems. Do not expose an unauthenticated Ollama endpoint to the public internet.

After changing the provider configuration:

```bash
docker compose up -d --build backend
```

---

## 9. API Documentation

### Chat Completion Endpoint

**Endpoint:**

```http
POST /v1/chat/completions
```

**Full URL:**

```text
http://localhost:8081/v1/chat/completions
```

**Authentication:**

```http
Authorization: Bearer YOUR_TENANT_API_KEY
Content-Type: application/json
```

**Example Request:**

```bash
curl -X POST http://localhost:8081/v1/chat/completions \
  -H "Authorization: Bearer YOUR_TENANT_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "qwen3:4b-instruct",
    "messages": [
      {
        "role": "user",
        "content": "Explain how an API gateway works."
      }
    ],
    "max_tokens": 100
  }'
```

### Request Fields

| Field | Type | Description |
|---|---|---|
| model | String | Requested model identifier |
| messages | Array | Conversation messages |
| messages[].role | String | system, user or assistant |
| messages[].content | String | Message content |
| max_tokens | Integer | Optional maximum response token setting (defaults to 1024) |

The current request validation allows:

- 1–100 messages.
- Message content up to 32,000 characters.
- Model names up to 100 characters.
- `max_tokens` between 1 and 8192.

### Useful Response Headers

- `X-Request-ID`
- `X-Process-Time` (processing time in seconds)
- `X-RateLimit-Limit`
- `X-RateLimit-Remaining`
- `X-RateLimit-Window`
- `X-RateLimit-Short-Limit`
- `X-RateLimit-Short-Remaining`
- `Retry-After` when rate-limited.

### Common HTTP Status Codes

| Status | Meaning |
|---|---|
| 200 | Request successful |
| 400 | Invalid request |
| 401 | Authentication failed |
| 403 | Tenant access forbidden |
| 405 | HTTP method not supported |
| 429 | Rate limit or tenant concurrency limit exceeded |
| 502 | Provider error |
| 503 | Provider, Redis or global capacity unavailable |
| 504 | Provider timeout |

---

## 10. Administrative API

Administrative endpoints require the `X-Admin-Key` header.

The key must match `GATEWAY_ADMIN_KEY` configured in `.env`.

Base URL:

```text
http://localhost:8081/api/v1
```

| Method | Endpoint | Description |
|---|---|---|
| POST | `/tenants` | Register a tenant |
| GET | `/tenants` | List tenants |
| GET | `/tenants/{tenantId}` | Retrieve tenant information |
| PUT | `/tenants/{tenantId}/status` | Change tenant status |
| POST | `/tenants/{tenantId}/api-keys` | Create API key |
| GET | `/tenants/{tenantId}/api-keys` | List API-key metadata |
| DELETE | `/tenants/{tenantId}/api-keys/{keyPrefix}` | Revoke API key |
| GET | `/monitoring/overview` | Retrieve monitoring overview |
| GET | `/monitoring/requests` | Retrieve request history |

Tenant statuses:

- `ACTIVE`
- `SUSPENDED`
- `REVOKED`

API-key statuses:

- `ACTIVE`
- `REVOKED`

API keys are shown in full only during creation. Subsequent listing operations return key metadata rather than the original secret.

---

## 11. Monitoring and Observability

The project uses two complementary monitoring mechanisms.

### Application Request Auditing

PostgreSQL stores request-level operational metadata.

The dashboard provides:

- Request counts.
- Successful and failed requests.
- Active tenant information.
- Average latency.
- P95 latency.
- Rate-limit statistics.
- PII redaction statistics.
- Paginated request history.

The overview uses a 24-hour reporting window. Request history covers the last 7 days.

### Prometheus

Prometheus collects application metrics from the Spring Boot Actuator endpoint.

Internal endpoint:

```text
http://backend:8001/actuator/prometheus
```

Prometheus runs inside the Docker network and is accessible locally through:

```text
http://localhost:9090
```

Prometheus metrics and PostgreSQL audit records serve different purposes: Prometheus tracks application measurements, while the audit table stores request-level operational records.

---

## 12. Configuration Reference

The main environment variables are:

| Variable | Purpose |
|---|---|
| POSTGRES_DB | PostgreSQL database name |
| POSTGRES_USER | PostgreSQL username |
| POSTGRES_PASSWORD | PostgreSQL password |
| REDIS_HOST | Redis hostname used by the backend (Compose sets `redis`) |
| REDIS_PORT | Redis port (default `6379`) |
| REDIS_PASSWORD | Redis authentication password |
| GATEWAY_ADMIN_KEY | Administrator authentication secret |
| GATEWAY_PROVIDER | Selects mock or Ollama provider |
| OLLAMA_BASE_URL | Ollama endpoint reachable from backend |
| OLLAMA_MODEL | Model configured in Ollama |

Additional development defaults:

| Setting | Default |
|---|---:|
| Global concurrency limit | 2 |
| Per-tenant concurrency limit | 1 |
| Concurrency lease duration | 600 seconds |
| Ollama connection timeout | 5 seconds |
| Ollama request timeout | 240 seconds |
| Default tenant request rate | 10 requests per second |
| Default sustained rate window | 60 seconds |

Review the corresponding application properties and implementation before changing these values.

---

## 13. Data Persistence

Docker Compose uses named volumes for persistent data:

| Volume | Purpose |
|---|---|
| postgres_data | PostgreSQL data |
| redis_data | Redis data |
| prometheus_data | Prometheus metrics data |

Flyway manages database schema migrations during application startup.

Stopping containers does not automatically delete named volumes.

To remove persistent data, use:

```bash
docker compose down -v
```

**Warning:** This permanently deletes the data stored in the Compose volumes. Do not run it unless you intentionally want to reset the environment.

---

## 14. Testing

The backend includes automated tests using the Spring Boot testing ecosystem.

Run the backend test suite:

```bash
cd backend
mvn test
```

This requires JDK 21 and Maven installed locally.

The project has been tested with backend automated tests and manual integration checks covering authentication, rate limiting, provider handling and request auditing.

Always run the test suite again after making changes.

---

## 15. Security Considerations

Security is a central part of the project architecture.

Implemented controls include:

- Tenant-specific API-key authentication.
- Secure random API-key generation.
- SHA-256 hash storage of tenant API keys.
- Administrator authentication for management endpoints.
- Tenant status validation.
- API-key revocation.
- Redis-backed rate limiting.
- Distributed concurrency control.
- Outbound PII pattern redaction.
- Private Docker networking for backend dependencies.
- Localhost-only host bindings for Nginx and Prometheus.
- Basic Nginx security headers and Content Security Policy.
- Operational audit records without intentionally storing prompt content or raw API keys.

### Important Deployment Precautions

This is a development-oriented deployment, not a complete production security solution.

Before exposing it to remote users:

1. Replace all example passwords and secrets.
2. Configure HTTPS/TLS.
3. Restrict administrator access.
4. Keep PostgreSQL and Redis private.
5. Keep Ollama private and restrict its network access.
6. Establish database backup and recovery procedures.
7. Configure appropriate log retention.
8. Review authentication, authorization and secret-rotation requirements.
9. Perform security testing and load testing.
10. Review the PII detection implementation for the data types you intend to process.

Do not use real customer information until the security and privacy requirements of the intended deployment have been reviewed.

---

## 16. Known Limitations

The following limitations are important for anyone evaluating or deploying the project.

**1. Ollama is not included in Docker Compose.**

Ollama must be installed and managed separately on the host machine.

**2. Ollama networking is environment-dependent.**

The example Docker bridge IP may not work on another machine. Configure the reachable host address.

**3. PII detection is pattern-based.**

The current implementation does not provide complete protection against every type of sensitive information.

**4. No production performance benchmark is published.**

The configured rate and concurrency limits are not proof of a particular throughput or scalability level.

**5. Single-host deployment.**

The current Docker Compose architecture does not include multi-node orchestration, database replication, Redis clustering or automatic failover.

**6. Basic administrator authentication.**

The current management interface uses a shared administrator key. It does not implement individual administrator accounts, MFA or fine-grained administrator roles.

**7. TLS is not configured by default.**

The supplied Nginx configuration is intended for local development. Remote deployment requires HTTPS and additional hardening.

**8. Backup and recovery require additional work.**

Persistent Docker volumes are not a substitute for tested backup and recovery procedures.

**9. Cross-platform portability requires validation.**

The project has been developed and exercised on Ubuntu. Other operating systems and Docker environments require testing, particularly for Ollama connectivity and filesystem permissions.

---

## 17. Troubleshooting

### Check running containers

```bash
docker compose ps
```

### View backend logs

```bash
docker compose logs -f backend
```

### View all service logs

```bash
docker compose logs --tail=200
```

### Nginx returns 502 Bad Gateway

Check backend health:

```bash
docker compose ps
docker compose logs --tail=100 backend
```

### Redis or PostgreSQL connection failure

Check service status:

```bash
docker compose ps
```

Check logs:

```bash
docker compose logs --tail=100 redis postgres
```

Verify that the passwords in `.env` match the Compose configuration.

### Ollama connection failure

- Verify Ollama is running.
- Run `ollama list`.
- Verify the configured model exists.
- Check `OLLAMA_BASE_URL`.
- Confirm the backend container can reach the host.
- Check firewall rules and Ollama's listening interface.

### Tenant authentication failure

- Verify the bearer API key.
- Ensure the key has not been revoked.
- Confirm the tenant is active.
- Generate a new API key if the original key has been lost.

### Rate-limit rejection

A request may be rejected because the tenant has exceeded its configured request rate or concurrency limit. Respect the `Retry-After` header when provided.

---

## 18. Stopping the Application

Stop containers while preserving persistent data:

```bash
docker compose down
```

Restart the application:

```bash
docker compose up -d
```

To remove containers and persistent volumes:

```bash
docker compose down -v
```

Use the last command only when you intentionally want to delete stored data.

---

## 19. Future Improvements

Potential improvements include:

- Portable Ollama host discovery.
- Configurable tenant quotas and concurrency limits.
- More advanced PII detection and configurable redaction policies.
- Expanded integration and end-to-end testing.
- Prometheus alert rules and additional dashboards.
- HTTPS and stronger administrator identity management.
- Secret rotation and improved key-management workflows.
- Database backup and recovery automation.
- Multi-node deployment and high-availability support.
- Continuous integration and automated security scanning.

These are future development goals, not features currently claimed as implemented.

---

## 20. Contributing

Suggestions, issues and improvements are welcome.

Before submitting changes:

1. Explain the change or issue.
2. Never include passwords, API keys or private information.
3. Add tests for modified functionality.
4. Update the documentation when configuration or behavior changes.
5. Include steps to reproduce reported problems.

---

## License

No license has been added to this repository yet.

Until a license is added, public visibility does not automatically grant permission to reuse, modify or redistribute the source code.

A license should be selected and added separately to define those permissions.

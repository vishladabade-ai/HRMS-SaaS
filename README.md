# HRMS — Multi-tenant HR Management SaaS

Spring Boot microservices + React. 40 modules delivered over 40 sprints — see [docs/sprint-plan.md](docs/sprint-plan.md).

## Repository layout

```
backend/                 Maven multi-module (parent pom.xml)
  services/              one folder per microservice
  platform-libs/         shared libraries (Sprint 2)
  config/checkstyle/     code-quality rules
frontend/                React 18 + TypeScript + Vite
deploy/
  local/                 Docker Compose for local infrastructure
  helm/                  generic service chart + per-env values
  argocd/                GitOps application manifests
  terraform/             AWS infrastructure (envs/dev, …)
docs/
  sprint-plan.md         40-sprint plan
  adr/                   architecture decisions
  architecture/          domain model, permission catalog
  frd/                   functional requirements per module
  design/                database designs
  qa/                    test strategy
.github/workflows/       CI pipeline
```

## Prerequisites

| Tool | Version |
|---|---|
| JDK | 21 (Temurin recommended) |
| Node.js | 22 LTS |
| Docker Desktop | with Compose v2 |
| Git | any recent |

Maven itself is **not** required; use the wrapper (`backend/mvnw`, `backend\mvnw.cmd` on Windows).

## Quick start

```bash
# 1. Infrastructure
cd deploy/local
cp .env.example .env
docker compose up -d                 # MySQL, Kafka, Redis, S3, OpenSearch, Mailpit

# 2. Backend
cd ../../backend
./mvnw spotless:apply                # first time: format code
./mvnw verify                        # build + tests + checks
./mvnw -pl services/hello-service spring-boot:run
# → http://localhost:8081/api/v1/hello
# → http://localhost:8081/swagger-ui.html

# Login tokens: real ones come from identity-service (browser login, PKCE). For scripts and
# curl, DevToken signs tokens with the same local key (ADR 0009):
java tools/dev-token/DevToken.java --init                                  # once
TOKEN=$(java tools/dev-token/DevToken.java --platform --perms platform.plan.configure)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/platform/modules

# 3. Frontend
cd ../frontend
npm install
npm run dev                          # → http://localhost:5173
```

On Windows PowerShell use `.\mvnw.cmd` instead of `./mvnw` and `copy .env.example .env`.

### Without Docker (portable toolchain in `.tools/`, git-ignored)

The local setup can also run from portable JDK 21, Node 22 and MySQL 8.4 unpacked under `.tools/`:

```bash
# MySQL (first time: initialize, set root password, create per-service DBs/users)
.tools/mysql/mysql-8.4.11-winx64/bin/mysqld --defaults-file=.tools/mysql/my.ini --initialize-insecure
.tools/mysql/mysql-8.4.11-winx64/bin/mysqld --defaults-file=.tools/mysql/my.ini --console     # keep running
mysql -uroot -h127.0.0.1 -e "ALTER USER 'root'@'localhost' IDENTIFIED BY 'root_local';"
mysql -uroot -proot_local -h127.0.0.1 < deploy/local/mysql/init/01-create-databases.sql

# Backend (JAVA_HOME → .tools/jdk/...)
cd backend && ./mvnw verify
java -jar gateway/target/gateway.jar                            # :8080 (start after the services)
java -jar services/hello-service/target/hello-service.jar        # :8081
java -jar services/platform-service/target/platform-service.jar  # :8082
java -jar services/identity-service/target/identity-service.jar  # :8083 (login)

# Frontend (PATH → .tools/node/...)
cd frontend && npm install && npm run dev
```

The MySQL integration test (Testcontainers) is skipped automatically when Docker isn't available and runs in CI.

## Local service URLs

| Service | URL | Login |
|---|---|---|
| Mailpit (test inbox) | http://localhost:8025 | — |
| OpenSearch | http://localhost:9200 | — |
| S3 (SeaweedFS) | http://localhost:8333 | `hrms-local` / `hrms-local-secret` |
| Kafka UI (`--profile tools`) | http://localhost:8089 | — |
| MySQL | localhost:3306 | root / `root_local`; each service has its own DB `hrms_{service}` and user `{service}_svc` / `hrms_local` |
| **gateway** | http://localhost:8080 (all /api/** traffic; the frontend uses it) | routing, CORS, rate limit |
| hello-service | http://localhost:8081/api/v1/hello | pipeline smoke test (`hrms_hello`) |
| platform-service | http://localhost:8082/api/v1/platform/modules (Swagger: /swagger-ui.html) | module catalog (`hrms_platform`) |
| identity-service | http://localhost:8083 — login page /login, discovery /.well-known/openid-configuration, keys /oauth2/jwks | login and tokens (`hrms_identity`). Local accounts: `owner@hrms.local` / `Owner@12345` (Product Owner), `admin@acme.local` / `Admin@12345` (demo tenant admin) |

## Conventions

- Package layout: `com.hrms.{service}.{feature}.{api|application|domain|infrastructure}` (enforced by ArchUnit).
- Formatting: Spotless (palantir-java-format) for Java, Prettier for TS. CI fails on unformatted code.
- API standard, events, tenancy, IDs: see [docs/adr](docs/adr/README.md).
- Every story meets the Definition of Done in the sprint plan.

# Development Guide — Identity Service

## Prerequisites

| Tool | Version | Purpose |
|------|---------|---------|
| Java (JDK) | 17+ | Runtime |
| Docker Desktop | Latest | PostgreSQL + Redis |
| `buf` (optional) | Latest | Proto breaking-change checks |
| `grpcurl` (optional) | Latest | Manual gRPC testing |

> Maven Wrapper (`./mvnw`) is bundled — do not install Maven globally.
> Use `./scripts/mvn.sh <command>` exclusively (`mvn` and `./mvnw` are blocked by `settings.json`).

---

## Local Infrastructure

```bash
# Start PostgreSQL + Redis
docker compose -f infra/docker/docker-compose.dev.yml up -d

# Stop without deleting data
docker compose -f infra/docker/docker-compose.dev.yml down

# Stop and wipe volumes (reset DB to blank)
docker compose -f infra/docker/docker-compose.dev.yml down -v

# Verify containers
docker ps --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
```

---

## Environment Variables

Export before running the service, or place in `.env.local` and `source` it:

```bash
export DB_HOST=localhost
export DB_PORT=5432
export DB_NAME=identity_service_db
export DB_USERNAME=postgres
export DB_PASSWORD=secret
export REDIS_HOST=localhost
export REDIS_PORT=6379
export JWT_SECRET=dev-only-secret-change-in-prod
export SPRING_PROFILES_ACTIVE=dev
```

The `check-env-vars.sh` pre-run hook blocks startup and lists any missing variables.

---

## Running the Service

```bash
./scripts/mvn.sh run

# Verify startup
curl http://localhost:8001/actuator/health

# List gRPC services (requires grpcurl)
grpcurl -plaintext localhost:8101 list
```

---

## Running Tests

All tests run against H2 in-memory (`@ActiveProfiles("test")`). No real DB or Redis needed.

```bash
# All tests
./scripts/mvn.sh test

# Single class
./mvnw test -Dtest=CreateUserUseCaseTest

# Single method
./mvnw test -Dtest=CreateUserUseCaseTest#should_createUser_when_validCommand_then_returnEntity
```

Test rules:
- `@DataJpaTest` + H2 for repository tests
- `InProcessChannelBuilder` + `InProcessServerBuilder` for gRPC service tests
- AssertJ only — `assertEquals` / `assertTrue` are banned

---

## Code Formatting

Spotless runs automatically after every `Edit(*.java)` via the post-tool hook. To run manually:

```bash
./scripts/mvn.sh spotless
```

---

## Proto Workflow

```bash
# After editing a .proto file — regenerate stubs (triggers breaking-change check)
./scripts/mvn.sh proto

# Verify stubs exist
ls target/generated-sources/protobuf/java/
```

Generated stubs are in `target/` and are not committed. See `docs/API.md` for the gRPC service catalog.

---

## Flyway Migrations

Files go in `src/main/resources/db/migration/` with the naming pattern:
```
V{YYYYMMDD}__{snake_case_description}.sql
```

```bash
# Preview what Flyway will run (safe, read-only)
./mvnw flyway:info
```

Rules:
- Never edit a migration already applied to any environment.
- Never rollback — write a forward migration to undo a change.
- Test every migration against H2 (`MODE=PostgreSQL`) via `@DataJpaTest`.

---

## Git Workflow

```bash
# Review changes before staging
git diff --stat

# Stage specific files only (never git add -A)
git add src/main/java/com/nmin/Identity_service/...

# Review staged diff
git diff --staged

# Commit via /prep-commit skill (generates conventional commit message)
```

Commit types: `feat` | `fix` | `refactor` | `test` | `chore` | `docs` | `migration`

Scopes: `user` | `auth` | `role` | `permission` | `grpc` | `jwt` | `redis` | `infra` | `config`

---

## Useful Debug Commands

```bash
# Test gRPC endpoint manually
grpcurl -plaintext \
  -d '{"email":"user@example.com","password":"secret"}' \
  localhost:8101 identity.v1.AuthService/Login

# Connect to local PostgreSQL
docker exec -it identity_service_postgres psql -U postgres -d identity_service_db

# Connect to local Redis
docker exec -it identity_service_redis redis-cli

# Watch Redis keys live
docker exec -it identity_service_redis redis-cli monitor
```
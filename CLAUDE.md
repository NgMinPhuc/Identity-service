# Identity Service Context 

---

## Service Overview
The Identity Service is the single source of truth for user identity on the Interview platform. It owns all authentication and authorization state — no other service reads its database directly. All business logic is exposed via **gRPC on port 8101**; **HTTP on port 8001** is health-check only (Spring Actuator). The service issues JWTs with embedded roles/permissions; JWT verification on incoming requests is handled upstream by the API Gateway, not here.

## Architecture & Context
This is the Identity Service for the Interview system.

Primary responsibilities: User management (profile management, user CRUD operations), Authentication (login (JWT generation), registration (email validation), password hashing (BCrypt), token refresh, token validation, logout (token invalidation)), Authorization (RBAC - Role-Based Access Control) (role management, permission management, role-permission mapping, Permission checking).

- **Event-driven**
- **No synchronous internal calls**
- **Storage**
- **Secrets**

## Tech Stack
- **Tech Stack:** Java 17, Spring Boot 4.1.0.
- **Communication:** gRPC, RestFul API (for only Health-check).
- **Ports:** 8001 (HTTP Health-check) / 8101 (gRPC Business Logic).
- **Database:** Exclusively owns PostgreSQL (`identity_service_db` including 6 tables: users, auth, role, permission, role_permission, auth_role) and Redis (for Refresh Tokens & Blacklist).
- **Security:** Spring Security, OAuth2 Client.
- **Utilities:** Lombok, Spring Boot Actuator, Springdoc OpenAPI (Swagger UI).
- **Data Flow:** Identity Service issues JWTs with embedded roles/permissions. It does not verify JWTs for incoming requests (that is handled by the API Gateway). On a cache miss, the Gateway calls this service via gRPC to validate the token.

## Code Structure
````
src/
├── main
│   ├── java
│   │   └── com
│   │       └── nmin
│   │           └── Identity_service
│   │               ├── api
│   │               │   ├── grpc
│   │               │   │   ├── auth          ← AuthGrpcService, AuthGrpcMapper
│   │               │   │   ├── permission    ← PermissionGrpcService, PermissionGrpcMapper
│   │               │   │   ├── role          ← RoleGrpcService, RoleGrpcMapper
│   │               │   │   └── user          ← UserGrpcService, UserGrpcMapper
│   │               │   └── rest              ← Spring Actuator (health-check only)
│   │               ├── application
│   │               │   ├── auth
│   │               │   │   └── dto           ← LoginCommand, RegisterCommand, TokenResult
│   │               │   ├── permission
│   │               │   │   └── dto
│   │               │   ├── role
│   │               │   │   └── dto
│   │               │   └── user
│   │               │       └── dto           ← UpdateProfileCommand, UserResult
│   │               ├── domain
│   │               │   ├── auth
│   │               │   │   └── exception     ← InvalidCredentialsException, TokenExpiredException
│   │               │   ├── permission
│   │               │   │   └── exception
│   │               │   ├── role
│   │               │   │   └── exception
│   │               │   └── user
│   │               │       └── exception     ← UserNotFoundException, EmailAlreadyExistsException
│   │               ├── IdentityServiceApplication.java
│   │               └── infrastructure
│   │                   ├── auth              ← JwtService, BCryptPasswordService
│   │                   ├── cache             ← RedisTokenStore, RedisService
│   │                   ├── messaging         ← Kafka publishers, outbox relay (future)
│   │                   └── persistence
│   │                       ├── entity        ← UserEntity, AuthEntity, RoleEntity (@Entity classes)
│   │                       └── repository    ← UserJpaRepository, UserRepositoryImpl
│   ├── proto
│   └── resources
│       ├── application-dev.yml
│       ├── application-prod.yml
│       ├── application-test.yml
│       ├── application.yml
│       └── banner.txt
└── test
    └── java
        └── com
            └── nmin
                └── Identity_service
                    └── IdentityServiceApplicationTests.java

````

## Development Commands
All commands run from the project root via the `./scripts/mvn.sh` wrapper (never call `mvn` or `./mvnw` directly):

| Command | What it does |
|---------|--------------|
| `./scripts/mvn.sh run` | Start the service with the `dev` Spring profile |
| `./scripts/mvn.sh test` | Run all unit and integration tests against H2 |
| `./scripts/mvn.sh compile` | Compile Java sources only |
| `./scripts/mvn.sh spotless` | Auto-format all Java files (run after editing) |
| `./scripts/mvn.sh proto` | Regenerate gRPC Java stubs from `.proto` files |
| `./scripts/mvn.sh package` | Build the deployable JAR (`target/*.jar`) |
| `./scripts/mvn.sh clean` | Delete the `target/` directory |
| `./scripts/mvn.sh deps` | Print the full dependency tree |

**Before running the service**, the following env vars must be set (see `.env.example`):
```
DB_HOST  DB_PORT  DB_NAME  DB_USERNAME  DB_PASSWORD
REDIS_HOST  REDIS_PORT
JWT_SECRET
```

## Do Not Touch (Strict Boundaries)
The following files must not be edited autonomously — each requires explicit human review:

| File / Pattern | Reason |
|----------------|--------|
| `pom.xml` | Dependency changes can break the transitive classpath — tech lead must review |
| `Dockerfile` | Managed by the infra team; changes require an infra PR |
| `src/main/proto/**/*.proto` | gRPC API contract — breaking changes affect every gRPC consumer in the system |
| `.env.prod`, `*.pem` | Production secrets — must never be read or modified |
| Any Flyway migration already applied to a live DB | Editing applied migrations corrupts the Flyway checksum table |

For proto changes, always check for breaking changes first:
```bash
buf breaking --against ".git#branch=main"
```

## References to Rules
All coding guards live in `.claude/rules/` and are loaded automatically into every Claude Code session.

| File | Topic covered |
|------|---------------|
| `.claude/rules/coding-style.md` | Naming conventions, constructor injection, `@FieldDefaults`, `@Transactional` placement, DTO vs entity, SLF4J logging |
| `.claude/rules/domain.md` | Domain object vs JPA entity, repository contract, domain exceptions, RBAC model, token/Redis model |
| `.claude/rules/persistence.md` | JPA entity location (`infrastructure/persistence/entity/`), Adapter pattern, HikariCP, Flyway naming, indexing, Redis key conventions |
| `.claude/rules/security.md` | BCrypt strength 12, JWT payload rules, token validation steps, refresh token rotation, rate limiting |
| `.claude/rules/error-handling.md` | gRPC `Status` code mapping table, `@GrpcAdvice` centralized handler, never swallow exceptions |
| `.claude/rules/observability.md` | Structured JSON logs, MDC `traceId` in gRPC interceptors, banned log content (PII/tokens), Actuator health |
| `.claude/rules/testing.md` | Test isolation (no real DB/Redis), H2 in-memory, embedded Redis port 6370, AssertJ-only assertions, test naming pattern |
| `.claude/rules/transport-grpc.md` | gRPC thin adapter contract, package structure by domain, exception handling, interceptors, proto rules |
| `.claude/rules/transport-rest.md` | HTTP port 8001 health-check only, no business endpoints over REST |
| `.claude/rules/messaging.md` | Transactional outbox pattern, idempotent consumers, DLQ, event schema versioning (Kafka — future) |

Available skills (invoke with `/skill-name`):

| Skill | When to use |
|-------|-------------|
| `/api-design` | Design a new gRPC endpoint — proto + Java skeleton |
| `/proto-design` | Write or extend a `.proto` file |
| `/db-migration` | Write a Flyway SQL migration |
| `/code-review` | Review the current diff against project rules |
| `/debug` | Investigate a bug, startup failure, or gRPC error |
| `/refactor` | Restructure code without changing behavior |
| `/deploy` | Build image, deploy, or verify health after deploy |
| `/prep-commit` | Stage files and write a conventional commit message |
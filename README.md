# Identity-service

Java 21 / Spring Boot 4.1.0 gRPC microservice (`identity.IdentityService`, `:8101`) for user accounts, RS256 JWT + refresh-token auth, RBAC (`CANDIDATE`, `ADMIN`, `SERVICE`), and public JWKS (`GetJwks`) behind Traefik. HTTP `:8001` serves Actuator health/metrics only.

Docs: [identity-service](../docs/01-docs/2-services/identity.md) · [ADR-0002](../docs/01-docs/4-adr/ADR-0002-four-microservices.md)

## Run & Test

Requires Java 21 and Docker (PostgreSQL 16). Always use `./scripts/mvn.sh` (never `mvn`/`./mvnw`):

```bash
docker compose up -d && ./scripts/mvn.sh run
# Or containerized: ./scripts/gen-jwt-key.sh && docker compose --profile app up -d --build
./scripts/mvn.sh compile && ./scripts/mvn.sh test && ./scripts/mvn.sh spotless
./scripts/sync-proto.sh vX.Y.Z && ./scripts/mvn.sh proto
```

## Key Environment Variables

Defaults work for `dev` profile; see `src/main/resources/application*.yml` for the full list.

| Variable | Notes |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` (default), `prod`, or `test` |
| `DB_URL` (or `DB_HOST`/`DB_PORT`/`DB_NAME`), `DB_USER`, `DB_PASSWORD` | PostgreSQL connection |
| `JWT_PRIVATE_KEY_PATH` / `JWT_KEY_ID` | RS256 PKCS#8 PEM + `kid` (ephemeral in dev/test; required in prod) |
| `SERVICE_CLIENT_{INTERVIEW,CV,AI}_SECRET_HASH` | BCrypt hashes for `IssueServiceToken` (generate via `./scripts/hash-secret.sh`) |
| `ADMIN_BOOTSTRAP_EMAIL` / `ADMIN_BOOTSTRAP_PASSWORD_HASH` | Optional first-admin creation on startup (BCrypt hash, single-quoted in compose) |
| `INTERVIEW_GRPC_ADDR` / `CV_GRPC_ADDR` | Downstream targets for cascading `PurgeUser` |

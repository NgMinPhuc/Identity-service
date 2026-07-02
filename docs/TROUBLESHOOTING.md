# Troubleshooting — Identity Service

---

## Service Won't Start

### `BeanCreationException` — circular dependency or missing bean

```
Error creating bean with name 'X': Unsatisfied dependency expressed through constructor parameter 0
```

**Cause:** A dependency is missing from the Spring context or there is a circular dependency chain.

**Fix:**
1. Check the constructor of the failing bean — is the injected type annotated with `@Service`, `@Repository`, or `@Component`?
2. Circular: A → B → A. Extract shared logic into a third bean or use `@Lazy` as a last resort.

---

### `FlywayException: Checksum mismatch`

```
Migration V20260101__create_users.sql failed ... checksum mismatch
```

**Cause:** Someone edited a migration file after it was already applied to this database.

**Fix:**
- In dev: `docker compose down -v` to wipe the volume, then restart. Flyway recreates the schema.
- In prod: **Never** edit an applied migration. Write a new forward migration instead.

---

### DataSource connection refused

```
com.zaxxer.hikari.pool.HikariPool$PoolInitializationException: Failed to initialize pool
```

**Cause:** PostgreSQL container is not running, or env vars point to wrong host/port.

**Fix:**
```bash
docker ps | grep postgres              # check container is running
echo $DB_HOST $DB_PORT                 # check env vars
docker logs identity_service_postgres  # check postgres logs for startup errors
```

---

### Missing env vars (blocked by hook)

```
ERROR: Missing env vars required to run the Identity Service:
  - JWT_SECRET
  - DB_PASSWORD
```

**Fix:** Export the missing variables or source your `.env.local` before running.

---

## gRPC Errors

### `INTERNAL` — raw exception leaked

The most common cause is an exception type that is not registered in `@GrpcAdvice`:

```
StatusRuntimeException: INTERNAL: io.grpc.StatusRuntimeException: INTERNAL
```

**Fix:**
1. Search logs for the `traceId` in MDC to find the full stack trace.
2. Identify the exception type.
3. Add a `@GrpcExceptionHandler` for it in `GrpcExceptionAdvisor`, or throw `IdentityException` with the correct `ErrorCode`.

---

### `NOT_FOUND` — entity lookup failed

```
StatusRuntimeException: NOT_FOUND: User not found
```

**Diagnosis:**
```sql
-- Confirm the record actually exists
SELECT id, email, deleted_at FROM users WHERE id = '<the-id>';
```

- If `deleted_at IS NOT NULL` → soft-deleted; adjust the query to include `AND deleted_at IS NULL`.
- If the row doesn't exist → the caller passed a wrong ID.

---

### `UNAUTHENTICATED` — token issues

| Symptom | Likely cause |
|---------|-------------|
| `Token expired` | JWT `exp` claim is in the past — client must call `RefreshToken` first |
| `Token on blacklist` | User has already logged out — `blacklist:{jti}` key exists in Redis |
| `Signature mismatch` | `JWT_SECRET` env var differs between where the token was issued and where it is being validated |
| `Token version mismatch` | `tv` claim in JWT is less than `token_ver:{userId}` in Redis — "logout all" was triggered |

Check Redis state:
```bash
docker exec -it identity_service_redis redis-cli
> GET blacklist:<jti>          # returns "1" if blacklisted
> GET refresh_token:<jti>      # returns userId if token is live
> GET token_ver:<userId>       # returns current token version
```

---

### `INVALID_ARGUMENT` — missing or malformed input

```
StatusRuntimeException: INVALID_ARGUMENT: email must not be blank
```

**Cause:** The client sent a proto request with a missing required field.

**Fix:** The validation logic is in the use case or a domain value object. Trace the call to find where the validation fires and why the field is empty.

---

## JPA / Database Errors

### `LazyInitializationException`

```
org.hibernate.LazyInitializationException: could not initialize proxy — no Session
```

**Cause:** A JPA entity association was accessed after the `@Transactional` boundary closed.

**Fix:**
1. Move the association access inside the `@Transactional` service method.
2. Or use `JOIN FETCH` in the repository query to eagerly load the association within the transaction.

---

### Optimistic Locking (`ObjectOptimisticLockingFailureException`)

```
Row was updated or deleted by another transaction (or unsaved-value mapping was incorrect)
```

**Cause:** Two concurrent writes modified the same entity. The `@Version` field detected the conflict.

**Fix:**
- Retry the operation (most common handling for optimistic locking).
- Investigate whether the concurrent writes are intended — if not, investigate the caller.

---

## Redis Errors

### `RedisConnectionFailureException`

```
Unable to connect to Redis: Connection refused
```

**Fix:**
```bash
docker ps | grep redis                  # check container running
echo $REDIS_HOST $REDIS_PORT            # check env vars
docker logs identity_service_redis      # check redis startup logs
```

In tests: make sure embedded Redis is started or the Redis dependency is mocked. Real Redis must never be used in tests.

---

### Stale RBAC cache

**Symptom:** A user's permissions don't update immediately after a role change.

**Cause:** The RBAC cache in Redis has a 15-minute TTL.

**Fix (manual):**
```bash
docker exec -it identity_service_redis redis-cli DEL "user:permissions:<userId>"
```

**Fix (code):** After any role or permission assignment, call `invalidateUserPermissions(userId)` in the same transaction.

---

## Test Failures

### `No qualifying bean` in test

```
No qualifying bean of type 'UserRepository' available
```

**Cause:** `@DataJpaTest` only loads the JPA slice. If your test class injects a non-JPA bean, it won't be found.

**Fix:** Either mock the missing bean with `@MockBean`, or switch to `@SpringBootTest` if you need the full context (use sparingly — it's slow).

---

### `AssertionError` using JUnit assertions

```
cannot find symbol: method assertEquals(...)
```

**Cause:** The project bans JUnit `assertEquals` / `assertTrue`. Use AssertJ only.

**Fix:**
```java
// BAD
assertEquals("expected", actual);

// GOOD
assertThat(actual).isEqualTo("expected");
```

---

## Useful Diagnostic Commands

```bash
# Check Flyway migration state
./mvnw flyway:info

# Check all active Redis keys (dev only — never run on prod)
docker exec -it identity_service_redis redis-cli KEYS "*"

# Show slow SQL queries (requires show-sql: true in dev)
grep "Hibernate:" logs/identity-service.log | grep -v "select 1"

# Trace a specific request by traceId across log lines
grep "traceId=abc123" logs/identity-service.log
```
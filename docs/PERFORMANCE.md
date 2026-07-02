# Performance — Identity Service

---

## Connection Pool Sizing

HikariCP formula: `(2 × CPU cores) + effective_spindle_count`

For a 4-core machine with SSD: `(2 × 4) + 1 = 9` → round up to `10–20`.

```yaml
spring.datasource.hikari:
  maximum-pool-size: 20
  minimum-idle: 5
  connection-timeout: 30000
```

Do not set `maximum-pool-size` too high — more connections mean more PostgreSQL memory pressure and lock contention.

---

## N+1 Query Prevention

The most common performance killer in JPA. Detect with SQL logging in dev:

```yaml
# application-dev.yml
spring.jpa.show-sql: true
logging.level.org.hibernate.SQL: DEBUG
```

### Fix with JOIN FETCH

```java
// BAD — N+1: 1 query for users + N queries for auth
List<UserEntity> users = userRepository.findAll();
users.forEach(u -> log.info(u.getAuth().getEmail())); // triggers N lazy loads

// GOOD — single JOIN query
@Query("SELECT u FROM UserEntity u JOIN FETCH u.auth WHERE u.deletedAt IS NULL")
List<UserEntity> findAllWithAuth();
```

### Fix with Projections

When you only need a subset of columns, skip the entity altogether:

```java
@Query("SELECT new com.nmin.Identity_service.api.dto.response.UserSummary(u.id, u.email, u.fullName) " +
       "FROM UserEntity u WHERE u.deletedAt IS NULL")
List<UserSummary> findAllSummaries();
```

---

## Pagination

Always paginate lists — never return unbounded `List<Entity>` from a gRPC method.

```java
// Service layer
public Page<UserEntity> list(int page, int size) {
    Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending());
    return userRepository.findAll(pageable);
}
```

In proto: every `repeated` field requires `page_token` + `page_size` in the request and `next_page_token` in the response.

---

## Redis Caching

Redis is already used for refresh tokens and blacklist. For RBAC data (roles/permissions per user), cache on first load:

```java
// Cache-Aside pattern
public Set<String> getUserPermissions(String userId) {
    String key = "user:permissions:" + userId;
    Set<String> cached = redisTemplate.opsForSet().members(key);
    if (cached != null && !cached.isEmpty()) return cached;

    Set<String> permissions = loadFromDb(userId);
    redisTemplate.opsForSet().add(key, permissions.toArray(new String[0]));
    redisTemplate.expire(key, Duration.ofMinutes(15));
    return permissions;
}

// Invalidate on role change
public void invalidateUserPermissions(String userId) {
    redisTemplate.delete("user:permissions:" + userId);
}
```

TTL guidelines:
- Refresh tokens: 7 days (matches JWT exp)
- Access token blacklist: token remaining TTL only (don't store longer than needed)
- RBAC cache: 15 minutes (stale window is acceptable given decentralized auth model)

---

## Virtual Threads

Spring Boot 4 on Java 21+ supports virtual threads. Enable for I/O-bound tasks (DB queries, Redis calls, HTTP):

```yaml
# application.yml
spring.threads.virtual.enabled: true
```

Rules:
- Use virtual threads for I/O-bound work automatically (enabled globally above).
- Never use `Thread.sleep()` or blocking operations on platform threads in hot paths.
- Do not use `.block()` inside reactive flows — this project is servlet-based, not reactive.

---

## Batch Operations

When inserting or updating more than 100 records at once, flush in batches:

```java
@Transactional
public void batchInsert(List<UserEntity> users) {
    for (int i = 0; i < users.size(); i++) {
        userRepository.save(users.get(i));
        if ((i + 1) % 100 == 0) {
            // flush to DB and clear first-level cache
            entityManager.flush();
            entityManager.clear();
        }
    }
}
```

Also enable JDBC batch in `application.yml`:

```yaml
spring.jpa.properties.hibernate:
  jdbc.batch_size: 50
  order_inserts: true
  order_updates: true
```

---

## Index Strategy

| Column type | Index rule |
|-------------|-----------|
| Primary key | B-tree (automatic) |
| Foreign key | Always index (PostgreSQL does NOT auto-index FKs) |
| `WHERE` column in repository queries | Index if selectivity > 10% |
| `ORDER BY` column in paginated queries | Include in composite index |
| Soft-delete: `deleted_at` | Partial index: `WHERE deleted_at IS NULL` |

Example for paginated active users sorted by `created_at`:

```sql
CREATE INDEX idx_users_active_created ON users (created_at DESC) WHERE deleted_at IS NULL;
```

---

## Slow Query Threshold

Log queries that exceed 1 second:

```yaml
# application-dev.yml
spring.jpa.properties.hibernate.session.events.log.LOG_QUERIES_SLOWER_THAN_MS: 1000
```

In production, configure `pg_stat_statements` on PostgreSQL to track query performance over time.
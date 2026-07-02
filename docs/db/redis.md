# Redis Cache Schema

> **MVP scope:** Redis serves 2 mandatory responsibilities for Identity Service:
> (1) storing **refresh tokens** to issue new access tokens, and (2) **blacklisting** access tokens on logout.
> All tokens carry a `jti` claim (UUID v4) — `jti` is the key used for both.
>
> Identity Service does **not validate JWTs** on incoming requests (the Gateway handles that and caches the result).
> Therefore there is NO `jwt_tokens:*` cache here. Rate limiting also belongs to the API Gateway.

---

## Key 1: Refresh Token

```
Key:   refresh_token:{jti}            # jti = UUID v4 embedded in the refresh JWT
Value (JSON String):
{
  "userId": "uuid",
  "deviceHint": "mobile",             # optional — used for per-session listing/logout
  "issuedAt": 1719446400,
  "expiresAt": 1720051200
}
TTL:   604800 seconds (7 days)
```

**Each session/device is an independent key** → logging in on multiple devices does not overwrite each other.

**Refresh-token rotation:**
1. Client sends refresh token → service looks up `refresh_token:{jti}`.
2. Not found → expired or already rotated (sign of reuse/theft → log & reject).
3. Valid → `DEL refresh_token:{jti_old}`, `SET refresh_token:{jti_new}` TTL 7d, return new token pair.

```java
redisTemplate.opsForValue().set(key, json, Duration.ofDays(7));
```

---

## Key 2: Token Blacklist

```
Key:   blacklist:{jti}                # jti of the revoked access token
Value: "1"                            # existence check only
TTL:   = (exp - now) of the access token  # remaining lifetime of the token
```

TTL must equal the token's remaining lifetime, NOT a fixed value:
```java
long ttlMs = claims.getExpiration().getTime() - System.currentTimeMillis();
if (ttlMs > 0) {
    redisTemplate.opsForValue().set("blacklist:" + jti, "1", Duration.ofMillis(ttlMs));
}
```

**Who writes / who enforces:**
- Identity Service **writes** to the blacklist on logout.
- **PA-A (MVP):** Gateway & Identity share **one Redis instance** → Gateway does `GET blacklist:{jti}` directly, no gRPC overhead on the hot path.
- **PA-B:** Separate Redis instances → Gateway calls gRPC `ValidateToken` per request; Identity checks the blacklist itself.

---

## Key 3: Email Verification Cache

```
Key:   email_verify:{email}
Value: {
  "code": "6-digit-code",
  "attempts": 0,
  "created_at": "2024-01-15T10:00:00Z"
}
TTL:   900 seconds (15 minutes)
```

Temporary cache for email verification codes (corresponds to the `email_verified` column in the `auth` table).

---

## Key 4: RBAC Permission Cache

```
Key:   perm:role:{roleId}      Type: Set    Value: {permission_name, ...}    TTL: 600s (10 minutes)
Key:   perm:user:{userId}      Type: Set    Value: {permission_name, ...}    TTL: 300s (5 minutes)
```

Hot path: gRPC `ValidateToken` / `GetUserInfo` (called by the Gateway on cache-miss). Caches role→permission and user→permission mappings to reduce PostgreSQL hits.

**Invalidation (MVP):** when an admin changes the permissions of a role → `DEL perm:role:{roleId}`; `perm:user:*` entries expire naturally via their short TTL (stale window ≤ 5 minutes).

---

## Key 5: Token Version + Session Index

```
Key:   token_ver:{userId}              Type: String (int)   Value: 3        TTL: no expiry (or 30d)
Key:   user:refresh_tokens:{userId}    Type: Set            Value: {jti,..} TTL: 7d (rolling)
```

**Purpose:** Immediately revoke **all** tokens for a user (password change, account lock, "logout all devices").

- JWT access tokens carry an extra claim `tv` = the value of `token_ver:{userId}` at issuance time.
- gRPC `ValidateToken`: compare `tv` in the token against `token_ver:{userId}` in Redis → Redis value higher ⇒ token has been revoked.
- **Default when key does not exist:** treat as `0`; tokens with `tv >= 0` are always valid (avoids false rejections).
- "Logout all": `INCR token_ver:{userId}` + iterate `user:refresh_tokens:{userId}` to `DEL` each `refresh_token:{jti}`.

> If the Gateway caches validation results, `INCR token_ver` only takes effect after the Gateway cache expires → keep the Gateway cache TTL short (30–60s).

---

## Key 6: Password Reset Token

```
Key:   pwd_reset:{token}      Type: String   Value: userId    TTL: 900s (15 minutes)
```

Password reset token, randomly generated (UUID/SecureRandom), **single-use**.

- Create: `SET pwd_reset:{token} {userId} EX 900 NX`, send link via email.
- Use: `GETDEL pwd_reset:{token}` (Redis 6.2+) — atomically get & delete to guarantee single-use.

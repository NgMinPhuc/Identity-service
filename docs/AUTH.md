# Authentication & Authorization — Identity Service

> **Communication model:** Clients do not call Identity Service directly.
> All requests go through the **API Gateway** via REST; the Gateway converts REST → gRPC and calls Identity over gRPC.
>
> ```
> Client ──REST──► API Gateway ──(REST→gRPC)──► Identity Service ──► PostgreSQL / Redis
> ```

---

## Authentication Flows

### Register

```
Client ──REST POST /auth/register──► API Gateway
                                        │  (REST → gRPC)
                                        ▼
                          Identity Service . Register(gRPC):
                          ├─ Validate email format
                          ├─ Check email doesn't exist
                          ├─ Hash password with BCrypt (strength=12)
                          ├─ INSERT users + auth (provider=LOCAL) + auth_role (role=USER)
                          ├─ Send verification email async (Redis: email_verify:{email})
                          └─ Return: { userId, email, message }
```

**Request (Client → Gateway REST):**
```json
POST /auth/register
{
  "email": "user@example.com",
  "password": "SecureP@ss123",
  "fullName": "John Doe"
}
```

**Response (201 Created):**
```json
{
  "success": true,
  "message": "Registration successful. Verification email sent.",
  "data": {
    "userId": "550e8400-e29b-41d4-a716-446655440000",
    "email": "user@example.com",
    "fullName": "John Doe"
  }
}
```

> **Email verification (MVP):** the user is created with `status='ACTIVE'` immediately; `auth.email_verified=FALSE` until verified — i.e. **non-blocking** (can log in before verifying). The `status` column is the account state; `email_verified` tracks email confirmation separately.

---

### Login

```
Client ──REST POST /auth/login──► API Gateway
                                    │  (REST → gRPC)
                                    ▼
                      Identity Service . Login(gRPC):
                      ├─ Find auth by email
                      ├─ Compare password with hash (BCrypt verify)
                      ├─ Check user status (ACTIVE)
                      ├─ Load user roles & permissions
                      ├─ Generate access token (JWT 1h, jti + tv=token_version)
                      ├─ Generate refresh token (JWT 7d, jti)
                      ├─ SET refresh_token:{jti} (TTL 7d) + SADD user:refresh_tokens:{userId}
                      ├─ UPDATE auth SET last_login_at = NOW()
                      └─ Return: { accessToken, refreshToken, expiresIn, user }
```

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiIs...",
    "refreshToken": "eyJhbGciOiJIUzI1NiIs...",
    "expiresIn": 3600,
    "tokenType": "Bearer",
    "user": {
      "id": "550e8400-e29b-41d4-a716-446655440000",
      "email": "user@example.com",
      "fullName": "John Doe",
      "roles": ["user"],
      "permissions": ["interview:create", "interview:read", "user:read_profile"]
    }
  }
}
```

---

### Refresh Token

```
Client ──REST POST /auth/refresh-token──► API Gateway
                                            │  (REST → gRPC)
                                            ▼
                      Identity Service . RefreshToken(gRPC):
                      ├─ Validate refresh token (JWT signature + expiry), extract jti
                      ├─ Lookup refresh_token:{jti} in Redis
                      │     • not found → expired or already rotated → reject (+ log)
                      ├─ Load user, roles & permissions
                      ├─ Rotation: DEL refresh_token:{jti_old}, SET refresh_token:{jti_new}
                      ├─ Generate new access token (1h) + new refresh token (7d)
                      └─ Return: { accessToken, refreshToken, expiresIn }
```

**Response (200 OK):**
```json
{
  "success": true,
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiIs...",
    "expiresIn": 3600,
    "tokenType": "Bearer"
  }
}
```

---

### Logout

```
Client ──REST POST /auth/logout──► API Gateway (with access + refresh token)
                                      │  (REST → gRPC)
                                      ▼
                      Identity Service . Logout(gRPC):
                      ├─ Extract jti from access token & refresh token
                      ├─ SET blacklist:{jti_access} "1" EX (exp-now)
                      ├─ DEL refresh_token:{jti_refresh}
                      └─ SREM user:refresh_tokens:{userId} {jti_refresh}
```

> Logout is a Redis-only operation — it does **not** touch PostgreSQL.
> "Logout all devices": `INCR token_ver:{userId}` + DEL all refresh tokens via `user:refresh_tokens:{userId}`.

**Response (200 OK):**
```json
{
  "success": true,
  "message": "Logout successful"
}
```

---

## JWT Token Structure

### Access Token Payload
```json
{
  "jti": "9f1c2e7a-4b3d-4c1a-9e2f-7a6b5c4d3e2f",
  "sub": "550e8400-e29b-41d4-a716-446655440000",
  "userId": "550e8400-e29b-41d4-a716-446655440000",
  "email": "user@example.com",
  "username": "John Doe",
  "roles": ["user"],
  "permissions": ["interview:create", "interview:read", "user:read_profile", "user:update_profile"],
  "tv": 3,
  "iat": 1705323600,
  "exp": 1705327200,
  "iss": "identity-service"
}
```

| Claim | Description |
|-------|-------------|
| `jti` | UUID v4 — key for `blacklist:{jti}` on logout |
| `tv` | Token version — compared against `token_ver:{userId}` in Redis for "logout all" |
| `exp` | 1 hour |

### Refresh Token Payload
```json
{
  "jti": "3e2f1a6b-5c4d-4e2f-9a1c-7b6a5c4d3e2f",
  "sub": "550e8400-e29b-41d4-a716-446655440000",
  "userId": "550e8400-e29b-41d4-a716-446655440000",
  "type": "REFRESH",
  "iat": 1705323600,
  "exp": 1705928400,
  "iss": "identity-service"
}
```

`jti` is the key for `refresh_token:{jti}` in Redis; used for rotation & reuse detection. `exp` = 7 days.

---

## Authorization (RBAC)

### Role Hierarchy

```
ADMIN: all permissions
  ├─ interview:create
  ├─ interview:read
  ├─ interview:view_all
  ├─ admin:view_results
  ├─ user:read_profile
  └─ user:update_profile

USER (default):
  ├─ interview:create
  ├─ interview:read
  ├─ user:read_profile
  └─ user:update_profile
```

### Decentralized Authorization Model

> **JWT is the source of truth.** Roles/permissions are embedded in the token; each service **authorizes locally** from claims — it does **not** call Identity Service on every request.
>
> Calling Identity to check a permission on every request is an **anti-pattern** (chatty service / distributed monolith): increases latency, turns Identity into a hot dependency + single point of failure, and is **redundant** since the data is already in the JWT.
>
> *Limitation:* claims can be **stale** until the access token expires (1h). Mitigation: blacklist on logout + `tv`/`token_ver` for immediate revocation.

### Permission Check Flow

```
Client ──REST (with JWT)──► API Gateway
    ├─ Verify JWT (signature + exp + blacklist; calls gRPC ValidateToken on cache-miss)
    ├─ Strip all X-User-* headers from client (prevents identity spoofing)
    └─ Propagate verified identity into gRPC metadata: userId, roles, permissions, tv
            │
            ▼
Backend Service (e.g. Core Interview)
    ├─ Read identity from gRPC metadata (does NOT call Identity, does NOT verify JWT itself)
    ├─ Authorize LOCALLY from permissions in metadata
    └─ allowed → proceed  |  denied → 403 Forbidden
```

**Sample code at a downstream service:**
```java
@Service
public class AuthorizationService {

    public boolean hasPermission(Set<String> callerPermissions, String permissionName) {
        return callerPermissions.contains(permissionName);
    }

    public boolean canViewInterview(CallerContext caller, UUID interviewId) {
        boolean isAdmin = hasPermission(caller.permissions(), "interview:view_all");
        boolean isOwner = getInterviewOwner(interviewId).equals(caller.userId());
        return isAdmin || isOwner;
    }
}

// Or declare directly (Spring Security reads from SecurityContext):
// @PreAuthorize("hasAuthority('interview:create')")
```

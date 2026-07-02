# Architecture — Identity Service

## Service Info

| Property | Value |
|----------|-------|
| **Service Name** | Identity Service |
| **Short Code** | `auth-svc` / `identity-svc` |
| **Language** | Java 17+ |
| **Framework** | Spring Boot 4.1.0 |
| **Build Tool** | Maven |
| **REST Port** | 8001 (health-check only) |
| **gRPC Port** | 8101 (all business logic) |
| **Status Endpoint** | `GET /actuator/health` |

---

## Responsibilities

```
┌──────────────────────────────────────────┐
│    Identity Service Responsibilities     │
├──────────────────────────────────────────┤
│                                          │
│ 1. User Management                       │
│    ├─ Profile management                 │
│    └─ User CRUD operations               │
│                                          │
│ 2. Authentication                        │
│    ├─ Login (JWT generation)             │
│    ├─ Registration (email validation)    │
│    ├─ Password hashing (BCrypt)          │
│    ├─ Token refresh                      │
│    ├─ Token validation                   │
│    └─ Logout (token invalidation)        │
│                                          │
│ 3. Authorization (RBAC)                  │
│    ├─ Role management                    │
│    ├─ Permission management              │
│    ├─ Role-Permission mapping            │
│    └─ Permission checking                │
│                                          │
│ 4. Token Management                      │
│    ├─ Access token (JWT, 1h)             │
│    ├─ Refresh token (7d)                 │
│    ├─ Token blacklist (revocation)       │
│    └─ Token expiration                   │
│                                          │
└──────────────────────────────────────────┘
```

---

## Service Interactions

```
Frontend (Angular)
    ↓ REST
API Gateway (Go)
    ├─ POST /auth/register
    ├─ POST /auth/login
    ├─ POST /auth/refresh-token
    ├─ POST /auth/logout
    ├─ GET /users/profile
    └─ ... (another Identity endpoints)
    ↓ gRPC (internal)
Identity Service (Java)
    ↓
PostgreSQL (user data, roles, permissions)
    ↓
Redis (refresh token, blacklist, RBAC cache, ...)
```

> Other backend services do **not** call Identity to check permissions/roles on every request —
> they authorize locally from JWT claims propagated by the Gateway (gRPC metadata).

---

## Layered Architecture

```
┌──────────────────────────────────────────────────┐
│    gRPC Adapter Layer  (@GrpcService)            │
│  ├─ AuthGrpcService    (4 methods)               │
│  ├─ UserGrpcService    (3 methods)               │
│  ├─ AdminGrpcService   (6 methods)               │
│  └─ IdentityGrpcService (2 methods, internal)    │
└──────────────────────────────────────────────────┘
                 ↓
┌──────────────────────────────────────────────────┐
│    Application Layer  (Use Cases)                │
│  ├─ LoginUseCase, RegisterUseCase                │
│  ├─ RefreshTokenUseCase, LogoutUseCase           │
│  ├─ GetProfileUseCase, UpdateProfileUseCase      │
│  ├─ ChangePasswordUseCase                        │
│  ├─ ValidateTokenUseCase, GetUserInfoUseCase     │
│  ├─ ListUsersUseCase, UpdateUserRoleUseCase      │
│  ├─ TokenService, JwtService                     │
│  └─ (role / permission use cases)                │
└────────────────┬─────────────────────────────────┘
                 ↓
┌──────────────────────────────────────────────────┐
│    Domain Repository Interfaces                  │
│  ├─ UserRepository   (domain/user/)              │
│  ├─ AuthRepository   (domain/auth/)              │
│  ├─ RoleRepository   (domain/role/)              │
│  └─ PermissionRepository (domain/permission/)    │
│                                                  │
│    Infrastructure Adapters                       │
│  ├─ UserRepositoryImpl  → UserJpaRepository      │
│  ├─ AuthRepositoryImpl  → AuthJpaRepository      │
│  └─ RedisTokenStore     → RedisTemplate          │
└────────────────┬─────────────────────────────────┘
                 ↓
┌──────────────────────────────────────────────────┐
│         Data Layer                               │
│  ├─ PostgreSQL (users, auth, role, permission,   │
│  │              auth_role, role_permission)      │
│  └─ Redis (refresh token, blacklist, RBAC cache) │
└──────────────────────────────────────────────────┘
```

> See `docs/db/schema.md` for PostgreSQL schema, `docs/db/redis.md` for Redis key patterns.

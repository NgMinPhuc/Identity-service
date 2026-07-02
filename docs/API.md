# API Reference — Identity Service

> Identity Service **only exposes REST for health-check**. All business logic is **gRPC**.
> The REST contract between Client ↔ Gateway is in `GATEWAY_API.md` (the API Gateway project).

---

## REST Endpoint

### GET /actuator/health
```
Service health check — no auth required

Request:
GET /actuator/health HTTP/1.1
Host: localhost:8001

Response (200 OK):
{
  "status": "UP",
  "service": "identity-service",
  "version": "1.0.0",
  "timestamp": "2024-01-15T10:00:00Z",
  "checks": {
    "database": "UP",
    "redis": "UP"
  }
}

Response (503 Service Unavailable):
{
  "status": "DOWN",
  "service": "identity-service",
  "checks": {
    "database": "DOWN",
    "redis": "UP"
  }
}
```

---

## gRPC Services

All business logic is grouped into 4 services:

| Service | RPC Methods |
|---------|-------------|
| `AuthService` | `Register`, `Login`, `RefreshToken`, `Logout` |
| `UserService` | `GetProfile`, `UpdateProfile`, `ChangePassword` |
| `AdminService` | `ListUsers`, `GetUser`, `UpdateUserRole`, `UpdateUserStatus`, `ListRoles`, `ListPermissions` |
| `IdentityService` (internal) | `ValidateToken`, `GetUserInfo` |

> Authorization is **decentralized**: downstream services authorize locally from JWT claims (propagated by the Gateway via metadata) — there is no `CheckPermission`/`GetUserRole` RPC.

---

## Code Pattern: gRPC → Use Case → Repository

The gRPC layer is a **thin adapter** (maps proto ↔ application DTO, delegates to a use case). Business logic lives in use cases. DB access uses the domain repository interface — never Spring Data directly.

```java
// 1) gRPC layer — thin adapter only, no try-catch (exceptions propagate to @GrpcAdvice)
@GrpcService
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthGrpcService extends AuthServiceGrpc.AuthServiceImplBase {
    LoginUseCase loginUseCase;
    AuthGrpcMapper mapper;

    @Override
    public void login(LoginRequest req, StreamObserver<LoginResponse> obs) {
        LoginResult result = loginUseCase.execute(mapper.toCommand(req));
        obs.onNext(mapper.toResponse(result));
        obs.onCompleted();
    }
}

// 2) Use case — pure business logic, protocol-agnostic
@Service
@Transactional
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class LoginUseCase {
    AuthRepository authRepository;      // domain interface, not Spring Data
    PasswordEncoder passwordEncoder;
    TokenService tokenService;

    public LoginResult execute(LoginCommand cmd) {
        Auth auth = authRepository.findByEmail(cmd.email())
            .orElseThrow(() -> new InvalidCredentialsException());
        if (!passwordEncoder.matches(cmd.password(), auth.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return tokenService.issueTokens(auth);
    }
}

// 3) Domain repository interface — no Spring/JPA imports
// domain/auth/AuthRepository.java
public interface AuthRepository {
    Optional<Auth> findByEmail(String email);
    Auth save(Auth auth);
}

// 4) Infrastructure adapter — implements the domain interface using Spring Data internally
// infrastructure/persistence/repository/AuthRepositoryImpl.java
@Repository
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthRepositoryImpl implements AuthRepository {
    AuthJpaRepository jpaRepository;
    AuthEntityMapper mapper;

    @Override
    public Optional<Auth> findByEmail(String email) {
        return jpaRepository.findByEmail(email).map(mapper::toDomain);
    }
}

// 5) Exception handler — centralized @GrpcAdvice, not inside @GrpcService
// api/grpc/GrpcExceptionHandler.java
@GrpcAdvice
public class GrpcExceptionHandler {
    @GrpcExceptionHandler(InvalidCredentialsException.class)
    public StatusRuntimeException handleInvalidCredentials(InvalidCredentialsException e) {
        log.warn("Invalid credentials: {}", e.getMessage());
        return Status.UNAUTHENTICATED.withDescription(e.getMessage()).asRuntimeException();
    }
}
```

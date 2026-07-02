# FLOW.md — Hướng dẫn làm việc với Claude Code

Claude Code được cấu hình với `"defaultMode": "plan"` — nó **luôn luôn trình bày kế hoạch và chờ bạn phê duyệt** trước khi chỉnh sửa bất kỳ file nào. Tài liệu này hướng dẫn cách dùng vòng lặp đó hiệu quả cho dự án này.

---

## 1. Vòng lặp phát triển tính năng

Đây là trình tự bắt buộc từ ý tưởng đến commit. **Không bao giờ bắt đầu bằng Java — bắt đầu bằng proto.**

```
Ý tưởng → /proto-design → duyệt proto → /api-design → /db-migration (nếu cần) → implement từng layer → test → /code-review → /prep-commit
```

### Chi tiết từng bước

| Bước | Bạn làm gì | Claude làm gì |
|------|------------|---------------|
| 1. Thiết kế proto | `/proto-design — thêm GetUserByEmail vào UserService` | Tạo file `.proto` trong `src/main/proto/`; chờ bạn duyệt |
| 2. Sinh lại stub | Duyệt bước `./scripts/mvn.sh proto` trong plan | Hook tự chạy kiểm tra breaking change so với `main` + đếm số stub |
| 3. Schema DB (nếu cần) | `/db-migration — thêm cột phone_number vào users` | Đặt tên file `V{YYYYMMDD}__mô_tả.sql`, đặt vào `db/migration/` |
| 4. Implement các layer | Mô tả tính năng | Làm từ trên xuống: grpcService → mapper → usecase → entity → repository → jpa |
| 5. Viết test | `"Dùng qa-tester agent viết test cho X"` | Spawn qa-tester; chạy `./scripts/mvn.sh test` |
| 6. Review | `/code-review` | Spawn code-reviewer; kiểm tra theo 5 rule files |
| 7. Commit | `/prep-commit` | Chọn file staging, viết conventional commit message |

### Bảng đặt tên theo layer

| Layer | Pattern tên class | Ví dụ |
|-------|------------------|-------|
| `api/grpcService` | `{Domain}GrpcService` | `UserGrpcService` |
| `api/mapper` | `{Domain}GrpcMapper` | `UserGrpcMapper` |
| `application/usecase` | `{Action}{Domain}UseCase` | `CreateUserUseCase` |
| `domain/entity` | `{Domain}Entity` | `UserEntity` |
| `domain/repository` | `{Domain}Repository` | `UserRepository` |
| `infrastructure/jpa` | `{Domain}JpaRepository` | `UserJpaRepository` |

---

## 2. Chiến lược tạo Task

Dùng `TaskCreate` khi tính năng **đụng đến 3+ file hoặc có thứ tự phụ thuộc kéo dài qua nhiều prompt**.
Một task = một đơn vị công việc có thể review và commit độc lập.

### Khi nào tạo task

| Tình huống | Hành động |
|------------|-----------|
| Một gRPC method mới từ đầu đến cuối | 4 task: (1) proto, (2) migration, (3) implement, (4) test |
| Sửa bug trong một method | Không cần task — prompt trực tiếp |
| Refactor một use case | Một task |
| Migration 1 dòng, không có logic mới | Không cần task |

### Ví dụ — "Thêm GetUserByEmail RPC"

Nói với Claude: `"Tạo tasks để thêm gRPC method GetUserByEmail."`
Claude đề xuất breakdown → bạn điều chỉnh độ chi tiết → duyệt → thực thi.

Các task dự kiến:
```
1. Thiết kế GetUserByEmail proto (UserService)
2. Implement GetUserByEmailUseCase + JPA query
3. Kết nối UserGrpcService.getUserByEmail + mapper
4. Viết test cho GetUserByEmail (InProcessChannelBuilder)
```

### Vòng đời của task

```
TaskCreate (tiêu đề, mô tả)
  → Claude đặt status: in_progress khi bắt đầu
  → Claude đặt status: completed khi xong
  → TaskList để xem trạng thái qua nhiều session
```

---

## 3. Bảng chọn Agent & Skill

### Skill — gõ `/tên-skill` trong message của bạn

| Skill | Dùng khi | Ví dụ prompt |
|-------|----------|--------------|
| `/proto-design` | **Bước đầu tiên** cho bất kỳ tính năng mới nào | `"/proto-design — thêm AssignRoleToUser vào RoleService"` |
| `/api-design` | Muốn có cả proto lẫn Java skeleton cùng lúc | `"/api-design — thiết kế CreatePermission gồm cả grpcService stub và error mapping"` |
| `/db-migration` | Thêm/sửa cột hoặc bảng | `"/db-migration — thêm last_login_at TIMESTAMP nullable vào users"` |
| `/code-review` | Trước mỗi commit | `"/code-review"` — tự đọc `git diff`; thêm `"tập trung vào error-handling rules"` nếu cần |
| `/debug` | Lỗi gRPC, service không khởi động, Redis miss | `"/debug — INTERNAL trên AuthService/Login, traceId=abc123"` + paste stack trace |
| `/refactor` | Code chạy được nhưng vi phạm rule | `"/refactor — LoginUseCase dùng @Autowired field injection và bare RuntimeException"` |
| `/deploy` | Build + push + verify health | `"/deploy"` — chạy pre-deploy checklist trước |
| `/prep-commit` | Sẵn sàng commit | `"/prep-commit"` |

**Quy tắc:** `/proto-design` hoặc `/api-design` phải là **skill đầu tiên** cho bất kỳ gRPC method mới nào.

### Agent — gọi bằng cách đề cập tên trong prompt

| Agent | Dùng khi | Ví dụ prompt |
|-------|----------|--------------|
| `code-reviewer` | Cần audit độc lập về security hoặc correctness | `"Dùng code-reviewer agent để audit các thay đổi trong AuthGrpcService"` |
| `qa-tester` | Cần thiết kế, viết và chạy test | `"Dùng qa-tester agent để thêm test cho CreateUserUseCase"` |
| `researcher` | Tìm hiểu API lạ, so sánh thư viện, best practice | `"Dùng researcher agent: cách đúng để propagate MDC traceId qua virtual threads trong Spring Boot 4.1"` |

**Skill vs Agent:**
- **Skill** → tạo code trực tiếp trong working tree (cùng session hiện tại)
- **Agent** → sub-session độc lập; trả về báo cáo tóm tắt; không chia sẻ context file của bạn

---

## 4. Quy trình Plan Mode

Claude luôn hiển thị kế hoạch đánh số trước khi đụng vào bất kỳ file nào. Nhiệm vụ của bạn: đọc, duyệt hoặc sửa.

### Kế hoạch trông như thế nào

```
1. Thêm GetUserByEmailRequest/Response vào src/main/proto/user_service.proto
2. Chạy ./scripts/mvn.sh proto — sinh lại Java stubs
3. Tạo GetUserByEmailQuery record trong application/query/
4. Tạo GetUserByEmailUseCase trong application/usecase/
5. Thêm findByEmail() vào UserRepository và UserJpaRepository
```

### Checklist trước khi duyệt

- [ ] Thứ tự layer đúng từ trên xuống: grpcService → mapper → usecase → domain → repository → jpa
- [ ] Các thay đổi proto có bước `./scripts/mvn.sh proto`
- [ ] Mọi proto response message mới đều có `string request_id = 1`
- [ ] File migration dùng đúng format `V{YYYYMMDD}__mô_tả.sql`
- [ ] Không có bước nào sửa `pom.xml`, `Dockerfile`, hoặc migration đã được apply

### Sửa kế hoạch sai

**Không** duyệt — trả lời trực tiếp:
```
"Bước 4 sai — GetUserByEmailUseCase đã tồn tại rồi, hãy mở rộng nó.
 Thêm nữa: bước repository (5) phải đứng trước bước use case (4)."
```
Claude sẽ sửa lại kế hoạch và hiển thị lần nữa. Không bao giờ duyệt kế hoạch mà bạn không hiểu đầy đủ.

---

## 5. Cách viết Prompt hiệu quả

### Cấu trúc prompt tốt

```
[Skill hoặc ngữ cảnh] + [tên domain chính xác] + [cái gì, không phải làm như thế nào] + [error code nếu cần]
```

### So sánh prompt tốt và xấu

| Xấu | Tốt |
|-----|-----|
| `"Thêm method lấy user"` | `"Thêm GetUserByEmail vào UserGrpcService — NOT_FOUND nếu không có user với email đó"` |
| `"Fix bug login"` | `"/debug — Login trả về UNAUTHENTICATED cho credentials hợp lệ; traceId=xyz; lỗi ở LoginUseCase dòng 34"` |
| `"Refactor auth service"` | `"/refactor — AuthGrpcService dùng @Autowired field injection; thay bằng constructor injection"` |
| `"Thêm column"` | `"/db-migration — thêm phone_number VARCHAR(20) NULLABLE vào users; thêm index idx_users_phone"` |
| `"Viết test"` | `"Dùng qa-tester agent viết test cho LoginUseCase: login thành công, sai password, tài khoản bị disable"` |

### Từ vựng domain Claude hiểu — dùng đúng những từ này

**Tables:** `users`, `auth`, `role`, `permission`, `role_permission`, `auth_role`

**Exceptions:** `IdentityException(ErrorCode.USER_NOT_FOUND)` — không nói "throw exception" hay "return error"

**gRPC statuses:** `NOT_FOUND`, `UNAUTHENTICATED`, `PERMISSION_DENIED`, `INVALID_ARGUMENT`, `INTERNAL`

**Annotations:** `@Transactional(readOnly = true)` cho query, `@Transactional` cho write; `@RequiredArgsConstructor` + `@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)` trên mọi Spring bean

---

## 6. Những gì chạy tự động (Hooks)

Những thứ này **tự động chạy** — bạn không cần kích hoạt.

| Trigger | Cái gì chạy | Cần chú ý gì |
|---------|-------------|--------------|
| Bất kỳ `Edit(*.java)` nào | Spotless auto-format | Tự format lại; không cần làm gì |
| `./scripts/mvn.sh run` | Kiểm tra 7 biến môi trường bắt buộc | **Block** startup nếu thiếu biến — export trước |
| `./scripts/mvn.sh run` | Cảnh báo nếu migration chưa commit | Review cảnh báo trước khi tiếp tục |
| `./scripts/mvn.sh proto` | `buf breaking --against .git#branch=main` | Warning (không phải fail) — nghĩa là các consumer gRPC cần cập nhật |
| `./scripts/mvn.sh proto` | Kiểm tra số lượng stub > 0 | Bắt lỗi proto build thầm lặng |
| Kết thúc session (Stop) | Security scan trên files đã thay đổi | Cờ `@Autowired`, `System.out`, `printStackTrace`, hardcoded secrets |
| Kết thúc session (Stop) | In tóm tắt staged/unstaged/untracked | Giúp quyết định commit gì |
| Kết thúc session (Stop) | Slack + âm thanh `Blow.aiff` | Thông báo session kết thúc |
| Sự kiện Notification | `Glass.aiff` + Slack | Claude cần input hoặc vừa xong task nền |

**Quan trọng:** `mvn` và `./mvnw` bị **cấm** trong `settings.json`. Luôn dùng `./scripts/mvn.sh`.

---

## 7. Cách dùng Memory

Memory tồn tại qua nhiều session tại `.claude/memory.md` và `~/.claude/projects/*/memory/`.
Hiện tại đang trống — hãy bổ sung dần khi bạn khám phá ra điều gì đó không hiển nhiên.

### Nên lưu những gì

| Lưu khi | Ví dụ |
|---------|-------|
| Quyết định kiến trúc không hiển nhiên | `"Refresh token rotation sau mỗi lần dùng — blacklist token cũ trong Redis ngay lập tức"` |
| Lỗi lặp lại đã được sửa | `"Luôn thêm composite index (user_id, created_at) cho query phân trang trên auth_role"` |
| Hành vi của hệ thống bên ngoài | `"API Gateway gửi traceId qua gRPC metadata key x-trace-id — đọc trong interceptor"` |
| Ngoại lệ rule được chấp thuận | `"pom.xml spring-security được bump thủ công ngày 2026-03-01 — đã review"` |

### Cách lưu

```
"Nhớ: [sự kiện]. Lưu vào project memory."
```

### Không nên lưu
- Những gì đã có trong `CLAUDE.md` hoặc rule files (tự load mỗi session)
- Quyết định tạm thời hoặc công việc đang làm dở
- Các bước hướng dẫn (dùng skill cho mục đó)

---

## Tham khảo nhanh

```bash
# Khởi động infra (PostgreSQL + Redis)
docker compose -f infra/docker/docker-compose.dev.yml up -d

# Export env vars (hoặc source .env.local)
export DB_HOST=localhost DB_PORT=5432 DB_NAME=identity_service_db \
       DB_USERNAME=postgres DB_PASSWORD=secret \
       REDIS_HOST=localhost REDIS_PORT=6379 JWT_SECRET=dev-only

# Các lệnh thường dùng (luôn qua scripts/mvn.sh)
./scripts/mvn.sh run        # Khởi động service (dev profile)
./scripts/mvn.sh test       # Chạy tất cả test
./scripts/mvn.sh proto      # Sinh lại gRPC stubs
./scripts/mvn.sh spotless   # Format Java files
./scripts/mvn.sh package    # Build JAR
./scripts/mvn.sh clean      # Xóa target/
```

### Files cần phê duyệt của con người trước khi sửa

| File | Lý do |
|------|-------|
| `pom.xml` | Transitive classpath — cần tech lead review |
| `Dockerfile` | Do infra team quản lý |
| `src/main/proto/**/*.proto` | gRPC contract — breaking change ảnh hưởng mọi consumer |
| `.env.prod`, `*.pem` | Production secrets |
| Bất kỳ Flyway migration đã được apply | Sửa sẽ phá vỡ Flyway checksum table |

# Hướng Dẫn Setup Dự Án Identity Service Từ Đầu

Tài liệu này dành cho người mới clone repo và cần chạy service lần đầu từ số 0.

---

## Yêu Cầu Trước Khi Bắt Đầu

| Công cụ | Phiên bản | Kiểm tra |
|---------|-----------|----------|
| Java | 17+ | `java -version` |
| Maven | 3.9+ (hoặc dùng `./mvnw` có sẵn) | `./mvnw -version` |
| Docker | 24+ | `docker version` |
| Docker Compose | v2 plugin | `docker compose version` |
| Claude Code CLI | latest | `claude --version` |

> **Không cần cài Maven toàn cục** — dự án có sẵn Maven Wrapper (`./mvnw`). Tuy nhiên, **không gọi `./mvnw` trực tiếp** — luôn dùng `./scripts/mvn.sh` (lý do xem phần 4).

---

## Bước 1 — Clone Repo

```bash
git clone <repo-url>
cd Identity-service
```

Cấu trúc thư mục chính:

```
Identity-service/
├── src/
│   ├── main/java/          ← Code Java (api, application, domain, infrastructure)
│   ├── main/proto/         ← Định nghĩa gRPC (.proto files)
│   └── main/resources/     ← Cấu hình (application.yml, Flyway migrations)
├── docs/                   ← Tài liệu dự án
├── scripts/
│   ├── mvn.sh              ← Wrapper Maven (dùng cái này)
│   └── docker.sh           ← Wrapper Docker Compose
├── .claude/                ← Cấu hình Claude Code (rules, skills, hooks)
├── CLAUDE.md               ← Context chính cho Claude Code
├── docker-compose.yml      ← PostgreSQL + Redis + Adminer
└── .env.example            ← Template biến môi trường
```

---

## Bước 2 — Tạo File Biến Môi Trường

Copy template và điền giá trị thực:

```bash
cp .env.example .env.local
```

Mở `.env.local` và sửa:

```bash
# SERVER
PORT=8001
GRPC_PORT=8101

# DATABASE — dùng giá trị từ docker-compose.yml
DB_HOST=localhost
DB_PORT=5432
DB_NAME=identity_service_db
DB_USERNAME=postgres
DB_PASSWORD=secret          # đổi thành password bạn muốn

# REDIS
REDIS_HOST=localhost
REDIS_PORT=6379

# JWT
JWT_SECRET=dev-only-secret-change-in-prod   # ít nhất 32 ký tự
JWT_EXPIRATION=3600000                       # 1 giờ (milliseconds)
JWT_REFRESH_EXPIRATION=604800000             # 7 ngày

# GITHUB PAT (chỉ cần nếu dùng MCP GitHub server)
GITHUB_PAT=ghp_xxxxxxxxxxxx
```

Sau đó export vào shell hiện tại:

```bash
export $(grep -v '^#' .env.local | xargs)
export SPRING_PROFILES_ACTIVE=dev
```

> **Không commit `.env.local`** — file này đã có trong `.gitignore`.

---

## Bước 3 — Khởi Động Infrastructure (PostgreSQL + Redis)

```bash
./scripts/docker.sh up
```

Lệnh này chạy `docker compose up -d` với PostgreSQL (port 5432), Redis (port 6379), và Adminer (port 8080 — UI xem database).

Kiểm tra đã lên chưa:

```bash
./scripts/docker.sh ps
```

Nếu muốn xem log của container:

```bash
./scripts/docker.sh logs
```

---

## Bước 4 — Biên Dịch và Chạy Service

Compile trước để kiểm tra không có lỗi:

```bash
./scripts/mvn.sh compile
```

Chạy service với profile `dev`:

```bash
./scripts/mvn.sh run
```

Flyway sẽ tự động chạy migration khi service khởi động. Kiểm tra service đã lên:

```bash
curl http://localhost:8001/actuator/health
```

Kết quả mong đợi:

```json
{
  "status": "UP",
  "checks": {
    "database": "UP",
    "redis": "UP"
  }
}
```

gRPC business logic chạy trên port **8101** — không có REST endpoint nào cho business logic.

---

## Bước 5 — Chạy Test

```bash
./scripts/mvn.sh test
```

Test dùng H2 in-memory (không cần PostgreSQL thật) và embedded Redis trên port **6370** (khác port Redis thật 6379 để tránh xung đột). Flyway bị tắt trong test profile.

---

## Tóm Tắt Lệnh Hay Dùng

| Lệnh | Làm gì |
|------|--------|
| `./scripts/docker.sh up` | Bật PostgreSQL + Redis + Adminer |
| `./scripts/docker.sh down` | Tắt containers (giữ data) |
| `./scripts/mvn.sh run` | Chạy service (dev profile) |
| `./scripts/mvn.sh test` | Chạy toàn bộ test |
| `./scripts/mvn.sh compile` | Biên dịch Java |
| `./scripts/mvn.sh spotless` | Auto-format code (chạy sau khi sửa) |
| `./scripts/mvn.sh proto` | Tái tạo gRPC stubs từ .proto |
| `./scripts/mvn.sh package` | Build JAR để deploy |
| `./scripts/mvn.sh clean` | Xóa thư mục `target/` |

> **Tại sao không gọi `mvn` hoặc `./mvnw` trực tiếp?**
> `./scripts/mvn.sh` là wrapper được cấu hình trong `.claude/settings.json` — Claude Code biết được lệnh nào được phép chạy. Gọi thẳng `mvn` sẽ bị chặn bởi permission `deny`.

---

## Xử Lý Lỗi Thường Gặp

**Service không kết nối được database:**
```bash
# Kiểm tra container PostgreSQL có chạy không
./scripts/docker.sh ps
# Kiểm tra env vars đã export chưa
echo $DB_HOST $DB_PORT
```

**Port 8001 hoặc 8101 đã bị chiếm:**
```bash
lsof -i :8001
lsof -i :8101
```

**Flyway checksum error:**
Không bao giờ sửa migration file đã apply. Tạo migration mới để fix.

**gRPC stubs lỗi sau khi sửa .proto:**
```bash
./scripts/mvn.sh proto   # tái tạo stubs
./scripts/mvn.sh compile # kiểm tra compile
```

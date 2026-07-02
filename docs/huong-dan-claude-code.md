# Hướng Dẫn Cấu Hình Claude Code Cho Dự Án

Tài liệu này giải thích cách cấu hình Claude Code cho dự án mới hoặc thêm Claude vào dự án đã có sẵn. Dùng Identity-service này làm ví dụ thực tế.

---

## Cài Đặt Claude Code CLI

```bash
npm install -g @anthropic/claude-code
```

Kiểm tra:

```bash
claude --version
```

Vào thư mục dự án và khởi động:

```bash
cd Identity-service
claude
```

---

## Cấu Trúc Thư Mục `.claude/`

Đây là thư mục trung tâm của toàn bộ cấu hình Claude Code:

```
.claude/
├── settings.json          ← Phân quyền & hooks (tất cả dev trong team dùng)
├── settings.local.json    ← Override cá nhân (không commit)
├── rules/                 ← Quy tắc coding tự động nạp vào mỗi session
│   ├── coding-style.md
│   ├── domain.md
│   ├── persistence.md
│   ├── security.md
│   ├── error-handling.md
│   ├── observability.md
│   ├── testing.md
│   ├── transport-grpc.md
│   ├── transport-rest.md
│   └── messaging.md
├── skills/                ← Slash commands tùy chỉnh (/api-design, /debug, v.v.)
│   ├── api-design.md
│   ├── db-migration.md
│   ├── debug.md
│   └── ...
├── agents/                ← Multi-agent routines
│   ├── code-reviewer.md
│   ├── qa-tester.md
│   └── research.md
└── hooks/                 ← Scripts chạy tự động (pre/post tool use, stop)
    ├── pre-tool-use/
    ├── post-tool-use/
    ├── notification/
    └── stop/
```

---

## CLAUDE.md — File Context Chính

`CLAUDE.md` (ở root dự án) là file Claude đọc **đầu tiên** trong mỗi session. Nó giải thích:
- Dự án là gì, làm gì
- Tech stack, ports, database
- Cấu trúc code (package structure)
- Lệnh dev hay dùng
- **Ranh giới tuyệt đối không được chạm** (Do Not Touch)

**Dự án mới cần CLAUDE.md tối thiểu có:**
```markdown
# Tên Dự Án

## Mô tả ngắn
Service này làm gì, belong vào hệ thống nào.

## Tech Stack
- Language/Framework: ...
- Database: ...
- Ports: ...

## Lệnh Dev
| Lệnh | Mô tả |
|------|-------|
| `make run` | Chạy service |
| `make test` | Chạy test |

## Ranh Giới Không Chạm
- `pom.xml` — cần review của tech lead
- `Dockerfile` — infra team quản lý
```

### CLAUDE.local.md — Override Cá Nhân

File này **không commit** (đã có trong `.gitignore`). Dùng để override cho máy cá nhân:

```markdown
# Local Developer Overrides

## Biến môi trường local
export DB_HOST=localhost
export DB_PASSWORD=mypassword
```

---

## settings.json — Phân Quyền và Hooks

Đây là file quan trọng nhất kiểm soát những gì Claude **được phép** và **không được phép** làm.

### Phân Quyền (Permissions)

```json
{
  "permissions": {
    "defaultMode": "plan",
    "allow": [
      "Edit(src/main/resources/*)",     // cho phép sửa config
      "Edit(src/test/*)",                // cho phép sửa test
      "Bash(git status)",                // cho phép git readonly
      "Bash(./scripts/*)"               // cho phép chạy scripts
    ],
    "deny": [
      "Edit(*pom.xml)",                  // chặn sửa dependencies
      "Edit(*Dockerfile*)",              // chặn sửa infra
      "Bash(git push --force*)",         // chặn force push
      "Bash(mvn *)",                     // chặn gọi mvn trực tiếp
      "ReadFile(*.env.prod*)"            // chặn đọc secrets prod
    ]
  }
}
```

`defaultMode: "plan"` — Claude phải trình bày kế hoạch trước khi làm, không tự ý chạy lệnh ngay.

### Hooks — Tự Động Hóa

Hooks là scripts chạy tự động khi Claude dùng một tool nhất định:

| Hook Type | Khi nào chạy | Ví dụ trong dự án này |
|-----------|-------------|----------------------|
| `PreToolUse` | Trước khi Claude chạy tool | Kiểm tra env vars trước khi run service |
| `PostToolUse` | Sau khi Claude chạy tool | Auto-lint sau khi sửa file Java |
| `Notification` | Mỗi khi có notification | Phát âm thanh Glass.aiff |
| `Stop` | Khi Claude kết thúc turn | Security scan, summary diff |

**Hooks trong dự án này:**

```json
"hooks": {
  "PreToolUse": [
    {
      "matcher": "Bash(./scripts/mvn.sh run)",
      "hooks": [
        { "command": "bash .claude/hooks/pre-tool-use/check-env-vars.sh" },
        { "command": "bash .claude/hooks/pre-tool-use/check-migration-state.sh" }
      ]
    }
  ],
  "PostToolUse": [
    {
      "matcher": "Edit(*)",
      "hooks": [
        { "command": "bash .claude/hooks/post-tool-use/java-lint-fix.sh" }
      ]
    }
  ]
}
```

Nghĩa là: mỗi khi Claude sửa một file Java, hook `java-lint-fix.sh` tự chạy Spotless để format code — không cần nhớ chạy thủ công.

---

## rules/ — Quy Tắc Coding Tự Động Nạp

Mỗi file trong `.claude/rules/` được Claude đọc **tự động** trong mỗi session (không cần nhắc). Đây là cách "bắt" Claude tuân theo convention của team:

| File | Kiểm soát gì |
|------|-------------|
| `coding-style.md` | Constructor injection, naming convention, logging |
| `domain.md` | Domain object vs JPA entity, RBAC model |
| `persistence.md` | JPA entity location, Flyway naming, Redis key |
| `security.md` | BCrypt strength 12, JWT payload, token rotation |
| `error-handling.md` | gRPC Status code mapping, @GrpcAdvice |
| `testing.md` | H2 in-memory, AssertJ, embedded Redis 6370 |
| `transport-grpc.md` | gRPC thin adapter, không để business logic ở đây |
| `transport-rest.md` | HTTP 8001 chỉ health-check, không có REST business |

**Ví dụ rule ngắn** (`coding-style.md`):
```markdown
## Dependency Injection
- Constructor injection ONLY. Never @Autowired on field.
- Use @RequiredArgsConstructor + @FieldDefaults(makeFinal = true).
```

Claude sẽ luôn theo rule này mà không cần nhắc lại trong chat.

---

## skills/ — Slash Commands Tùy Chỉnh

Skills là workflow được viết sẵn, gọi bằng `/skill-name` trong chat:

| Skill | Gọi bằng | Làm gì |
|-------|----------|--------|
| api-design | `/api-design` | Thiết kế gRPC endpoint mới (proto + Java skeleton) |
| db-migration | `/db-migration` | Viết Flyway SQL migration |
| debug | `/debug` | Điều tra bug, startup failure, gRPC error |
| prep-commit | `/prep-commit` | Stage files + viết conventional commit message |
| code-review | `/code-review` | Review diff theo project rules |
| deploy | `/deploy` | Build image, deploy, verify health |

**Ví dụ dùng:**
```
/api-design Thêm endpoint ChangeEmail vào UserService
```
Claude sẽ theo đúng workflow trong `skills/api-design.md` thay vì tự suy nghĩ cách làm.

---

## .mcp.json — Kết Nối MCP Servers

MCP (Model Context Protocol) cho phép Claude dùng tools bên ngoài. Dự án này cấu hình 3 server:

```json
{
  "mcpServers": {
    "github": {
      "type": "http",
      "url": "https://api.githubcopilot.com/mcp/",
      "headers": { "Authorization": "Bearer ${GITHUB_PAT}" }
    },
    "postgres": {
      "command": "npx",
      "args": ["@modelcontextprotocol/server-postgres", "postgresql://..."]
    },
    "fetch": {
      "command": "npx",
      "args": ["@modelcontextprotocol/server-fetch"]
    }
  }
}
```

| Server | Dùng để |
|--------|---------|
| `github` | Đọc issues, PRs, comments trên GitHub |
| `postgres` | Claude đọc/query thẳng vào database (để debug, inspect schema) |
| `fetch` | Claude fetch URL bên ngoài (docs, API specs) |

> Nếu không muốn bật MCP nào đó locally, thêm vào `settings.local.json`:
> ```json
> { "mcpServers": { "postgres": { "disabled": true } } }
> ```

---

## Checklist Setup Claude Code Cho Dự Án Mới

Tối thiểu cần:

- [ ] `CLAUDE.md` ở root với: mô tả service, tech stack, lệnh dev, Do Not Touch list
- [ ] `.claude/settings.json` với `defaultMode: "plan"` và deny list cho files nhạy cảm
- [ ] `.claude/rules/` với ít nhất 1-2 file quy tắc quan trọng nhất của team

Nâng cao (tùy dự án):

- [ ] `CLAUDE.local.md` để override local (add vào `.gitignore`)
- [ ] `.claude/skills/` cho các workflow lặp lại nhiều (commit, migration, deploy)
- [ ] `.claude/hooks/` để tự động hóa (lint, security scan, notification)
- [ ] `.mcp.json` nếu cần Claude truy cập GitHub/database/web

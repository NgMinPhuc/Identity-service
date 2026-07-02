# Hướng Dẫn Dùng Agent Hiệu Quả Trong Claude Code

Đây là kỹ năng quan trọng nhất để làm việc nhanh với Claude Code. Dùng agent sai cách sẽ chậm, tốn tokens, và ra kết quả generic. Dùng đúng cách sẽ xử lý được task phức tạp mà chat thường không làm được.

---

## Agent Là Gì?

Khi Claude dùng Agent tool, nó spawn một **instance Claude Code riêng biệt** để xử lý một task độc lập. Instance đó:

- **Không nhớ** conversation hiện tại của bạn
- Có bộ tools riêng (đọc file, grep, chạy lệnh, v.v.)
- Chạy độc lập — có thể song song với agents khác
- Trả về một kết quả duy nhất khi xong

Hãy hình dung như thuê thêm một lập trình viên chỉ để làm một task cụ thể, sau đó báo cáo lại cho bạn.

---

## Khi Nào Nên Dùng Agent

**Dùng agent khi:**
- Task cần khám phá nhiều file, không biết file nào liên quan
- Task độc lập, không cần kết quả trước để làm
- Muốn chạy song song nhiều task cùng lúc
- Muốn bảo vệ context hiện tại khỏi bị flood bởi search results
- Cần "con mắt thứ hai" không bị ảnh hưởng bởi context hiện tại (ví dụ: code review)

**KHÔNG dùng agent khi:**
- Câu hỏi đơn giản, 1-2 bước
- Đã biết chính xác file cần đọc (dùng Read tool trực tiếp)
- Task phụ thuộc vào kết quả của task trước (phải làm tuần tự)
- Task nhỏ mà overhead spawn agent còn tốn hơn tự làm

---

## Các Agent Types Có Sẵn

### Agent Types Tích Hợp Sẵn

| Type | Khi nào dùng | Ví dụ |
|------|-------------|-------|
| **Explore** | Tìm code, grep symbol, "file X ở đâu?" | "Tìm tất cả chỗ dùng JwtService" |
| **Plan** | Thiết kế approach trước khi code | "Nên implement RefreshToken thế nào?" |
| **code-reviewer** | Review diff độc lập, không bị bias | "Review PR này có bug không?" |
| **qa-tester** | Viết và chạy test cases | "Viết test cho LoginUseCase" |
| **researcher** | Tra cứu docs, so sánh thư viện | "Spring gRPC vs grpc-java khác gì?" |
| **claude** (general) | Mọi task không fit loại khác | Task viết code phức tạp |

### Agent Types Tùy Chỉnh Của Dự Án Này

Định nghĩa trong `.claude/agents/`:

| Agent | File | Dùng để |
|-------|------|---------|
| `code-reviewer` | `.claude/agents/code-reviewer.md` | Review theo đúng rules của dự án |
| `qa-tester` | `.claude/agents/qa-tester.md` | Viết test theo pattern của dự án |
| `research` | `.claude/agents/research.md` | Research codebase |

---

## Cách Viết Prompt Cho Agent Hiệu Quả

Đây là phần quan trọng nhất. Agent **bắt đầu lạnh** — nó không biết bạn đang làm gì, không thấy conversation, không có context gì cả. Prompt tệ → kết quả generic và vô dụng.

### Nguyên Tắc Viết Prompt

**1. Cung cấp đủ context — agent không thấy conversation của bạn**

```
❌ Tệ:
"Tìm bug trong authentication"

✅ Tốt:
"Tìm bug trong LoginUseCase tại src/main/java/.../application/auth/LoginUseCase.java.
Vấn đề: login thành công nhưng refresh token không được lưu vào Redis.
Kiểm tra flow từ LoginUseCase → JwtService → RedisTokenStore."
```

**2. Nói rõ output mong muốn**

```
❌ Tệ:
"Xem code auth"

✅ Tốt:
"Đọc LoginUseCase và báo cáo: (1) flow chính xử lý login như thế nào,
(2) những edge case nào chưa được handle, (3) dưới 200 từ."
```

**3. Nói scope cho Explore agents**

```
"Search breadth: quick"      → 1 lookup duy nhất, biết chính xác tên file/symbol
"Search breadth: medium"     → Khám phá vừa phải, không chắc chắn vị trí
"Search breadth: very thorough" → Tìm khắp nơi, cần toàn cảnh
```

**4. KHÔNG để agent làm synthesis — đó là việc của conversation chính**

```
❌ Sai:
"Dựa trên findings của mày, hãy fix bug đó"
(Agent không biết findings là gì — nó không thấy conversation trước)

✅ Đúng:
Agent báo cáo findings → bạn đọc kết quả → bạn (hoặc Claude chính) quyết định fix gì
```

---

## Ví Dụ Thực Tế Với Dự Án Này

### Ví dụ 1 — Tìm code với Explore agent

**Tình huống:** Muốn biết token blacklist được implement ở đâu.

```
Dùng Explore agent:
"Tìm tất cả chỗ trong codebase liên quan đến token blacklist.
Cụ thể tìm: (1) class nào dùng key 'blacklist:{jti}',
(2) RedisTokenStore implement logic này ở đâu.
Chỉ cần file path + line number, không cần giải thích dài.
Search breadth: medium."
```

### Ví dụ 2 — Chạy 2-3 Explore agents song song

**Tình huống:** Muốn hiểu toàn bộ flow Register (gRPC → UseCase → DB → Redis) cùng lúc.

Gửi một message với 3 agent calls:
- Agent 1: "Đọc AuthGrpcService, tập trung vào method Register — nó gọi gì và map proto thế nào?"
- Agent 2: "Đọc RegisterUseCase, mô tả: validate input → hash password → save user → tạo token"
- Agent 3: "Tìm Flyway migration tạo bảng users và auth, list tên cột và kiểu dữ liệu"

Cả 3 chạy song song → kết quả về cùng lúc → bạn có toàn cảnh nhanh hơn nhiều.

### Ví dụ 3 — Code review độc lập

**Tình huống:** Vừa viết xong LoginUseCase, muốn review trước khi commit.

```
Dùng code-reviewer agent:
"Review LoginUseCase tại src/main/java/.../application/auth/LoginUseCase.java.
Dự án này dùng Spring Boot 4.1 + gRPC. Rules quan trọng:
- Constructor injection only, không @Autowired
- @Transactional chỉ ở service/use-case, không ở @GrpcService
- BCrypt strength 12
- Không log password hoặc token
- Blacklist TTL phải bằng remaining token lifetime, không phải fixed value
Tìm: bug correctness, security issues, vi phạm rules trên. Không refactor style."
```

### Ví dụ 4 — Dùng skill /code-review thay vì tự viết prompt

```
/code-review
```

Skill này tự biết cách review theo đúng rules của dự án (đọc từ `.claude/rules/`). Nhanh hơn viết prompt thủ công.

Nâng cao hơn:
```
/code-review ultra       ← deep multi-agent review trên cloud
/code-review --fix       ← áp dụng fixes tự động sau review
/code-review --comment   ← post findings thành inline PR comments
```

---

## Slash Commands (Skills) Của Dự Án

Đây là "agents" được đóng gói sẵn — gọi bằng `/skill-name`:

| Skill | Gọi | Dùng khi |
|-------|-----|----------|
| `/api-design` | `/api-design <mô tả endpoint>` | Cần thiết kế gRPC endpoint mới (proto + Java) |
| `/db-migration` | `/db-migration <mô tả thay đổi>` | Cần viết Flyway SQL migration |
| `/debug` | `/debug <mô tả lỗi>` | Có bug, startup failure, hoặc gRPC error |
| `/prep-commit` | `/prep-commit` | Stage và commit sau khi code xong |
| `/code-review` | `/code-review` | Review diff hiện tại |
| `/deploy` | `/deploy` | Build image và deploy |

**Lưu ý:** Skills chạy trong conversation chính, không phải agent riêng. Chúng là workflow có hướng dẫn, không phải instance Claude độc lập.

---

## Những Lỗi Hay Gặp

### Lỗi 1 — Prompt quá ngắn

```
❌ "Tìm bug auth"
✅ "Tìm bug trong LoginUseCase.java: sau khi login thành công,
   refreshToken không được lưu vào Redis. Kiểm tra flow từ
   execute() → redisTokenStore.saveRefreshToken(). File:
   src/main/java/.../application/auth/LoginUseCase.java"
```

**Hệ quả:** Agent không có context → tìm bừa → ra kết quả chung chung vô dụng.

### Lỗi 2 — Dùng agent cho task đơn giản

```
❌ Spawn agent để đọc 1 file đã biết path
✅ Dùng Read tool trực tiếp: Read(src/.../LoginUseCase.java)
```

**Hệ quả:** Spawn agent mất 5-10 giây overhead, tốn tokens, kết quả không khác gì đọc thẳng.

### Lỗi 3 — Spawn quá nhiều agents

```
❌ Spawn 5-6 agents cùng lúc
✅ Tối đa 3 agents song song
```

**Hệ quả:** Kết quả về nhiều quá, khó tổng hợp, dễ bỏ sót thông tin quan trọng.

### Lỗi 4 — Để agent tự quyết định thay vì báo cáo

```
❌ "Hãy tìm và fix tất cả các bug bảo mật"
✅ "Tìm các vấn đề bảo mật tiềm ẩn trong infrastructure/auth/,
   báo cáo: file, line, mô tả vấn đề, mức độ nghiêm trọng. Không sửa."
```

**Hệ quả:** Agent tự sửa code mà không có sự kiểm soát của bạn — nguy hiểm.

---

## Tóm Tắt Nhanh

```
Task đơn giản, biết file → Dùng tools trực tiếp (Read, Bash, Edit)
Tìm code chưa biết ở đâu → Explore agent
Thiết kế approach mới → Plan agent
Review code độc lập → code-reviewer agent hoặc /code-review
Viết test → qa-tester agent
Research docs/lib → researcher agent
Workflow lặp lại → /skill-name
```

**Quy tắc vàng:** Prompt cho agent phải đủ để một người mới vào team, chưa biết gì về dự án này, đọc và hiểu ngay mình cần làm gì.

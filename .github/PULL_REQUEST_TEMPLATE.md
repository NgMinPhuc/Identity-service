## Summary
<!-- Mô tả ngắn: feature/fix này làm gì và TẠI SAO cần thiết -->

## Type
- [ ] `feat` — feature mới
- [ ] `fix` — bug fix
- [ ] `refactor` — restructure không đổi behavior
- [ ] `test` — thêm/sửa test
- [ ] `migration` — Flyway migration
- [ ] `docs` — tài liệu
- [ ] `chore` — build, config, dependency

## Scope
<!-- Chọn 1: -->
`auth` | `user` | `rbac` | `token` | `grpc` | `redis` | `infra` | `config`

## gRPC methods affected
<!-- Liệt kê RPC methods bị thay đổi, nếu có. Ví dụ: AuthService.Login, UserService.GetProfile -->
N/A

## Test plan
<!-- Cách verify PR này hoạt động đúng -->
- [ ] Unit tests: `./scripts/mvn.sh test`
- [ ] Manual test với grpcurl / gRPC client

## Checklist
- [ ] `./scripts/mvn.sh spotless` passed (format)
- [ ] `./scripts/mvn.sh test` passed (tất cả tests xanh)
- [ ] Không có `.env`, `*.pem`, `*.key`, secrets trong diff
- [ ] Nếu có proto changes: `buf breaking --against ".git#branch=main"` không có breaking changes
- [ ] Nếu có Flyway migration: file mới, không edit migration đã apply
- [ ] Không có `@Autowired` field injection (dùng constructor injection)
- [ ] Không có hard delete — soft delete qua `deletedAt`
- [ ] Không có `System.out.println` — dùng `@Slf4j`
- [ ] Entities không được return trực tiếp từ service/gRPC (phải qua DTO)

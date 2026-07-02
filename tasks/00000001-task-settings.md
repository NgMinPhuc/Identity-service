Bạn là một chuyên gia về Context Engineering cho Claude Code. Hãy đóng vai trò là một "Rule Architect" giúp tôi viết nội dung cho 5 file quy chuẩn (Rules) nằm trong thư mục `.claude/rules/`.

---
💡 NGỮ CẢNH DỰ ÁN & TECH STACK:
- Backend: Spring Boot (Java).
- API Layer: gRPC cho TẤT CẢ các tính năng/features. Chỉ dùng duy nhất REST API cho endpoint `/health` check.
- Database: PostgreSQL (self-hosted via Docker).
- Cache: Redis.
---

Mục tiêu tối thượng: Nội dung của mỗi file phải cực kỳ cô đọng, sắc bén, bám sát các công nghệ trên và chỉ giữ lại các "rào chắn" bất biến (Guards/Red-lines) để tránh gây lãng phí token (Token Bloat). Không viết giải thích dài dòng hay hướng dẫn quy trình (workflow).

Hãy tạo nội dung theo định dạng Markdown gọn gàng cho 5 file sau:

### 1. File: `.claude/rules/coding-style.md`
- Nhiệm vụ: Ép các quy chuẩn viết code Spring Boot & gRPC mà Linter không tự sửa được.
- Định hướng: Nhấn mạnh việc sửa file `.proto` làm Source of Truth trước khi gen code Java, cấm tạo REST controller bừa bãi (chỉ giữ `/health`), ép quy tắc map từ Entity sang Protobuf response object, ưu tiên Java record cho DTO nội bộ.

### 2. File: `.claude/rules/database.md`
- Nhiệm vụ: Đặt ra ranh giới đỏ an toàn khi tương tác với PostgreSQL và Redis.
- Định hướng: Cấm tự ý sửa Schema trực tiếp không qua Migration. Quy định về việc tối ưu connection pool cho self-hosted PostgreSQL. Ép dùng Cache-Aside pattern chuẩn với Redis (luôn check Redis -> hụt mới vào Postgres -> ghi ngược lại kèm TTL). Yêu cầu check composite index khi viết Spring Data JPA query từ 2 trường trở lên.

### 3. File: `.claude/rules/error-handling.md`
- Nhiệm vụ: Kiểm soát triệt để cách xử lý lỗi đặc thù của gRPC hệ thống.
- Định hướng: Cấm nuốt lỗi (`empty catch`). Cấm ném raw Runtime Exception ra ngoài gRPC service. Bắt buộc intercept và map lỗi sang đúng mã trạng thái gRPC (`StatusRuntimeException` như `NOT_FOUND`, `INVALID_ARGUMENT`, `INTERNAL`). Ưu tiên xử lý lỗi tập trung qua Interceptor hoặc gRPC Advice.

### 4. File: `.claude/rules/observability.md`
- Nhiệm vụ: Giám sát hệ thống qua Logging (SLF4J/Logback) và Metrics.
- Định hướng: Bắt buộc dùng MDC để đẩy `TraceID`/`CorrelationID` xuyên suốt luồng gRPC. Cấm dùng `System.out` hay `e.printStackTrace()`, phải dùng `@Slf4j` xuất log JSON. Cấm log thông tin nhạy cảm của user (Auth token, password). Giữ `/health` endpoint độc lập, chỉ check trạng thái kết nối DB/Redis qua Spring Actuator.

### 5. File: `.claude/rules/testing.md`
- Nhiệm vụ: Đảm bảo chất lượng kiểm thử trong hệ sinh thái Spring Boot + gRPC.
- Định hướng: Test gRPC service sử dụng In-Process Channel (không mở port thật). Khi viết Integration Test cho Repository, bắt buộc dùng Testcontainers hoặc H2 mode Postgres (TUYỆT ĐỐI không connect vào PostgreSQL production khi test). Sử dụng Embedded Redis hoặc Mockito để mock cache. Ép dùng AssertJ (`assertThat`) để viết assertion rõ ràng.

---

Yêu cầu output: 
- Trả về mã Markdown rõ ràng cho từng file riêng biệt.
- Mỗi file KHÔNG QUÁ 100 dòng (dạng danh sách gạch đầu dòng ngắn gọn, tác động mạnh, không giải thích dông dài).
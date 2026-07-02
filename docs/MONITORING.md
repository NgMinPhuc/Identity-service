# Monitoring & Logging — Identity Service

---

## Log Levels by Environment

| Environment | Root level | `com.nmin.*` level |
|-------------|-----------|-------------------|
| `dev` | INFO | DEBUG |
| `prod` | WARN | INFO |
| `test` | ERROR | WARN |

Configure in each `application-{env}.yml`:

```yaml
# application-dev.yml
logging:
  level:
    root: INFO
    com.nmin.Identity_service: DEBUG
    org.hibernate.SQL: DEBUG            # show SQL in dev only
```

---

## Distributed Tracing (MDC)

Every gRPC call must populate `MDC` with a `traceId` so log lines can be correlated across the stack.

### gRPC Server Interceptor

```java
@Component
public class TraceIdInterceptor implements ServerInterceptor {

    private static final Metadata.Key<String> TRACE_ID_KEY =
        Metadata.Key.of("x-trace-id", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <Q, R> ServerCall.Listener<Q> interceptCall(
            ServerCall<Q, R> call, Metadata headers, ServerCallHandler<Q, R> next) {

        String traceId = Optional.ofNullable(headers.get(TRACE_ID_KEY))
            .orElse(UUID.randomUUID().toString());

        MDC.put("traceId", traceId);
        try {
            return new ForwardingServerCallListener.SimpleForwardingServerCallListener<>(
                    next.startCall(call, headers)) {
                @Override
                public void onComplete() {
                    MDC.clear();
                    super.onComplete();
                }
                @Override
                public void onCancel() {
                    MDC.clear();
                    super.onCancel();
                }
            };
        } catch (Exception e) {
            MDC.clear();
            throw e;
        }
    }
}
```

Log lines automatically include `traceId` once MDC is set. To find all logs for a request:

```bash
grep "traceId=abc123" logs/identity-service.log
```

---

## Structured JSON Logging (Logback)

Production logs must be structured JSON. Configure `logback-spring.xml`:

```xml
<configuration>
  <springProfile name="prod">
    <appender name="JSON_STDOUT" class="ch.qos.logback.core.ConsoleAppender">
      <encoder class="net.logstash.logback.encoder.LogstashEncoder">
        <includeMdcKeyName>traceId</includeMdcKeyName>
        <includeMdcKeyName>userId</includeMdcKeyName>
      </encoder>
    </appender>
    <root level="WARN">
      <appender-ref ref="JSON_STDOUT"/>
    </root>
  </springProfile>

  <springProfile name="dev">
    <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
      <encoder>
        <pattern>%d{HH:mm:ss} [%X{traceId}] %-5level %logger{36} - %msg%n</pattern>
      </encoder>
    </appender>
    <root level="INFO">
      <appender-ref ref="STDOUT"/>
    </root>
  </springProfile>
</configuration>
```

**Banned from logs (any level, any environment):**
- Passwords (plain or hashed)
- JWT / access tokens / refresh tokens
- Redis keys containing `blacklist:` or `refresh_token:`
- Full stack traces containing PII

---

## Logging Aspect

```java
@Aspect
@Component
@Slf4j
public class LoggingAspect {

    @Around("execution(* com.nmin.Identity_service.application.usecase.*.*(..))")
    public Object logUseCaseExecution(ProceedingJoinPoint joinPoint) throws Throwable {
        String method = joinPoint.getSignature().toShortString();
        long start = System.currentTimeMillis();

        try {
            Object result = joinPoint.proceed();
            log.debug("{} completed in {} ms", method, System.currentTimeMillis() - start);
            return result;
        } catch (Exception e) {
            log.error("{} failed: {}", method, e.getMessage(), e);
            throw e;
        }
    }
}
```

> Scope the pointcut to `application.usecase.*` — not the gRPC or infrastructure layer — to avoid logging raw proto objects that may contain sensitive data.

---

## Health Endpoint

Spring Actuator exposes health on `GET http://localhost:8001/actuator/health`.

```yaml
# application.yml
management:
  endpoints:
    web:
      exposure:
        include: health,metrics,prometheus
      base-path: /actuator
  endpoint:
    health:
      show-details: always
  health:
    redis:
      enabled: true        # includes Redis in health check
    db:
      enabled: true        # includes PostgreSQL in health check
  metrics:
    tags:
      application: ${spring.application.name}
```

Expected healthy response:

```json
{
  "status": "UP",
  "components": {
    "db":    { "status": "UP", "details": { "database": "PostgreSQL" } },
    "redis": { "status": "UP" },
    "ping":  { "status": "UP" }
  }
}
```

The health endpoint must:
- Remain independent of gRPC — never call an internal gRPC method from a health check.
- Respond in < 1 second; if DB or Redis is down it returns `503 Service Unavailable`.

---

## Metrics (Prometheus / Actuator)

Metrics are auto-collected by Spring Boot Actuator + Micrometer. Expose at `/actuator/prometheus` for Prometheus scraping.

Key metrics to watch:

| Metric | What it signals |
|--------|----------------|
| `hikaricp.connections.active` | Connection pool pressure |
| `hikaricp.connections.timeout.total` | Pool exhaustion (should be 0) |
| `jvm.memory.used` | Heap pressure |
| `grpc.server.calls.total` | gRPC request count by method + status |
| `grpc.server.calls.duration` | gRPC latency percentiles |

---

## Session Security Scan (Automatic)

The `sercurity-scan.sh` stop hook automatically scans all changed files at the end of every Claude Code session and reports:

- `@Autowired` field injection (should be constructor injection)
- `System.out.println` / `e.printStackTrace()` (should be `@Slf4j`)
- Possible hardcoded secrets (password/token/api-key patterns with literal values)

No action needed — findings are printed to the terminal and must be fixed before the next commit.

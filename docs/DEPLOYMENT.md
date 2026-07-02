# Deployment & Configuration — Identity Service

## application.yml

> Use YAML (`application.yml` + `application-{dev,prod,test}.yml`), NOT `.properties` files.

```yaml
server:
  port: 8001                      # REST serves health-check / actuator only
  servlet:
    context-path: /

spring:
  application:
    name: identity-service

  # PostgreSQL
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:identity_service_db}
    username: ${DB_USER:postgres}
    password: ${DB_PASSWORD:postgres}
    driver-class-name: org.postgresql.Driver

  # JPA — schema is created by init-db.sql; app only validates
  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false
    properties:
      hibernate:
        dialect: org.hibernate.dialect.PostgreSQLDialect
        format_sql: true

  # Redis (Spring Boot 4 uses the spring.data.redis.* namespace)
  data:
    redis:
      host: ${REDIS_HOST:localhost}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:}
      timeout: 2000

  # SMTP (email verification)
  mail:
    host: ${SMTP_HOST}
    port: ${SMTP_PORT}
    username: ${SMTP_USERNAME}
    password: ${SMTP_PASSWORD}
    properties:
      mail:
        smtp:
          auth: true
          starttls:
            enable: true

  # gRPC — official Spring gRPC starter (spring-boot-starter-grpc-server from Boot 4)
  grpc:
    server:
      port: 8101

jwt:
  secret: ${JWT_SECRET}
  access-token-expiry: 3600
  refresh-token-expiry: 604800
  issuer: identity-service

logging:
  level:
    root: INFO
    com.nmin.Identity_service: DEBUG
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss} - %logger{36} - %msg%n"
```

---

## Environment Variables

```bash
# Database
export DB_HOST=localhost
export DB_PORT=5432
export DB_NAME=identity_service_db
export DB_USER=postgres
export DB_PASSWORD=your_secure_password

# Redis
export REDIS_HOST=localhost
export REDIS_PORT=6379
export REDIS_PASSWORD=

# JWT
export JWT_SECRET=$(openssl rand -base64 32)

# SMTP
export SMTP_HOST=smtp.gmail.com
export SMTP_PORT=587
export SMTP_USERNAME=your-email@gmail.com
export SMTP_PASSWORD=your-app-password
```

---

## Dockerfile

```dockerfile
# Build stage
FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /app
COPY . .
RUN mvn clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# jar name = artifactId-version from pom.xml: Identity-service-0.0.1-SNAPSHOT
COPY --from=builder /app/target/Identity-service-*.jar app.jar

HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:8001/health || exit 1

EXPOSE 8001 8101

ENTRYPOINT ["java", "-jar", "app.jar"]
```

---

## docker-compose.yml (local dev)

```yaml
version: '3.8'

services:
  identity-db:
    image: postgres:16-alpine
    container_name: identity_service_postgres
    environment:
      POSTGRES_DB: identity_service_db
      POSTGRES_USER: postgres
      POSTGRES_PASSWORD: postgres
    ports:
      - "5432:5432"
    volumes:
      - postgres_data:/var/lib/postgresql/data
      - ./infra/db-init:/docker-entrypoint-initdb.d
    networks:
      - mock-interview-network

  identity-redis:
    image: redis:7-alpine
    container_name: identity_service_redis
    ports:
      - "6379:6379"
    networks:
      - mock-interview-network

  identity-service:
    build:
      context: .
      dockerfile: Dockerfile
    container_name: identity-service
    environment:
      DB_HOST: identity-db
      DB_PORT: 5432
      DB_NAME: identity_service_db
      DB_USER: postgres
      DB_PASSWORD: postgres
      REDIS_HOST: identity-redis
      REDIS_PORT: 6379
      JWT_SECRET: ${JWT_SECRET}
      SPRING_PROFILES_ACTIVE: dev
    ports:
      - "8001:8001"
      - "8101:8101"
    depends_on:
      identity-db:
        condition: service_healthy
      identity-redis:
        condition: service_started
    networks:
      - mock-interview-network
    restart: unless-stopped

volumes:
  postgres_data:

networks:
  mock-interview-network:
    driver: bridge
```

> `infra/db-init/` contains `init-db.sql` — mounted into `/docker-entrypoint-initdb.d` so Postgres creates the schema on first start. See `docs/db/schema.md` for the full SQL content.

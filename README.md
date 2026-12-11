<div align="center">

# 🛡️ Identity Service

**Centralized Authentication, Authorization & User Identity Engine**

[![Java](https://img.shields.io/badge/Java-21%20LTS-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.0-6DB33F?style=for-the-badge&logo=spring-boot&logoColor=white)](https://spring.io/projects/spring-boot)
[![gRPC](https://img.shields.io/badge/gRPC-Protobuf-244c5a?style=for-the-badge&logo=grpc&logoColor=white)](https://grpc.io/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-316192?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED?style=for-the-badge&logo=docker&logoColor=white)](https://www.docker.com/)

<p align="center">
  <b>Hexagonal Architecture</b> • <b>Decentralized RBAC</b> • <b>JWT & Refresh Token Rotation</b> • <b>High Throughput</b>
</p>

---

</div>

## 📌 Overview

The **Identity Service** is the single source of truth for user accounts, credentials, authentication, and role-based access control (RBAC) on the Interview platform. 

It exclusively owns its PostgreSQL database (users, RBAC, refresh tokens). Upstream clients communicate through the API Gateway, which forwards requests via high-performance **gRPC on port `8101`**. An auxiliary HTTP port (`8001`) is reserved strictly for Spring Boot Actuator health checks and metrics scraping.

```mermaid
flowchart TD
    CLIENT["Client Apps (Web / Mobile)"]
    GW["API Gateway (Go)"]
    ID["Identity Service"]
    DB[("PostgreSQL 16<br>Persistent Data")]

    CLIENT --> GW
    GW -->|"gRPC :8101 (Internal)"| ID
    ID --> DB
    
    classDef app fill:#e1f5fe,stroke:#0277bd,stroke-width:2px,color:#000;
    classDef db fill:#e8f5e9,stroke:#2e7d32,stroke-width:2px,color:#000;
    
    CLIENT:::app
    GW:::app
    ID:::app
    DB:::db
```

---

## ✨ Key Capabilities

<table>
  <tr>
    <td width="50%">
      <h3>🔐 Authentication</h3>
      <ul>
        <li><b>User Registration:</b> Secure credential validation and BCrypt password hashing (strength 12).</li>
        <li><b>Dual-Token Issuance:</b> Issues 15-minute Access Tokens (JWT, RS256, <code>kid</code> in the header) and 7-day opaque Refresh Tokens stored as SHA-256 hashes in PostgreSQL.</li>
        <li><b>Refresh Token Rotation:</b> Single-use refresh tokens; reuse of a rotated token revokes its whole token family.</li>
        <li><b>Granular Revocation:</b> <code>token_ver</code> bumps (password change, role/status change) reject old access tokens and revoke all refresh tokens. Other services verify access tokens locally with the public <code>GetJwks</code> key set.</li>
      </ul>
    </td>
    <td width="50%">
      <h3>🛡️ Authorization (RBAC)</h3>
      <ul>
        <li><b>Decentralized Model:</b> Roles and granular permissions embedded directly into JWT payload claims.</li>
        <li><b>Zero Chatty Calls:</b> Downstream microservices authorize requests locally from gRPC metadata.</li>
        <li><b>Role Management:</b> Built-in system roles (<code>ADMIN</code>, <code>USER</code>) and dynamic permission mapping.</li>
        <li><b>Administrative Control:</b> Status updates (<code>ACTIVE</code>, <code>INACTIVE</code>, <code>BANNED</code>) and user management.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <h3>⚡ Performance & Reliability</h3>
      <ul>
        <li><b>gRPC Protocol:</b> Binary serialization over HTTP/2 for ultra-low latency.</li>
        <li><b>Loose Entity Coupling:</b> Profile and auth domains decoupled to avoid N+1 query traps.</li>
        <li><b>Optimistic Locking:</b> Version-based concurrent write collision protection.</li>
        <li><b>Brute-Force Shield:</b> In-memory per-IP and per-email rate limiting (bucket4j, bounded cache; single instance).</li>
      </ul>
    </td>
    <td width="50%">
      <h3>🏗️ Clean Architecture</h3>
      <ul>
        <li><b>Ports & Adapters:</b> Clear separation between driving adapters, application use cases, and driven adapters.</li>
        <li><b>Pure Domain:</b> Business domain models isolated from frameworks and databases.</li>
        <li><b>Database Migration:</b> Fully automated Flyway version control.</li>
        <li><b>Automated Tooling:</b> Managed builds and formatting with Spotless.</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🌐 Network Ports & Exposure

| Port | Protocol | Purpose | Access Level |
|:---:|:---:|---|---|
| **`8101`** | **gRPC** | Core business logic (`identity.IdentityService`: auth, users, admin, JWKS, service tokens) | Internal (API Gateway & Microservices) |
| **`8001`** | **HTTP REST** | Spring Boot Actuator (`/actuator/health`, `/actuator/prometheus`) | Internal / Orchestration Monitoring |

---

## 🚀 Quick Start

### 1. Prerequisites
* **Java JDK:** 21 LTS
* **Docker Desktop:** For local database and cache services

### 2. Configure Environment
Set the required environment variables (or save to `.env.local`):

```bash
export DB_HOST=localhost
export DB_PORT=5432
export DB_NAME=identity_service_db
export DB_USERNAME=postgres
export DB_PASSWORD=postgres

# RS256 signing key (PKCS#8 PEM). Leave unset in dev/test for an ephemeral key; required in prod.
export JWT_PRIVATE_KEY_PATH=/path/to/jwt-private-key.pem
export JWT_KEY_ID=identity-2026-11
export SPRING_PROFILES_ACTIVE=dev
```

### 3. Spin Up Infrastructure & Run with Docker
Launch PostgreSQL only (for local `./scripts/mvn.sh run`):

```bash
docker compose up -d
```

Or generate an RS256 key and run the containerized service with Docker Compose (`app` profile):

```bash
./scripts/gen-jwt-key.sh
docker compose --profile app up -d --build
curl http://localhost:8001/actuator/health
```

### Create the first admin
Production only runs the Flyway migrations, so no admin exists yet. Set these before the first start:

```bash
printf '%s' 'a-strong-password' | ./scripts/hash-secret.sh   # prints a BCrypt hash (cost 12)
```

```env
ADMIN_BOOTSTRAP_EMAIL=admin@example.com
ADMIN_BOOTSTRAP_PASSWORD_HASH='<hash printed above>'   # single quotes: compose would otherwise interpolate `$`
ADMIN_BOOTSTRAP_DISPLAY_NAME=Admin
```

On start the service creates that admin if the email is unused, and logs INFO and does nothing on later restarts.
If the email already belongs to a non-admin account it logs a WARN and does not promote it. Setting only one of the
two variables, or a value that is not a BCrypt hash, stops the start. The same script hashes `SERVICE_CLIENT_*_SECRET_HASH`.
`hash-secret.sh` uses `htpasswd` (local or via Docker) or Python `bcrypt`.

### 4. Build and Run
Use the project's standard wrapper script:

```bash
# Compile and start the service
./scripts/mvn.sh run

# Verify health status
curl http://localhost:8001/actuator/health
```

---

## 🛠️ Development & Testing Commands

> ⚠️ **Note:** Always execute build and test actions using `./scripts/mvn.sh` (never invoke `mvn` or `./mvnw` directly):

```bash
./scripts/mvn.sh compile     # Compile Java source files
./scripts/mvn.sh test        # Run unit and integration test suite
./scripts/mvn.sh proto       # Regenerate gRPC stubs from the shared proto snapshot
./scripts/sync-proto.sh vX.Y.Z  # Re-sync src/main/proto/shared from an Interview-proto release tag
./scripts/mvn.sh spotless    # Automatically format Java code
./scripts/mvn.sh clean       # Delete target/ directory
```

---

## 📚 Documentation Index

Detailed engineering documentation is organized in the shared docs hub [`../docs/identity-service/`](../docs/identity-service/) (single source of truth):

<table>
  <thead>
    <tr>
      <th>Document</th>
      <th>Description</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td>📖 <a href="../docs/identity-service/architecture/ARCHITECTURE.md"><b>Architecture Guide</b></a></td>
      <td>Hexagonal Architecture structure, dependency rules, decentralized RBAC, and token lifecycle.</td>
    </tr>
    <tr>
      <td>🔌 <a href="../docs/identity-service/architecture/API.md"><b>API & Contracts</b></a></td>
      <td>The single gRPC contract <code>identity.IdentityService</code> (from <code>Interview-proto</code>, pinned by tag), error status codes, and <code>grpcurl</code> examples.</td>
    </tr>
    <tr>
      <td>💾 <a href="../docs/identity-service/architecture/DATABASE.md"><b>Database & Cache</b></a></td>
      <td>PostgreSQL 16 schema (native UUIDs), Flyway migrations, loose entity coupling, and the refresh_tokens table.</td>
    </tr>
    <tr>
      <td>💻 <a href="../docs/identity-service/development/DEVELOPMENT.md"><b>Development Guide</b></a></td>
      <td>Local developer setup, testing strategies (H2 in-memory), Spotless formatting, and troubleshooting.</td>
    </tr>
    <tr>
      <td>📊 <a href="../docs/identity-service/diagram/"><b>System Diagrams (Mermaid)</b></a></td>
      <td>All endpoint flows, Transactional Outbox pattern, JWT rotation, and Clean Architecture diagrams.</td>
    </tr>
  </tbody>
</table>

---

<div align="center">
  <sub>Built for the Interview Microservices Platform • Managed with Clean Architecture Discipline</sub>
</div>
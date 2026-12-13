# AutoStay Backend

REST API for a multi-branch short-stay hotel management system, covering room availability, stays, pricing, reservations, payments, cash registers, orders, housekeeping, inventory, reporting, and auditing.

## Technology Stack

| Technology | Version |
|---|---|
| Java | 25 LTS |
| Spring Boot | 4.2.0 |
| Maven Wrapper | 3.9.16 |
| PostgreSQL | 18.7 |
| Flyway | 12.11.0, managed by Spring Boot |

Additional libraries: Spring Web MVC, Spring Security, Spring Data JPA, Hibernate, Bean Validation, Lombok, JUnit, and Testcontainers.

## Architecture

The backend is a **modular monolith with a simplified Clean-inspired layered architecture**, organized under `com.sevennstack.autostay`:

```text
├── identity/
├── rooms/
├── pricing/
├── stays/
├── billing/
├── reservations/
├── orders/
├── housekeeping/
├── inventory/
├── reporting/
├── audit/
└── shared/
```

Each module contains three layers:

| Layer | Responsibility |
|---|---|
| `domain` | Entities, business rules, DTOs, exceptions, and repository/service interfaces |
| `application` | Use cases and input/output models |
| `infrastructure` | REST controllers, persistence adapters, security, and configuration |

Dependencies point inward: `infrastructure → application → domain`. Infrastructure may also depend directly on domain. Use cases use Spring's `@Service` and `@Transactional`; domain stays framework-independent. The `shared` package contains common types, including the authenticated actor, and cross-cutting configuration.

## Requirements

- JDK 25
- PostgreSQL 18.7
- Docker for Testcontainers integration tests

The Maven Wrapper is included. On Windows, use `mvnw.cmd` instead of `./mvnw`.

## Configuration

Copy `.env.example` to `.env` and configure the database connection:

| Variable | Default / value |
|---|---|
| `POSTGRES_HOST` | `localhost` |
| `POSTGRES_PORT` | `5432` |
| `POSTGRES_DB` | `autostay` |
| `POSTGRES_USER` | `autostay` |
| `POSTGRES_PASSWORD` | Database password |

The `local` profile loads `.env`, which is excluded from version control.

## Running the Application

From the repository root:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

The application runs on `http://localhost:8080`.

## Authentication

The API uses persistent bearer tokens with inactivity expiration and account locking.

Demo credentials: **`admin` / `admin1234`**, assigned to **Sucursal Central**. Flyway creates this account in V1.

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/auth/login` | Authenticate with username and password |
| GET | `/api/auth/me` | Get the authenticated user |
| POST | `/api/auth/activity` | Register user activity and renew expiration |
| POST | `/api/auth/logout` | Revoke the current token |

Protected requests require `Authorization: Bearer <token>`.

## Build and Tests

```bash
# Compile
./mvnw compile

# Run tests
./mvnw test

# Build and verify
./mvnw verify
```

Integration tests use an isolated PostgreSQL 18.7 container through Testcontainers.

## Database Migrations

Flyway migrations belong in `src/main/resources/db/migration` and follow the naming convention `V<number>__<description>.sql`.

## Dependency Licenses

| Dependency | License |
|---|---|
| Spring libraries | Apache-2.0 |
| Flyway Community | Apache-2.0 |
| PostgreSQL JDBC driver | BSD-2-Clause |
| Lombok | MIT |
| Testcontainers | MIT |

PostgreSQL uses the PostgreSQL License.

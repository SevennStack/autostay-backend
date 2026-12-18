# Backend Architecture and Conventions

## Architecture

The backend is a **modular monolith with a simplified Clean-inspired layered architecture**. Each business module contains `domain`, `application`, and `infrastructure` packages.

```text
HTTP controller -> use case -> domain repository/service interface
                     |                    ^                  ^
                     | invokes             | implements       | implements
                     v                    |                  |
            application business service   |   infrastructure adapter/service
```

Domain stays framework-independent. Domain service interfaces contain contracts only. Application may use Spring's `@Service` and `@Transactional` for dependency injection and transaction boundaries. This is a pragmatic adaptation of Clean Architecture, not a fully framework-independent application layer.

## Module Structure

The reference structure is:

```text
identity/
├── domain/
│   ├── entity/         User, TokenCredential
│   ├── dto/            AuthenticationPolicy
│   ├── repository/     UserRepository, TokenCredentialRepository
│   ├── service/        PasswordHashService, TokenService interfaces
│   └── exception/      AuthenticationFailedException
├── application/
│   ├── model/          LoginResult
│   └── usecase/        AuthenticationUseCase
└── infrastructure/
    ├── db/             DbUserRepository, DbTokenCredentialRepository
    ├── config/         Bean configuration
    ├── http/
    │   ├── controller/ AuthenticationController
    │   └── dto/        LoginRequest, LoginResponse, UserResponse, ActivityResponse
    ├── security/       Security configuration and bearer-token filter
    └── service/        BcryptHashService, SecureTokenService

shared/
├── domain/
│   ├── dto/            AuthenticatedUser
│   └── enums/          Role
└── infrastructure/
    └── http/
        ├── GlobalExceptionHandler
        └── dto/        ApiError
```

Other modules follow the same convention, creating only the packages they need. Module-specific enums belong in `domain/enums`. HTTP DTOs belong in `infrastructure/http/dto`, one public type per file, rather than inside controllers or exception handlers. JPA mappings, if used, belong under `infrastructure/db/entity`.

There are no `port/in`, `port/out`, or transaction decorator packages. Use cases are concrete classes injected directly into controllers and security adapters.

## Layer Responsibilities

### Domain

Contains business entities and their invariants, enums, framework-free DTOs, exceptions, repository interfaces, and service interfaces.

- Entities may enforce invariants and state transitions; they are not just data containers.
- Use regular classes for entities and services. Lombok may generate constructors, getters, and safe string representations. Reserve records for DTOs and input/output models.
- Do not generate unrestricted setters for state governed by business rules. Exclude password and token hashes from generated `toString` output.
- Repository interfaces describe storage operations without SQL, Spring Data, or HTTP types.
- Service interfaces declare the operations and input/output types required by application services or use cases; they contain no implementation logic.
- Do not implement calculation or validation services in `domain`; business behavior that belongs in a service is implemented in `application`.
- Domain must not depend on application, infrastructure, Spring, JPA, or HTTP.
- Configurable rates, percentages, and durations are supplied as data.

### Application

Contains use cases, their input/output models, and implementations of business-logic services.

- Coordinates repository calls, business rules, and other module operations.
- Implements pure business services, such as calculations and validations, behind contracts declared in `domain/service`.
- Use cases depend on domain service interfaces rather than concrete business-service implementations.
- Uses constructor injection and may be annotated with `@Service`.
- Defines complete transactional operations with `@Transactional`.
- Validates contextual permissions, such as the authenticated actor's branch scope.
- Does not contain SQL, JPA entities, controllers, or HTTP response codes.
- Avoids duplicating domain rules.

### Infrastructure

Contains implementations tied to Spring, PostgreSQL, HTTP, and other technologies, including implementations of domain service contracts that require external systems or technologies.

- `db`: repository implementations and persistence mappings.
- `config`: configuration and bean wiring.
- `http`: controllers, HTTP DTOs, mapping, and error handling.
- `security`: filter chain and authentication integration.
- `service`: concrete hashing, token, export, or other technical implementations.

Controllers validate request structure, call use cases, and translate results to HTTP responses. They do not calculate charges or access repositories directly. Schedulers also call use cases rather than duplicating workflows.

## Services and Repositories

| Component | Example | Location |
|---|---|---|
| Business service contract | `StayPriceCalculator` | Owning module's `domain/service` |
| Business calculation implementation | `StayPriceCalculator` implementation | Owning module's `application/service` |
| Technical service contract | `PasswordHashService` | `domain/service` |
| Use case | `AuthenticationUseCase` | `application/usecase` |
| Technical implementation | `BcryptHashService` | `infrastructure/service` |
| Repository contract | `UserRepository` | `domain/repository` |
| Repository implementation | `DbUserRepository` | `infrastructure/db` |

A service's responsibility determines where its contract and implementation belong: business-logic implementations go in `application`, while implementations that depend on external technologies go in `infrastructure`. Declare service contracts in `domain/service`; this does not require interfaces for use cases or ordinary classes that are not services.

## Module Ownership

| Module | Responsibility | Reference owner |
|---|---|---|
| `identity` | Users, credentials, account state, authentication | Backend A |
| `rooms` | Branches, room types, catalog, availability | Backend A |
| `pricing` | Rate configuration, overtime, surcharges, discounts | Backend A: catalog; Backend B: engine |
| `stays` | Check-in, check-out, commercial conditions | Backend A with Backend B |
| `billing` | Payments, cash registers, reconciliation, receipts | Backend B |
| `reservations` | Reservations, arrivals, cancellations, deposits | Project lead |
| `orders` | Products, orders, consumption, delivery | Documentation owner |
| `housekeeping` | Cleaning tasks, completion, fault reports | QA and security |
| `inventory` | Stock, entries, deductions, alerts | Data and reporting |
| `reporting` | Database-backed metrics and exports | Data and reporting |
| `audit` | Audit recording and authorized queries | QA and security with Backend A |

Each task has an owner and a different reviewer. The frontend owns dashboard presentation; backend query placement must be agreed with rooms and reporting as the dashboard is implemented.

## User Entity and Shared Types

`identity/domain/entity/User` represents an account with credentials, status, and login-failure state. Identity owns this entity and its repository.

`shared/domain/dto/AuthenticatedUser` represents the trusted actor available to other modules: user ID, username, role, and branch ID. It never contains password hashes or lock-management fields. `Role` is shared because authorization rules across modules use the same role codes.

Other modules use the authenticated actor or an identity use case instead of reading the full account entity or querying user tables directly. Shared code must not depend on business modules and is not a catch-all folder for unrelated services.

## Transactions and Module Boundaries

- Put `@Transactional` on the public use case that coordinates an atomic operation.
- Invoke the use case through its injected Spring bean so the transaction proxy runs.
- Keep dependent operations in the same transaction and transaction manager when they must roll back together.
- Do not use independent transactions for writes that must succeed or fail together.
- Use `noRollbackFor` only for explicitly understood cases. Login uses it for expected authentication failures so counters and locks are committed; unexpected persistence failures still roll back.
- Keep transaction boundaries short. Do not hold database locks during slow external calls.
- Use application use cases and DTOs to communicate across modules; do not import another module's repository implementation or database entities.
- Avoid circular module dependencies and internal HTTP calls.
- Reporting may use read-only SQL across tables through its own repository implementations; this does not permit cross-module writes.
- The operational room board may likewise use a read-only projection over the existing dashboard view, reservations and cleaning assignments. Its bounded page lookup and database-side branch fingerprint contain no guest identifiers and never modify another module's records. The REST/SSE contract and transaction strategy are described in [Real-Time Room Board](realtime-room-board.md).
- Housekeeping uses the identity module's public staff use case for eligibility/assignment. Read-only staff-name/workload and room-readiness projections may join their necessary tables without exposing account/guest internals or writing foreign tables. The existing administrator repair route is orchestrated by housekeeping's maintenance controller so stays/housekeeping/rooms application dependencies stay acyclic. See [Cleaning and Maintenance](housekeeping.md).

For room assignment, the proposed strategy remains `READ COMMITTED`, a row lock, and supporting database constraints. Cash-register closing and inventory updates also require explicit concurrency handling. Architecture alone does not prevent conflicting writes.

## Naming, Data, and Security

- Use English identifiers, package names, comments, and technical documentation.
- Name injected fields and constructor parameters in lower camel case after their type and responsibility: `UserRepository userRepository`, `TokenCredentialRepository tokenCredentialRepository`, `PasswordHashService passwordHashService`, `TokenService tokenService`, and `AuthenticationPolicy authenticationPolicy`. Preserve role suffixes such as `Repository`, `Service`, and `UseCase`; avoid vague or plural dependency names such as `users`, `credentials`, `passwords`, or `tokens`. Use the same name for a field and its constructor parameter. Simple types with a clear role may use their natural name, such as `Clock clock`.
- Use English database identifiers: `branch`, `role`, `user_account`, and `token_credential`, with snake_case column names. V3 renames the original identity schema without deleting data.
- Keep domain entities separate from persistence entities and HTTP DTOs. Never expose password hashes or JPA entities through the API.
- Use `BigDecimal` and PostgreSQL `NUMERIC` for money, with documented rounding.
- Inject a clock for testable time rules and document the business time zone.
- Capture the commercial conditions required to preserve a stay's agreed pricing.
- Derive actor identity from authentication, not a user ID supplied by the client.
- Enforce roles and branch restrictions on the server; mask plates before returning responses.
- Keep secrets outside version control. The `local` profile explicitly loads the untracked `.env` file.
- See [Identity and Security](identity-security.md) for the bearer-token contract and database agreement.

## Migrations and Tests

### Collection endpoints

- Growing operational collections must be filtered, sorted and paginated in the database, not loaded completely for in-memory/frontend filtering.
- Use zero-based `page`, `size` default 20 (maximum 100), explicit sort allowlists and deterministic id tie-breaking. Reject invalid parameters with `400 invalid_request`.
- Return `content`, `page`, `size`, `totalElements`, `totalPages`, `first`, `last`; total counts use the same filters and authorization scope as content. Parameterize all SQL values.
- Small reference catalogs can remain arrays when their complete contents are required for selectors; document this explicitly.
- Rooms provides the JDBC reference implementation. Document query parameters and response shapes in Swagger so API consumers can integrate pagination and filters. Keep domain pagination types independent of Spring Data/JPA.

### Repository and error responsibilities

- Give each aggregate/catalog its own repository contract and JDBC implementation; do not put branch/type/rate CRUD into the room repository. Use cases can coordinate several repository contracts to check references. Joins and bounded batch lookups are valid when needed for a query.
- Growing list operations must accept a bounded search/page query and return `PageResult`; do not expose unbounded `findAll` methods. `findById` is a targeted lookup and does not need pagination. Small, explicitly documented reference catalogs may use a complete `findCatalog` operation.
- Use generic shared business-error categories (`InvalidRequestException`, `ResourceNotFoundException`, `ConflictException`, `ForbiddenException`) with a stable machine-readable resource-specific code. HTTP translation belongs in `GlobalExceptionHandler`, not in the domain. Do not add a module-specific exception merely to select an HTTP status.

### Schema and verification

- Put versioned Flyway scripts in `src/main/resources/db/migration`.
- Coordinate migration numbers and never rewrite an applied shared migration.
- Let Flyway own schema changes and use Hibernate validation for JPA mappings.
- Preserve records through explicit annulment where required.
- Test business-service calculations without starting Spring, and database/concurrency behavior against PostgreSQL 18.7 with Testcontainers.
- Maintain traceability to RN-01 through RN-08 and the assignment's manual acceptance scenarios.

## Review Checklist

1. Is the class in the correct module and layer?
2. Does domain remain framework-independent?
3. Is the rule implemented in one place?
4. Are repository implementations isolated in infrastructure?
5. Are permissions, transactions, and concurrency handled?
6. Are migrations, documentation, and meaningful tests included where needed?

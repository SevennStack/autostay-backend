# Identity and Security

## Current scope

The identity module supports username/password login, persistent bearer credentials, authentication of API requests, logout, explicit activity renewal, account locking, account administration and authenticated own-password changes.

Administrator account management is described in [Users API](users-api-frontend.md). The all-role `POST /api/auth/password` contract, lockout and session behavior are described in [Own Password Change](password-change.md). Business-specific role/branch authorization is enforced by the corresponding security rules and use cases; the administrator route boundary alone is not the entire permission matrix.

## Database agreement

The current tables use English identifiers:

- `branch`: `id`, `name`, `address`, `phone`.
- `role`: `id`, `name`.
- `user_account`: `id`, `full_name`, `username`, `password_hash`, `role_id`, `branch_id`, `active`, `failed_attempts`, `locked_until`, `created_at`.
- `token_credential`: persistent bearer credentials linked through `user_id`.

V1 and V2 retain their historical identifiers and checksums. V3 renames tables, columns, constraints, indexes, and identity sequences in place, preserving rows, identifiers, password hashes, and foreign keys. New and existing Flyway-managed databases end up with the same English schema. Demo display values remain unchanged. The adapters use parameterized Spring JDBC queries, including row locking, without exposing SQL to application or domain. JPA remains available for other persistence adapters.

Changes to review with the DBA:

| Proposal | Initial implementation |
|---|---|
| Standalone script with `BEGIN` / `COMMIT` | Flyway owns the migration transaction |
| `DROP TABLE ... CASCADE` | Removed; migrations must preserve existing data |
| One administrator role | Five role names stored in Spanish: `Administrador`, `Gerente`, `Recepcionista`, `Camarera`, `Cocina` |
| Generated IDs in initial seed references | V1 creates fresh tables and inserts the administrator role and initial branch first, giving each ID 1 |
| BCrypt-prefix-only password check | Complete BCrypt-format check for supported `$2a$`, `$2b$`, and `$2y$` variants |
| Demo administrator and branch | Included in V1 with `INSERT ... VALUES`; demo password is hashed with `pgcrypto` |
| `sesion` | Represented by the existing `token_credential` table with explicit expiry and revocation |
| Implicit username collation | Explicit `C` collation and the existing ASCII-alphanumeric constraint |

The SQL password constraint checks representation, not whether the original password met a length requirement. The Java password-hashing adapter validates password length, uses a configured BCrypt work factor, and rejects input over BCrypt's 72-byte UTF-8 limit instead of truncating it. The demo migration uses `pgcrypto` to generate a compatible BCrypt hash.

Migrations:

1. `V1__create_branches_roles_and_users.sql`
2. `V2__create_token_credentials.sql`
3. `V3__rename_identity_schema_to_english.sql`
4. `V4__translate_role_names_to_spanish.sql`

V4 updates `role.name` in place, preserving role IDs and user assignments. Schema identifiers stay English; the role catalog values follow the Spanish assignment names.

Coordinate these versions with the DBA before merging. These migrations initialize a schema managed by Flyway; do not run the original standalone creation script first. If those tables already exist outside Flyway, agree on a separate adoption migration rather than dropping them or silently enabling baselining.

V1 includes the initial branch and administrator using direct `INSERT ... VALUES` statements. V23 adds the team's complete demonstration dataset, including three branches and 36 rooms.

## Token credentials

The previous project stored a JWT and checked its persisted credential. Here the same persistent-credential concept uses an opaque random token:

1. Generate 32 cryptographically random bytes and encode them as URL-safe Base64.
2. Return the token once in the login response.
3. Store only its SHA-256 digest in `token_credential`.
4. Validate the credential and current account state on protected requests.
5. Mark the credential revoked on logout; do not delete it.

The table contains `id`, `user_id`, `token_hash`, `issued_at`, `last_activity_at`, `expires_at`, and `revoked_at`. The unique hash index supports credential lookup; the user index supports account-based operations.

`user_id` references `user_account.id`. `issued_at` records creation, `last_activity_at` records explicit activity, and `revoked_at` records logout. `expires_at` explicitly stores the inactivity deadline. There is one credential/session store, not two parallel tables.

SHA-256 is appropriate for these high-entropy generated tokens. Passwords still use BCrypt; token hashing is not a replacement for password hashing.

This intentionally replaces the earlier session-cookie proposal. The API accepts tokens only through `Authorization: Bearer <token>`; it does not authenticate with cookies, HTTP Basic, or a servlet login session. CSRF protection is disabled for that header-only model. If cookies are introduced later, revisit that decision and enable the corresponding CSRF defenses. `STATELESS` refers to servlet sessions, not the absence of persisted credential state.

There is no JWT signing secret, refresh token, browser fingerprint, or user-agent storage. Each successful login creates an independent credential. Logging out revokes that credential only. Failed authentication uses a generic response without distinguishing unknown, disabled, locked, and wrong-password accounts.

The frontend should hold the token in memory and avoid logging it. Transport should use HTTPS outside a local development environment. CORS origins are configured explicitly.

## Inactivity and concurrency

Configuration in `application.properties` provides the required initial policy:

| Property | Default |
|---|---|
| `app.security.max-failed-attempts` | `5` |
| `app.security.lock-duration` | `10m` |
| `app.security.idle-timeout` | `30m` |
| `app.security.bcrypt-strength` | `12` |
| `app.security.allowed-origins` | Local frontend origins, overridable with `AUTOSTAY_ALLOWED_ORIGINS` |

Login locks the user row with `SELECT ... FOR UPDATE`. Concurrent failures therefore cannot overwrite each other's counter increments. The `AuthenticationUseCase.login` method uses `@Transactional(noRollbackFor = AuthenticationFailedException.class)` so expected authentication failures commit counter/lock changes; unexpected persistence failures roll the operation back, including counter resets and token creation. Other transactional authentication methods are also annotated directly on the use case; there is no separate transaction decorator.

At the fifth consecutive failure the account is locked. Attempts while locked do not extend the deadline. At the deadline, a correct login is allowed, and a wrong password begins a new failure sequence. A successful login clears the counter and lock. Existing credentials are rejected while an account is inactive or locked, and current roles are loaded for each authenticated request.

Ordinary requests do not extend credential expiration. The frontend calls `POST /api/auth/activity` only in response to real user interaction, throttling those calls as appropriate. Background dashboard polling must not invoke it. This distinction is necessary to measure user inactivity rather than network traffic. The server cannot independently prove that a browser event represents human interaction.

Activity renewal locks and revalidates the credential, including its expiry and revocation. Expired/revoked tokens cannot be renewed. Logout and renewal serialize on the credential row, so renewal cannot undo revocation.

## API

| Method | Path | Authentication | Result |
|---|---|---|---|
| POST | `/api/auth/login` | Username/password body | `200`, token only |
| GET | `/api/auth/me` | Bearer token | `200`, current user |
| POST | `/api/auth/activity` | Bearer token | `200`, renewed expiry |
| POST | `/api/auth/password` | Bearer token and current/new passwords | `204`, new hash and revocation of other sessions; current session retained |
| POST | `/api/auth/logout` | Bearer token | `204`, credential revoked |

Login body:

```json
{
  "username": "yourUsername",
  "password": "yourPassword"
}
```

Login response shape:

```json
{
  "token": "<opaque-token>"
}
```

Use `Authorization: Bearer <opaque-token>` for subsequent requests. Responses never include password hashes. Authentication responses disable caching.

To retrieve the current user, call `GET /api/auth/me`. The bearer filter authenticates each request and places `AuthenticatedUser` in Spring's `SecurityContext`. The controller receives it through `@AuthenticationPrincipal`; login does not return user details. This is the Spring security context, not a separate custom domain service.

The database's `role.name` and the HTTP response's `role` field use the Spanish names from the assignment for direct frontend display:

| Internal role code | Database name / API `role` value |
|---|---|
| `ADMINISTRATOR` | `Administrador` |
| `MANAGER` | `Gerente` |
| `RECEPTIONIST` | `Recepcionista` |
| `HOUSEKEEPER` | `Camarera` |
| `KITCHEN` | `Cocina` |

Java enum constants and Spring Security authorities use the internal English codes. The persistence adapter resolves Spanish database names through `Role.fromName`; HTTP responses use `Role.getName`. HTTP field names remain English.

Errors use a `code` field:

- `400 invalid_request`: invalid request structure.
- `401 invalid_credentials`: login rejected.
- `401 unauthorized`: missing, invalid, expired, revoked, or currently unusable credential.
- `403 forbidden`: authenticated user lacks the required role.

Paths under `/api/admin/**` require `ADMINISTRATOR`. The implemented business endpoints additionally enforce their role/branch and resource ownership policies. Own-password changes use the authenticated credential for every role, not an administrator route or a client-selected account ID.

## Demo Administrator

V1 inserts the DBA's fictional demo data:

| Field | Value |
|---|---|
| Username | `admin` |
| Demo password | `admin1234` |
| Full name | `Administrador` |
| Role name | `Administrador` |
| Branch | `Sucursal Central` |
| Address | `Zona 1, Quetzaltenango` |
| Phone | `77000000` |

Flyway applies this migration once on startup. V1 creates the tables and their identity sequences, then inserts the roles, branch, and administrator in a defined order. The administrator references role ID 1 and branch ID 1. No conflict clauses, lookup queries, or bootstrap environment variables are needed. These are public fictional demo credentials, not database connection credentials.

## Verification

Run `./mvnw test` with JDK 25 and Docker available. Tests use a disposable PostgreSQL 18.7 database rather than the development database.

Security coverage includes concurrent failed logins, lock deadlines, failure reset, rollback on token persistence errors, case-sensitive usernames, BCrypt compatibility and limits, digest-only credential storage, expiry, explicit renewal, background reads, revocation, disabled accounts, current-role authorization, CORS, and request validation. Business-rule tests for the remaining modules are still required.

# Own Password Change — Frontend Contract

Implements the original statement's password-change option for every role and the frontend proposal in `autostay-frontend/docs/contrato-api-contrasena.md`.

```http
POST /api/auth/password
Authorization: Bearer <current-token>
Content-Type: application/json
```

```json
{
  "currentPassword": "<current-password>",
  "newPassword": "<new-password>"
}
```

Success is **204 with no response body**, with `Cache-Control: no-store`. There is no user ID, role or branch selector: the backend resolves the account from the presented token. Administrator, manager, receptionist, housekeeper and kitchen accounts all use this same endpoint.

## Validation and session behavior

- Both properties are required and write-only in OpenAPI. Password values are never trimmed, returned or logged by this operation.
- The new password must be nonblank, have at least 8 characters and fit BCrypt's **72 UTF-8 byte** limit, matching account administration. Non-ASCII characters can consume multiple bytes.
- The current password is verified against the account's existing hash; the new password must not match that hash. The replacement is hashed with a fresh BCrypt salt and the configured work factor.
- Other persisted sessions are revoked in the same transaction as the password update. The current session remains valid and keeps its **existing expiry/activity timestamps**. The operation does not silently extend its inactivity deadline.
- Wrong current passwords count toward the same configured failure counter/lock as login: initially five failures and ten minutes locked. The rejected attempt's counter must commit despite the 400 response. While locked, the account's credentials are rejected by normal authentication.
- Structurally invalid/new-password-policy failures are rejected before attempting the current-password check and do not increment the counter. A successful password change clears failed attempts and the lock through the existing account behavior.
- The account row is locked first and its credential re-read after that lock, so a concurrent admin reset, own-password change, revocation or account-state change cannot be bypassed using a filter's earlier authentication result. Concurrent changes from two sessions serialize; the session revoked by the winner is rejected.
- Unexpected persistence failures roll back both the new hash and session revocations. The old password and sessions are retained after such a rollback.

## Errors

Errors use the existing `{"code":"..."}` format.

| HTTP | Code | Meaning |
|---|---|---|
| 400 | `invalid_current_password` | Current password does not match; counts as a failed credential attempt |
| 400 | `password_too_short` | New password has fewer than 8 characters |
| 400 | `password_unchanged` | New password matches the existing password |
| 400 | `invalid_request` | Missing/null properties, blank new password, malformed JSON or over-72-byte new password |
| 401 | Existing authentication error | Missing/invalid/expired/revoked token, disabled or locked account, or authentication state changed while the operation waited |

The fifth wrong-current-password attempt still returns `400 invalid_current_password`; subsequent requests are unauthorized until the configured lock expires. The frontend should handle any 401 through its existing reauthentication flow.

## Frontend and Postman handoff

`src/api/auth.js` already uses the correct route and request shape. The frontend owner can enable `PASSWORD_CONNECTED` once this backend branch is integrated; the global mocks setting must also be disabled for real calls. A successful change does not require replacing the current bearer token. Future logins must use the new password.

The Postman collection includes a manual own-password request. Populate the new-password variable only in local values; update the local login password after success. No actual password or token is added to repository documentation.

## Verification

Twelve local PostgreSQL integration checks passed for all roles, hash replacement and salt, current-session retention, other-session revocation, unchanged expiry, policy/error codes, persistent lockout/recovery, UTF-8 limits, non-trimming, concurrency, account isolation, rollback and OpenAPI. Test sources remain local and outside commits.

```bash
./mvnw -q -Dtest=PasswordChangeIntegrationTests,AuthenticationIntegrationTests,UserManagementIntegrationTests,RoomBoardIntegrationTests,RoomBoardTransportTests test
```

This selected regression run passed 92 checks. Password tests isolate the unrelated no-show scheduler from destructive test-database resets when using an advanced injected clock; production reservation behavior is not changed.

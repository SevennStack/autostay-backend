# Postman Guide

## 1. Start the Application

Make sure PostgreSQL is running and `.env` contains its connection settings. Start `AutoStayApplication` in IntelliJ with the `local` profile, or run:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Flyway applies the migrations on initialization, including the demo account: username `admin`, password `admin1234`, role `Administrador`, assigned to `Sucursal Central`. V4 stores role names in Spanish.

## 2. Import the Collection

Import [AutoStay.postman_collection.json](postman/AutoStay.postman_collection.json) into Postman.

Open the collection's **Variables** tab and set local values:

| Variable | Value |
|---|---|
| `baseUrl` | `http://localhost:8080` |
| `username` | `admin` |
| `password` | `admin1234` |
| `accessToken` | Leave empty; successful login fills it |

The collection includes the fictional demo credentials. Keep any other credentials and issued tokens in local variable values. The login request uses **No Auth**; protected requests inherit the collection's Bearer authentication.

## 3. Login

Send **01 - Login**:

```http
POST {{baseUrl}}/api/auth/login
Content-Type: application/json
```

```json
{
  "username": "{{username}}",
  "password": "{{password}}"
}
```

Expected: **200 OK**, with only `{"token":"<opaque-token>"}`. The post-response script saves `token` in the collection's `accessToken` variable. User details are obtained separately through `/api/auth/me`.

For manually created requests, select **Authorization → Bearer Token** and enter `{{accessToken}}`. Do not include the word `Bearer` in that field; Postman adds it.

## 4. Check the Authenticated User

Send **02 - Current User**:

```http
GET {{baseUrl}}/api/auth/me
Authorization: Bearer {{accessToken}}
```

Expected: **200 OK**, containing the user ID, username, role (`Administrador` for the demo account), and the ID of `Sucursal Central`. API role values are `Administrador`, `Gerente`, `Recepcionista`, `Camarera`, and `Cocina`.

## 5. Register Activity

Send **03 - Register Activity**:

```http
POST {{baseUrl}}/api/auth/activity
Authorization: Bearer {{accessToken}}
```

No body is needed. Expected: **200 OK** with a renewed `expiresAt`. Ordinary reads do not renew expiration.

## 6. Logout and Verify Revocation

Send **04 - Logout**. Expected: **204 No Content**.

Then send **05 - Reuse Revoked Token**. It repeats the current-user request with the same token and should return **401 Unauthorized**. Log in again to obtain a new token.

## Additional Checks

| Check | Expected result |
|---|---|
| Call `/api/auth/me` without Authorization | `401 unauthorized` |
| Log in with a wrong password | `401 invalid_credentials` |
| Submit an invalid username format or malformed JSON | `400 invalid_request` |
| Make five consecutive wrong-password attempts | Account locked for 10 minutes; correct password also returns `401` during the lock |
| Wait 30 minutes without calling `/api/auth/activity` | Token expires and protected requests return `401` |

The test collection contains only the normal login/activity/logout flow; it does not deliberately lock the account. Wrong-password attempts are counted, so avoid repeated accidental requests with an outdated password.

Administrator business endpoints are not implemented yet. `/api/admin/**` has a role boundary, but the test-only security probe used by automated tests does not exist in normal application runs.

## Troubleshooting

- **Connection refused:** confirm that the backend started on port 8080.
- **Login returns 401:** verify case-sensitive username, password, account state, and lock deadline. Migrations run once and do not reset account changes on application restart.
- **Protected request returns 401 after login:** check that the collection has the latest `accessToken`, and that no environment variable with the same name shadows it.
- **Database startup error:** check the `local` profile and PostgreSQL connection values.

# Swagger and OpenAPI Development Guide

## 1. Current Setup

AutoStay uses `springdoc-openapi-starter-webmvc-ui` **3.2.1** with Spring Boot **4.2.0**.

The library discovers REST controllers and HTTP DTOs and generates the OpenAPI description. Swagger UI reads that description and provides an interactive API client.

| Location | Responsibility |
|---|---|
| `pom.xml` | springdoc dependency and version |
| `shared/infrastructure/config/OpenApiConfiguration.java` | API information and the `bearerAuth` security scheme |
| `identity/infrastructure/security/SecurityConfiguration.java` | Real access control, including local documentation routes |
| `application.properties` | Documentation disabled by default |
| `application-local.properties` | Documentation enabled for the `local` profile |
| Each module's `infrastructure/http/controller` | Endpoint descriptions and documented responses |
| Each module's `infrastructure/http/dto` | HTTP request and response schemas |

Start the application with the `local` profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Available URLs:

| URL | Content |
|---|---|
| `http://localhost:8080/swagger-ui/index.html` | Interactive documentation |
| `http://localhost:8080/v3/api-docs` | OpenAPI JSON |
| `http://localhost:8080/v3/api-docs.yaml` | OpenAPI YAML |

`/v3/api-docs` is springdoc's default documentation path for OpenAPI 3. It is not version 3 of the AutoStay business API. The API information currently declares version `v1`.

## 2. Organize Endpoints by Module

Use **one Swagger UI with tags grouped by business capability**. Keep controllers and DTOs in their owning modules:

```text
rooms/
└── infrastructure/
    └── http/
        ├── controller/
        │   └── RoomController.java
        └── dto/
            ├── CreateRoomRequest.java
            └── RoomResponse.java
```

Assign a tag to each controller:

```java
@RestController
@RequestMapping("/api/rooms")
@Tag(name = "Rooms", description = "Room catalog and availability.")
public class RoomController {
    // Endpoints
}
```

Controllers with the same tag name appear in the same section of Swagger UI. Use consistent capitalization and English descriptions.

Suggested tags:

| Module | Tag |
|---|---|
| `identity` | `Authentication` for authentication endpoints; `Users` for future account management |
| `rooms` | `Rooms` |
| `pricing` | `Pricing` |
| `stays` | `Stays` |
| `billing` | `Billing` |
| `reservations` | `Reservations` |
| `orders` | `Orders` |
| `housekeeping` | `Housekeeping` |
| `inventory` | `Inventory` |
| `reporting` | `Reporting` |
| `audit` | `Audit` |

`shared` is a common-code package, not a business API section. Its shared error DTO can be referenced by all controllers.

There is no need to create a new OpenAPI configuration, dependency, or Swagger page for every module. The current `springdoc.paths-to-match=/api/**` setting includes new controllers under `/api` automatically.

Separate OpenAPI documents through `GroupedOpenApi` are an option if the API eventually needs independently published definitions. Tags are sufficient for the current project.

## 3. Steps for Adding an Endpoint

### Step 1: Implement the Operation

Create the use case, repository operations, and controller according to the backend conventions. Documentation describes the implemented behavior; it does not implement it.

Place HTTP controllers under:

```text
<module>/infrastructure/http/controller
```

Keep them under the root package `com.sevennstack.autostay` so Spring can discover them. Use the appropriate HTTP method and a path under `/api`.

### Step 2: Define HTTP DTOs

Place request and response DTOs in separate files under:

```text
<module>/infrastructure/http/dto
```

Records are appropriate for DTOs. Use `@Schema` to describe fields and provide fictional examples:

```java
import io.swagger.v3.oas.annotations.media.Schema;

public record RoomResponse(
        @Schema(description = "Room identifier", example = "12") int roomId,
        @Schema(description = "Room number within the branch", example = "A12") String number,
        @Schema(description = "Branch identifier", example = "1") int branchId) {
}
```

For request DTOs, use Bean Validation annotations for format and required fields, and `@Valid` on the controller's request body. For example, `@NotBlank` performs validation; a schema description alone does not.

Guidelines:

- Describe units, timestamp formats, identifiers, and optional fields when relevant.
- Use actual enums or accurate allowed values for fields with a fixed set of values.
- Document passwords as `format = "password"` and `WRITE_ONLY`, as in `LoginRequest`.
- Do not expose domain entities, JPA entities, password hashes, or internal account state as HTTP responses.
- Use distinctive schema names when different modules have different DTOs; avoid unrelated classes all named `CreateRequest` or `Response`.

### Step 3: Describe the Controller Method

Use `@Operation` for the purpose and `@ApiResponse` for the actual status codes and response bodies.

The following is a documentation example, not an implemented room endpoint. It assumes the room use case and error handler already produce the documented responses:

```java
@GetMapping("/{roomId}")
@Operation(
        operationId = "getRoomById",
        summary = "Get a room",
        description = "Returns room information for an authorized user.")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Room found",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = RoomResponse.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Missing or invalid authentication",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Room not found",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ApiError.class)))
})
public ResponseEntity<RoomResponse> findById(
        @Parameter(description = "Room identifier", example = "12")
        @PathVariable int roomId) {
    // Call the room use case and map its result to RoomResponse.
}
```

Import documentation annotations from `io.swagger.v3.oas.annotations` and its subpackages. Import the shared `ApiError` from `com.sevennstack.autostay.shared.infrastructure.http.dto`.

Keep `operationId` unique across the entire API, not just within the module.

### Step 4: Describe Authentication

Protected operations use:

```java
@SecurityRequirement(name = "bearerAuth")
```

The name must match the scheme in `OpenApiConfiguration`. Our scheme is HTTP Bearer with an opaque token, not JWT.

The current configuration does not impose a global documentation security requirement. Public operations such as login omit `@SecurityRequirement`. If every operation in a controller is protected, it can instead be placed on the controller class. Do not add a class-level requirement to a controller with public operations unless those operations explicitly override it.

For internally supplied parameters, hide them from documentation:

```java
@Parameter(hidden = true)
@RequestHeader(HttpHeaders.AUTHORIZATION) String header
```

Swagger's **Authorize** button supplies that header. Do not document a second manual `Authorization` input. springdoc also hides Spring Security's `@AuthenticationPrincipal` parameter, because callers do not supply the current actor in the request.

### Step 5: Enforce Real Permissions

`@SecurityRequirement` only describes authentication. It does not validate tokens or enforce roles.

Actual enforcement belongs in Spring Security and the application use case:

- Update route permissions in `SecurityConfiguration` when needed, before `.anyRequest().authenticated()`.
- Validate branch and resource access in the use case using the trusted authenticated actor.
- Document `403` when the implemented operation can reject an authenticated user for insufficient permissions.

Do not add business endpoints to the publicly accessible Swagger resource paths.

### Step 6: Verify the Generated Contract

Start the application and check that:

1. The endpoint appears under the intended tag.
2. The method, URL, parameters, and request body match the controller.
3. Required fields, examples, and response models are correct.
4. Protected operations display the authentication requirement.
5. Internal actor parameters and duplicate authorization fields are absent.
6. The real response status and body match the documented response.

For empty responses, such as `204`, document no response body:

```java
@ApiResponse(responseCode = "204", description = "Operation completed", content = @Content)
```

The local configuration disables automatic generic-response merging, so each operation should explicitly list its relevant success and error responses. Do not advertise a status that the backend does not actually produce.

## 4. Testing Through Swagger UI

1. Open Swagger UI with the `local` profile active.
2. Execute `POST /api/auth/login` with the demo account:

   ```json
   {
     "username": "admin",
     "password": "admin1234"
   }
   ```

3. Copy the value from `{"token":"..."}`.
4. Click **Authorize** and paste only the token, without the `Bearer` prefix.
5. Execute the protected endpoint using **Try it out**.

Swagger sends `Authorization: Bearer <token>` automatically. After logout, the token is revoked; after inactivity expiration, it is invalid. Log in again and replace the value in **Authorize**.

Swagger operations call the real backend and can modify its configured database.

## 5. Focused Verification

For a new endpoint, focus automated checks on behavior and significant contract details:

- A successful authorized request returns the documented response.
- Missing authentication and insufficient permissions produce the expected errors.
- Invalid input and important business conflicts are handled correctly.

Add OpenAPI-specific assertions when changing documentation infrastructure, authentication schemes, or important schema contracts. It is not necessary to test every summary or description string.

Existing Swagger integration tests verify local UI/spec availability, Bearer documentation, and preservation of API authentication. Authentication integration tests also verify that documentation is disabled outside `local`.

```bash
./mvnw -Dtest=SwaggerIntegrationTests test
./mvnw verify
```

## 6. Quick Checklist

- [ ] Controller and DTOs belong to the correct business module.
- [ ] Controller has a consistent English `@Tag`.
- [ ] Operation has a clear summary and unique `operationId`.
- [ ] HTTP parameters, validation, schemas, and examples match the implementation.
- [ ] Success and error status codes have accurate response bodies.
- [ ] Bearer requirements are documented and real permissions are enforced.
- [ ] No credentials, hashes, or internal actor parameters are exposed unintentionally.
- [ ] The endpoint can be exercised successfully in Swagger UI.

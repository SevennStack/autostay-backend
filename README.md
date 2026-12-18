# AutoStay Backend

API REST para un sistema de gestión de autohoteles con múltiples sucursales. Incluye disponibilidad de habitaciones, estadías, tarifas, reservas, pagos, cajas, pedidos, limpieza, inventario, reportes y auditoría.

## Tecnologías

| Tecnología | Versión |
|---|---|
| Java | 25 LTS |
| Spring Boot | 4.2.0 |
| Maven Wrapper | 3.9.16 |
| PostgreSQL | 18.7 |
| Flyway | 12.11.0, administrado por Spring Boot |
| springdoc-openapi | 3.2.1 |

Bibliotecas adicionales: Spring Web MVC, Spring Security, Spring Data JPA, Hibernate, Bean Validation, Lombok, JUnit y Testcontainers.

## Ejecutar con Docker Compose

### Requisitos

- Docker Engine con el complemento Docker Compose v2, o Docker Desktop.
- Docker en ejecución.

Docker compila y ejecuta el backend y crea la base de datos. No es necesario instalar Java, Maven ni PostgreSQL en el equipo.

### 1. Configurar las variables de entorno

Desde la raíz del repositorio, copiar el archivo de ejemplo:

```bash
cp .env.example .env
```

En PowerShell:

```powershell
Copy-Item .env.example .env
```

Si ya existe `.env`, editarlo sin reemplazarlo. Establecer `POSTGRES_PASSWORD` con una contraseña para la base de datos local.

| Variable | Valor de ejemplo / predeterminado | Uso |
|---|---|---|
| `POSTGRES_DB` | `autostay` | Nombre de la base de datos |
| `POSTGRES_USER` | `autostay` | Usuario de PostgreSQL |
| `POSTGRES_PASSWORD` | `replace-with-a-local-password` | Contraseña; debe tener un valor |
| `BACKEND_PORT` | `8080` | Puerto del backend publicado en el equipo |
| `POSTGRES_HOST` | `localhost` | Solo para ejecutar Java fuera de Docker |
| `POSTGRES_PORT` | `5432` | Solo para ejecutar Java fuera de Docker |
| `AUTOSTAY_ALLOWED_ORIGINS` | `http://localhost:5173,http://localhost:4200` | Orígenes permitidos, separados por comas; opcional |

Compose lee `.env` y conecta el backend a `db:5432` dentro de su red. PostgreSQL no publica un puerto en el equipo, por lo que puede convivir con una instalación local. El archivo `.env` está excluido del control de versiones y de la imagen Docker.

### 2. Construir y levantar los servicios

```bash
docker compose up --build -d
```

La primera ejecución descarga las imágenes y las dependencias de Maven. El backend espera a que PostgreSQL esté disponible y luego aplica automáticamente las migraciones Flyway. Se activa el perfil `local`, que habilita Swagger.

### 3. Consultar el estado y los registros

```bash
docker compose ps
docker compose logs -f backend
```

Cuando los registros indiquen que la aplicación terminó de arrancar:

- Backend: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Si se cambia `BACKEND_PORT`, usar ese puerto en las direcciones anteriores. Para comprobar el inicio de sesión:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin1234"}'
```

### Comandos habituales

```bash
# Reconstruir y ejecutar después de modificar el código
docker compose up --build -d

# Detener y eliminar los contenedores, conservando los datos
docker compose down

# Consultar PostgreSQL desde su contenedor
docker compose exec db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'

# Eliminar los contenedores y TODOS los datos de la base de datos
docker compose down -v
```

Los datos se guardan en el volumen `postgres_data`. Las credenciales de PostgreSQL se aplican al inicializar un volumen vacío: cambiar `.env` no cambia las credenciales de una base de datos existente. Para reiniciar el entorno desde cero, ejecutar `docker compose down -v` y volver a levantarlo; esto elimina los datos anteriores.

Si el puerto 8080 está ocupado, cambiar `BACKEND_PORT` en `.env` y volver a ejecutar `docker compose up --build -d`. Los cambios de código requieren reconstruir la imagen; no hay recarga automática.

## Ejecutar sin Docker Compose

Se requiere JDK 25 y una instancia de PostgreSQL 18.7 accesible. El Maven Wrapper está incluido; en Windows, usar `mvnw.cmd` en lugar de `./mvnw`.

Copiar `.env.example` a `.env` y ajustar `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER` y `POSTGRES_PASSWORD` según la base de datos local. Después, desde la raíz del repositorio:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

El perfil `local` carga `.env`. La aplicación se ejecuta en `http://localhost:8080`; `BACKEND_PORT` solo se utiliza en Docker Compose.

## Arquitectura

El backend es un **monolito modular con una arquitectura por capas simplificada, inspirada en Clean Architecture**, organizado bajo `com.sevennstack.autostay`:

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

Cada módulo contiene tres capas:

| Capa | Responsabilidad |
|---|---|
| `domain` | Entidades, reglas de negocio, DTO, excepciones e interfaces de repositorios y servicios |
| `application` | Casos de uso y modelos de entrada y salida |
| `infrastructure` | Controladores REST, adaptadores de persistencia, seguridad y configuración |

Las dependencias apuntan hacia el interior: `infrastructure → application → domain`. La infraestructura también puede depender directamente del dominio. Los casos de uso utilizan `@Service` y `@Transactional` de Spring; el dominio se mantiene independiente del marco de trabajo. El paquete `shared` contiene tipos comunes, incluido el actor autenticado, y configuración transversal.

## Autenticación

La API utiliza tokens de tipo Bearer persistentes, con vencimiento por inactividad y bloqueo de cuentas.

Credenciales de demostración: **`admin` / `admin1234`**, asignadas a **Sucursal Central**. Flyway crea esta cuenta en la migración V1.

| Método | Ruta | Propósito |
|---|---|---|
| POST | `/api/auth/login` | Autenticar con usuario y contraseña |
| GET | `/api/auth/me` | Consultar el usuario autenticado |
| POST | `/api/auth/activity` | Registrar actividad y renovar el vencimiento |
| POST | `/api/auth/logout` | Revocar el token actual |

Las solicitudes protegidas requieren `Authorization: Bearer <token>`.

La respuesta de `/api/auth/me` devuelve el campo `role` en español, con los nombres del enunciado: `Administrador`, `Gerente`, `Recepcionista`, `Camarera` o `Cocina`. El frontend puede mostrarlos directamente. Por ejemplo, para la cuenta de demostración:

```json
{
  "userId": 1,
  "username": "admin",
  "role": "Administrador",
  "branchId": 1
}
```

## Documentación de la API

Con el perfil `local` activo, tanto en Docker Compose como en la ejecución local:

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- OpenAPI YAML: `http://localhost:8080/v3/api-docs.yaml`

En Swagger UI, ejecutar `/api/auth/login`, copiar el `token` de la respuesta y pegarlo en **Authorize** sin el prefijo `Bearer`. Las solicitudes protegidas incluirán automáticamente el encabezado de autorización. Después de cerrar sesión o de que venza el token, iniciar sesión nuevamente y reemplazarlo en **Authorize**.

La documentación está deshabilitada por defecto y se habilita para desarrollo local. Las rutas de la API conservan sus verificaciones de autenticación y roles.

Contrato de gestión de tarifas y ejemplos para frontend: [Tarifas — HU-01-03](docs/rates-api-frontend.md).

## Compilación y pruebas

Para ejecutar estos comandos en el equipo se requiere JDK 25. Las pruebas de integración también requieren Docker en ejecución:

```bash
# Compilar
./mvnw compile

# Ejecutar las pruebas
./mvnw test

# Construir y verificar
./mvnw verify
```

Las pruebas de integración utilizan un contenedor aislado de PostgreSQL 18.7 mediante Testcontainers. La construcción de la imagen Docker omite las pruebas; deben ejecutarse por separado con los comandos anteriores.

## Migraciones de la base de datos

Las migraciones Flyway se ubican en `src/main/resources/db/migration` y siguen la convención `V<número>__<descripción>.sql`.

El esquema utiliza nombres en inglés: `branch`, `role`, `user_account` y `token_credential`. Por ejemplo, los datos del usuario se guardan en `full_name`, `username`, `password_hash`, `role_id` y `branch_id`. La migración V3 renombra los identificadores originales conservando los datos y las relaciones; se aplica automáticamente al arrancar. No es necesario eliminar el volumen para actualizar una base existente.

La migración V4 actualiza los valores de `role.name` a `Administrador`, `Gerente`, `Recepcionista`, `Camarera` y `Cocina`, conservando los IDs de los roles y las asignaciones de los usuarios. Estos mismos nombres se devuelven al frontend.

## Licencias de las dependencias

| Dependencia | Licencia |
|---|---|
| Bibliotecas de Spring | Apache-2.0 |
| Flyway Community | Apache-2.0 |
| Controlador JDBC de PostgreSQL | BSD-2-Clause |
| Lombok | MIT |
| Testcontainers | MIT |
| springdoc-openapi | Apache-2.0 |

PostgreSQL utiliza la licencia PostgreSQL.

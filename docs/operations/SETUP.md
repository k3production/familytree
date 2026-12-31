# Family Tree — Local Setup Guide

This guide covers how to set up and run the Family Tree Spring Boot application (`Java 25`, `Spring Boot 3.5.16`) and PostgreSQL database until the API is up and serving on `http://localhost:8080`.

---

## Option 1: Run App + PostgreSQL with Podman Compose (Recommended)

### Prerequisites
- **Podman** and **Podman Desktop** installed on Windows.
- A running Podman machine. Open **Podman Desktop** (which starts it automatically) or run:
  ```powershell
  podman machine start
  ```

### 1. Configure Environment Variables (Optional)
Default values are already configured in `compose.yaml`. To customize ports or database credentials, copy `.env.example` to `.env` and edit it:
```powershell
Copy-Item .env.example .env
```
Key variables:
- `POSTGRES_DB` (default: `familytree`)
- `POSTGRES_USER` (default: `familytree`)
- `POSTGRES_PASSWORD` (default: `familytree`)
- `POSTGRES_PORT` (default: `5432`)
- `APP_PORT` (default: `8080`)

> **Note:** Inside the Compose network, `compose.yaml` automatically overrides `DB_URL` to `jdbc:postgresql://postgres:5432/${POSTGRES_DB:-familytree}` so the app container connects to the `postgres` service.

### 2. Pull Base Images & Build the App Image
On Windows, `podman compose` often delegates to `docker-compose.exe`, which can fail with `docker-credential-wincred: executable file not found in %PATH%` when pulling or building images. Pulling the base images and building the app image directly with `podman` avoids this:

```powershell
podman pull postgres:16-alpine
podman pull eclipse-temurin:25-jdk
podman pull eclipse-temurin:25-jre
podman build -t familytree-app .
```

### 3. Start the Stack
Start PostgreSQL and the app without triggering a `docker-compose` build:
```powershell
podman compose up -d --no-build
```
`familytree-app` waits until `familytree-postgres` passes its `pg_isready` healthcheck before starting.

### 4. Verify the Application Is Running
Check container status:
```powershell
podman compose ps
```
You should see:
- `familytree-postgres` (`healthy`, port `5432`)
- `familytree-app` (`Up`, port `8080`)

Check the application logs to confirm Liquibase migrations (`db/changelog/001-init.yaml`) and Spring Boot startup succeeded:
```powershell
podman logs -f familytree-app
```
Look for:
```text
Liquibase: Update has been successful. Rows affected: 3
Tomcat started on port 8080 (http) with context path '/'
Started FamilytreeApplication in ... seconds
```
The API is now reachable at `http://localhost:8080` (or the `APP_PORT` you configured). You can also inspect and manage both containers in **Podman Desktop**.

### 5. Common Day-to-Day Commands
- **Rebuild and restart after code changes:**
  ```powershell
  podman build -t familytree-app .
  podman compose up -d --no-build
  ```
- **Stop containers (keeps database data in `familytree_pgdata`):**
  ```powershell
  podman compose down
  ```
- **Stop containers and delete database volume (fresh DB):**
  ```powershell
  podman compose down -v
  ```

---

## Option 2: Run PostgreSQL in Podman, App Locally (Host IDE / Maven)

If you want faster code-compile-restart cycles from your IDE or terminal (requires **Java 25** installed on the host):

1. Start only the PostgreSQL container:
   ```powershell
   podman pull postgres:16-alpine
   podman compose up -d postgres
   ```
2. Copy `.env.example` to `.env` (uses `DB_URL=jdbc:postgresql://localhost:5432/familytree`).
3. Run the app with the `postgres` Spring profile:
   ```powershell
   $env:SPRING_PROFILES_ACTIVE="postgres"
   .\mvnw.cmd spring-boot:run
   ```

---

## Option 3: Quick Run with In-Memory H2 (No Podman Required)

If you have **Java 25** installed locally and want to run without PostgreSQL, the default profile in `src/main/resources/application.yml` uses an in-memory H2 database in PostgreSQL compatibility mode:

```powershell
.\mvnw.cmd spring-boot:run
```
- API: `http://localhost:8080`
- H2 Console: `http://localhost:8080/h2-console`

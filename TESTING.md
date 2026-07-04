# Testing LikeStorm

## Backend

Build the Spring Boot application without running integration tests:

```powershell
.\mvnw.cmd -DskipTests package
```

The application context test connects to the configured MySQL, Redis, and Pulsar services. Run it only with isolated development services and data.

The remaining tests in `ThumbBackendApplicationTests` have persistent side effects. `addUser` inserts 50,000 users. `testLoginAndExportSessionToCsv` appends session IDs to `session_output.csv`. Inspect the test and select a disposable database before running either method.

## Frontend

Install the locked dependencies and build the Vite app:

```powershell
npm ci
npm run build
```

Run these commands from `likestorm-front`. The package currently provides no automated test or lint script.

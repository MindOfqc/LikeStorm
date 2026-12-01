# Testing LikeStorm

## Backend

Build the Spring Boot application without running integration tests:

```powershell
.\mvnw.cmd -DskipTests package
```

The application context test connects to the configured MySQL, Redis, and Pulsar services. Run it only with isolated development services and data.

The `addUser` test inserts 50,000 users. Inspect the test and select a disposable database before running it.

`LikeFlowIntegrationTest` checks Redis state and MySQL persistence for a like and its reversal, including duplicate operations. It mocks the Pulsar producer and invokes the consumer directly. Point MySQL and Redis at disposable instances, set `LIKESTORM_DISPOSABLE_TEST_DATABASE=true`, and run `mvn -Dtest=LikeFlowIntegrationTest test`. The test is skipped without that flag.

## Frontend

Install the locked dependencies and build the Vite app:

```powershell
npm ci
npm run build
```

Run these commands from `likestorm-front`. The package currently provides no automated test or lint script.

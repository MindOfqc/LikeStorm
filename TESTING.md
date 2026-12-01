# Testing LikeStorm

## Backend

Tests use the `test` Spring profile, a separate MySQL schema (`likestorm_test` by default), Redis database 14, a test-only session namespace, and disabled Pulsar listeners. Set `LIKESTORM_TEST_DB_URL`, `LIKESTORM_TEST_DB_USER`, `LIKESTORM_TEST_DB_PASSWORD`, and `LIKESTORM_TEST_REDIS_PASSWORD` for disposable services. Never point these settings at `qc_student` or your normal LikeStorm database.

Create the disposable schema from `sql/create_table.sql`; for a schema other than `thumb_db`, replace the two `thumb_db` names with the disposable schema name before applying it.

Run the backend tests:

```powershell
.\mvnw.cmd test
```

This checks backend startup, the captcha/mail-code/registration/login/logout path, anonymous blog responses, admin access control, and rejects the legacy user-ID login route. The test profile replaces the mail sender with a mock, so no real email is sent. `LikeFlowIntegrationTest` additionally verifies Redis atomic like/undo and database consumer persistence when `LIKESTORM_DISPOSABLE_TEST_DATABASE=true` is set. It mocks Pulsar and cleans the test rows and temporary Redis keys it creates.

The 50,000-user `addUser` test only runs when `-Dlikestorm.run-destructive-tests=true` is explicitly supplied. Keep it on a disposable test database.

Build the Spring Boot application without running tests:

```powershell
.\mvnw.cmd -DskipTests package
```

The tests require reachable disposable MySQL and Redis services. Pulsar listeners stay disabled; the like-flow test mocks the producer and calls the consumer directly, so it does not verify broker delivery.

## Frontend

Install the locked dependencies and build the Vite app:

```powershell
npm ci
npm run build
```

Run these commands from `likestorm-front`. The package currently provides no automated test or lint script.

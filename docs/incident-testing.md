# Testing incident persistence

## Full build

Use Java 21 and a provisioned faultlens_test_db. Export TEST_DB_USERNAME and TEST_DB_PASSWORD from a trusted local environment. Run the following from the repository root with no concurrent writers. This command uses the real test schema. The Maven clean phase removes previous build output.

```sh
(
  cd faultlens || exit 1
  : "${TEST_DB_USERNAME:?Set the isolated MySQL test user}"
  : "${TEST_DB_PASSWORD:?Set the isolated MySQL test password}"
  unset DB_USERNAME DB_PASSWORD
  export SPRING_PROFILES_ACTIVE=test
  export SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED'
  export SPRING_DATASOURCE_USERNAME="$TEST_DB_USERNAME" SPRING_DATASOURCE_PASSWORD="$TEST_DB_PASSWORD"
  export SPRING_JPA_HIBERNATE_DDL_AUTO=none SPRING_SQL_INIT_MODE=never
  export SPRING_TEST_DATABASE_REPLACE=NONE SPRING_FLYWAY_ENABLED=false SPRING_LIQUIBASE_ENABLED=false
  ./mvnw clean verify
)
```

Verify the test report in faultlens/target/surefire-reports. Check totals, failures, errors and skips. The server-side test filter rolls back random-port HTTP requests in AnalysisIntegrationTest. The database failure test deliberately repeats a neighbor rank and expects MySQL to reject it. That test only passes if the aggregate is rolled back. Production requests still commit normally.

| Layer | Behavior to verify |
|---|---|
| Unit tests | Six metrics mapped correctly, one model invocation, healthy bypass, review preservation and write failure propagation |
| JPA | Projection ordering, tied timestamps, missing IDs, ranked evidence and rollback |
| MVC | Empty history, valid detail, consistent 400/404/500 JSON and validation |
| Integrated requests | Real model and test MySQL. Compare original inputs, vote totals and ordered cases with the stored rows. |

## Postman regression run

Use the [collection](FaultLens-Day5.postman_collection.json) only against a local server configured for the isolated test schema. Stop other instances first. With the same environment variables set, launch a separate test process from the repository root.

```sh
(
  cd faultlens || exit 1
  : "${TEST_DB_USERNAME:?Set the isolated MySQL test user}"
  : "${TEST_DB_PASSWORD:?Set the isolated MySQL test password}"
  unset DB_USERNAME DB_PASSWORD
  export SPRING_PROFILES_ACTIVE=test MONITORED_APPLICATION=step13-synthetic
  export SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED'
  export SPRING_DATASOURCE_USERNAME="$TEST_DB_USERNAME" SPRING_DATASOURCE_PASSWORD="$TEST_DB_PASSWORD"
  export SPRING_JPA_HIBERNATE_DDL_AUTO=none SPRING_SQL_INIT_MODE=never
  export SPRING_FLYWAY_ENABLED=false SPRING_LIQUIBASE_ENABLED=false
  ./mvnw spring-boot:run
)
```

Record counts before sending requests. Run all 29 in order, once, using the desktop app with no environment selected. The first history call establishes existing IDs. Each subsequent history response identifies the new ID by set difference. Every detail lookup checks the prediction and five cases against the original response. The collection uses synthetic regression examples. Stop on a failed or skipped request.

A successful run creates four committed incidents and 20 neighbor rows. Repeating a POST can create another incident. After a successful run, save the four detail responses locally, restart the test server without clearing MySQL, and fetch those same IDs again. Compare their JSON values and the two counts. Keep snapshots, credentials and logs outside Git.

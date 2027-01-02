# FaultLens AI

FaultLens is a Java application for investigating slow API requests. The first working version connects to MySQL and reports service health. The next milestone is to classify performance measurements and show the evidence behind each suggestion.

**Working today** · Java 21 · Spring Boot 4.2.1 · MySQL 8.4 · Maven Wrapper · JUnit

## What can I run?

| Path | Purpose |
| --- | --- |
| [faultlens/](faultlens/) | Spring Boot application, Actuator endpoint and integration tests |
| [database/setup.sql](database/setup.sql) | One-time local database setup for new installations |
| [cloudbill/](cloudbill/) | Planned source of subscription renewal measurements |
| [common/](common/) | Shared measurement types planned for both applications |

The two integration tests verify the MySQL database and authenticated account, then check the HTTP status and JSON returned by the health endpoint. Both passed locally on Java 21 with MySQL 8.4.13. The tests make read-only queries.

## Run locally

Start in the repository root with JDK 21 and a local MySQL 8.4 server accepting TLS connections on 127.0.0.1. The default database port is 3306. Set `MYSQL_PORT` if your local port differs. The commands below use zsh on macOS.

### 1. Set up MySQL once

Skip this step if both accounts already exist. For a fresh local installation, review [setup.sql](database/setup.sql) and run it as a MySQL administrator in a private terminal. It creates two databases and prints two generated passwords. Save the credentials in a password manager and keep them out of Git, logs and screenshots.

```sh
mysql --protocol=TCP -h 127.0.0.1 -P "${MYSQL_PORT:-3306}" --ssl-mode=REQUIRED -u root -p --raw < database/setup.sql
```

| Use | Database | MySQL user | Environment variables |
| --- | --- | --- | --- |
| Development | `faultlens_db` | `faultlens_app` | `DB_USERNAME`, `DB_PASSWORD` |
| Tests | `faultlens_test_db` | `faultlens_test` | `TEST_DB_USERNAME`, `TEST_DB_PASSWORD` |

Each account receives SELECT on its own database. Hibernate schema generation and automatic SQL initialization are disabled.

### 2. Run the integration tests

Prefer a fresh terminal without Spring datasource overrides. The test profile starts a server on a free port, so development can continue on port 8080.

```zsh
(
  cd faultlens || exit 1
  export TEST_DB_USERNAME=faultlens_test
  read -rs 'TEST_DB_PASSWORD?Test account password: ' || exit 1
  echo
  export TEST_DB_PASSWORD
  sh ./mvnw -Dtest=FaultlensApplicationTests test
)
```

Expect two tests, zero failures, zero errors and zero skipped.

### 3. Start the monitor

```zsh
(
  cd faultlens || exit 1
  export DB_USERNAME=faultlens_app
  read -rs 'DB_PASSWORD?Development account password: ' || exit 1
  echo
  export DB_PASSWORD
  sh ./mvnw spring-boot:run
)
```

From another terminal, run `curl -i http://127.0.0.1:8080/actuator/health`. A healthy application returns HTTP 200 with this body.

```json
{"status":"UP"}
```

Press Control+C in the application terminal to stop it. For MySQL error 1045, verify the account, port and active environment variables. If port 8080 is busy, check for a running copy of the application before starting another.

## Planned incident analysis

CloudBill will submit six measurements for each time window. They cover API latency, SQL execution, payment latency and database connection wait time in milliseconds, plus pool utilization and application error rate in percent.

The first classifier will compare each window with five nearest training cases. A majority selects `HEALTHY`, `SLOW_SQL`, `PAYMENT_DELAY` or `POOL_SATURATION`. Without a majority the result will be `REVIEW`. A developer will see the supporting measurements and record a confirmed cause separately.

Evaluation will use a held-out test set. Normalization will be fitted on training cases only. Fixed rules and KNN will be compared on the same test cases, with synthetic data identified separately from real measurements. Model evaluation is pending.

<!-- faultlens-incidents-start -->
## Incident analysis and history

FaultLens uses six measurements from an application to suggest a likely cause for a slow or failing request. It compares a normalized metric window with five labeled training cases. The API returns the matching cases and their distances so a developer can inspect the evidence.

| Method | Path | Result |
|---|---|---|
| GET | `/actuator/health` | Application health |
| POST | `/api/analyze` | Prediction, vote counts and five nearest cases |
| GET | `/api/incidents` | Summaries ordered by creation time and ID, newest first |
| GET | `/api/incidents/{id}` | Stored measurements, prediction and ranked evidence |

Three or more votes select a category. Without a majority, the result is `REVIEW`. A healthy window creates no incident. Each other successful analysis saves one open incident with five evidence rows in MySQL. The original prediction and any later human confirmation have separate fields.

### Run locally

Use Java 21, the Maven wrapper in `faultlens/` and MySQL 8.4. Follow the [database setup and ER diagram](docs/incident-database.md) first. Provide `DB_USERNAME` and `DB_PASSWORD` through the environment. The optional `MONITORED_APPLICATION` label defaults to `local-demo`.

```sh
cd faultlens
./mvnw spring-boot:run
```

With the application running, try a read-only request in a second terminal.

```sh
curl -i http://127.0.0.1:8080/api/incidents
```

See the [REST API examples](docs/incident-api.md) and [test guide](docs/incident-testing.md). The examples use synthetic data. Neighbor agreement measures support among the five selected cases. Model accuracy requires a separate evaluation on held-out examples.
<!-- faultlens-incidents-end -->

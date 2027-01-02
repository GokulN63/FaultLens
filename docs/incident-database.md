# Incident storage

The application saves a snapshot of each non-healthy analysis so that a developer can examine the original evidence even after the training set changes.

## Entity relationships

```mermaid
erDiagram
    incidents ||--|{ incident_neighbors : "has five ranked cases"
    incidents {
        BIGINT id PK
        VARCHAR application_name
        DATETIME created_at
        DOUBLE api_p95_ms
        DOUBLE sql_p95_ms
        DOUBLE payment_p95_ms
        DOUBLE db_wait_p95_ms
        DOUBLE pool_used_pct
        DOUBLE error_pct
        VARCHAR predicted_cause
        INT top_votes
        INT total_neighbors
        DECIMAL agreement_percentage
        VARCHAR status
        VARCHAR rule_result
        TEXT suggested_check
        VARCHAR confirmed_cause
        TEXT resolution_note
        DATETIME resolved_at
    }
    incident_neighbors {
        BIGINT id PK
        BIGINT incident_id FK
        INT neighbor_rank
        VARCHAR training_case_id
        VARCHAR label
        DOUBLE distance
    }
```

The parent has 19 columns. Each of its five children has six. The relationship line indicates one or more children. The service validates the exact count before saving.

| Invariant | Enforcement |
|---|---|
| Original measurements | Four nonnegative latencies in milliseconds and two percentages in the range 0–100 |
| One snapshot | The transactional service saves the parent once. Cascade persist writes the five children. Any unchecked write failure rolls back the transaction. |
| Identifiable evidence | The pairs (incident_id, neighbor_rank) and (incident_id, training_case_id) are unique. Ranks are 1–5. Distances are nonnegative. |
| Referential integrity | InnoDB links incident_neighbors.incident_id to incidents.id. Deletion of a referenced parent is restricted. |
| Vote summary | Five neighbors, agreement equal to 20 times the highest vote count. REVIEW has two top votes. A stored fault has at least three. |
| Lifecycle | OPEN leaves confirmed_cause, resolution_note and resolved_at empty. These columns are reserved for later confirmation. No resolution endpoint is included here. |
| History | Application timestamps are UTC in DATETIME(6). An index supports descending created_at and descending id. |

## MySQL setup

Use a separate account for each schema on 127.0.0.1 port 3306 with TLS required. Supply credentials using environment variables outside the repository.

| Schema | Environment | Purpose |
|---|---|---|
| faultlens_db | DB_USERNAME and DB_PASSWORD | Local development |
| faultlens_test_db | TEST_DB_USERNAME and TEST_DB_PASSWORD | Isolated automated tests and synthetic manual testing |

A database administrator should provision both schemas. With a schema-management account, inspect each selected schema and its migration history first. For a fresh schema only, run [V1](../database/migrations/V1__create_incidents.sql) and then [V2](../database/migrations/V2__create_incident_neighbors.sql) once in that schema. These are manual SQL scripts. Existing installations should compare definitions with the reviewed SQL before making changes. Never rerun creation scripts on an existing deployment.

Use the [read-only verification queries](../database/checks/verify.sql) to check column counts, constraints, indexes, incomplete evidence and inconsistent vote counts. A fresh database has zero application rows. Runtime accounts need SELECT and INSERT on the two tables in their own schema. Grant no cross-schema access. Keep Hibernate schema generation disabled and Spring SQL initialization set to never. No real credentials belong in a tracked configuration file.

## Inspect one saved result

Replace 19 with an ID returned by the history endpoint. The join should return five rows in ascending rank order.

```sql
SELECT i.id, i.predicted_cause, i.top_votes, i.agreement_percentage, i.status,
       n.neighbor_rank, n.training_case_id, n.label, n.distance
FROM incidents AS i
JOIN incident_neighbors AS n ON n.incident_id = i.id
WHERE i.id = 19
ORDER BY n.neighbor_rank;
```

Auto-increment IDs can have gaps after transaction rollbacks. Determine row counts with COUNT(*) and use actual IDs returned by the API.

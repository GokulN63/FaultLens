-- MySQL 8.4 / InnoDB. Select exactly one reviewed FaultLens schema outside this script.
-- Stop on an existing table. Compare SHOW CREATE TABLE before choosing a migration path.
CREATE TABLE incidents (
    id                   BIGINT NOT NULL AUTO_INCREMENT,
    application_name     VARCHAR(100) NOT NULL,
    created_at           DATETIME(6) NOT NULL COMMENT 'UTC',
    api_p95_ms           DOUBLE NOT NULL,
    sql_p95_ms           DOUBLE NOT NULL,
    payment_p95_ms       DOUBLE NOT NULL,
    db_wait_p95_ms       DOUBLE NOT NULL,
    pool_used_pct        DOUBLE NOT NULL,
    error_pct            DOUBLE NOT NULL,
    predicted_cause      VARCHAR(30) NOT NULL,
    top_votes            INT NOT NULL,
    total_neighbors      INT NOT NULL,
    agreement_percentage DECIMAL(5,2) NOT NULL,
    status               VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    rule_result          VARCHAR(30) NULL,
    suggested_check      TEXT NULL,
    confirmed_cause      VARCHAR(30) NULL,
    resolution_note      TEXT NULL,
    resolved_at          DATETIME(6) NULL COMMENT 'UTC',
    PRIMARY KEY (id),
    INDEX idx_incidents_created_at_id (created_at, id),
    CONSTRAINT ck_incidents_source CHECK (CHAR_LENGTH(TRIM(application_name)) > 0),
    CONSTRAINT ck_incidents_latency CHECK (
        api_p95_ms >= 0 AND sql_p95_ms >= 0 AND payment_p95_ms >= 0 AND db_wait_p95_ms >= 0
    ),
    CONSTRAINT ck_incidents_percentages CHECK (
        pool_used_pct BETWEEN 0 AND 100 AND error_pct BETWEEN 0 AND 100
    ),
    -- Five voters, four possible labels. The highest count is at least two.
    CONSTRAINT ck_incidents_votes CHECK (
        total_neighbors = 5 AND agreement_percentage = 20 * top_votes AND (
            (predicted_cause = 'REVIEW' AND top_votes = 2)
            OR (predicted_cause IN ('SLOW_SQL','PAYMENT_DELAY','POOL_SATURATION')
                AND top_votes BETWEEN 3 AND 5)
        )
    ),
    CONSTRAINT ck_incidents_rule CHECK (
        rule_result IS NULL OR rule_result IN ('HEALTHY','SLOW_SQL','PAYMENT_DELAY','POOL_SATURATION')
    ),
    CONSTRAINT ck_incidents_lifecycle CHECK (
        (status = 'OPEN' AND confirmed_cause IS NULL AND resolution_note IS NULL AND resolved_at IS NULL)
        OR
        (status = 'RESOLVED' AND confirmed_cause IS NOT NULL
         AND confirmed_cause IN ('HEALTHY','SLOW_SQL','PAYMENT_DELAY','POOL_SATURATION')
         AND resolution_note IS NOT NULL AND CHAR_LENGTH(TRIM(resolution_note)) > 0
         AND resolved_at IS NOT NULL AND resolved_at >= created_at)
    )
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;

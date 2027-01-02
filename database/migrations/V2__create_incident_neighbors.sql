-- Apply after V1 in the same schema. Preserve the original KNN rank including tied distances.
CREATE TABLE incident_neighbors (
    id                BIGINT NOT NULL AUTO_INCREMENT,
    incident_id       BIGINT NOT NULL,
    neighbor_rank     INT NOT NULL,
    training_case_id  VARCHAR(100) NOT NULL,
    label             VARCHAR(30) NOT NULL,
    distance          DOUBLE NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_incident_neighbors_rank (incident_id, neighbor_rank),
    UNIQUE KEY uq_incident_neighbors_case (incident_id, training_case_id),
    CONSTRAINT fk_incident_neighbors_incident FOREIGN KEY (incident_id)
        REFERENCES incidents(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_incident_neighbors_rank CHECK (neighbor_rank BETWEEN 1 AND 5),
    CONSTRAINT ck_incident_neighbors_case CHECK (CHAR_LENGTH(TRIM(training_case_id)) > 0),
    CONSTRAINT ck_incident_neighbors_label CHECK (
        label IN ('HEALTHY','SLOW_SQL','PAYMENT_DELAY','POOL_SATURATION')
    ),
    CONSTRAINT ck_incident_neighbors_distance CHECK (distance >= 0)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin;

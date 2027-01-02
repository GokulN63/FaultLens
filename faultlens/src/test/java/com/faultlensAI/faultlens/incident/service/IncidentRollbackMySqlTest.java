package com.faultlensAI.faultlens.incident.service;

import com.faultlensAI.faultlens.incident.entity.Incident;
import com.faultlensAI.faultlens.incident.repository.IncidentRepository;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "spring.liquibase.enabled=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class IncidentRollbackMySqlTest {

    private final IncidentRepository repository;
    private final JdbcTemplate sql;
    private final TransactionTemplate transaction;

    @Autowired
    IncidentRollbackMySqlTest(IncidentRepository repository, DataSource dataSource,
                              PlatformTransactionManager manager) {
        this.repository = repository;
        this.sql = new JdbcTemplate(dataSource);
        this.transaction = new TransactionTemplate(manager);
    }

    @Test
    void duplicateRankOnFifthNeighborRollsBackTheEntireAggregate() {
        assertEquals("faultlens_test_db", sql.queryForObject("SELECT DATABASE()", String.class));
        assertEquals("faultlens_test@127.0.0.1", sql.queryForObject("SELECT CURRENT_USER()", String.class));
        var parentsBefore = sql.queryForObject("SELECT COUNT(*) FROM incidents", Long.class);
        var childrenBefore = sql.queryForObject("SELECT COUNT(*) FROM incident_neighbors", Long.class);
        String tag = "rollback-" + UUID.randomUUID();
        Incident incident = Incident.open(tag, IncidentExamples.sample(),
                IncidentExamples.unanimous(IncidentType.PAYMENT_DELAY));

        // Test-only fault injection after domain validation. V2 requires unique ranks per parent.
        assertEquals(5, incident.getNeighbors().size());
        ReflectionTestUtils.setField(incident.getNeighbors().getLast(), "neighborRank", 1);

        var failure = assertThrows(RuntimeException.class, () ->
                transaction.executeWithoutResult(status -> {
                    repository.saveAndFlush(incident);
                    // If the unique constraint is missing, force rollback even on that failure path.
                    status.setRollbackOnly();
                    fail("MySQL accepted two neighbors with rank 1");
                }));

        SQLException duplicate = null;
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof SQLException ex && ex.getErrorCode() == 1062) {
                duplicate = ex;
                break;
            }
        }
        assertNotNull(duplicate, "Expected MySQL duplicate key 1062, not a login or permission error");
        assertEquals("23000", duplicate.getSQLState());
        assertTrue(duplicate.getMessage().contains("uq_incident_neighbors_rank"),
                "The failing constraint must be the V2 unique neighbor rank");
        // The failing transaction is over. These reads cannot see an uncommitted persistence context.
        assertEquals(0L, sql.queryForObject(
                "SELECT COUNT(*) FROM incidents WHERE application_name = ?", Long.class, tag).longValue());
        assertEquals(parentsBefore, sql.queryForObject("SELECT COUNT(*) FROM incidents", Long.class));
        assertEquals(childrenBefore, sql.queryForObject("SELECT COUNT(*) FROM incident_neighbors", Long.class));
    }
}

package com.faultlensAI.faultlens.incident.repository;

import com.faultlensAI.faultlens.incident.entity.Incident;
import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.faultlensAI.faultlens.ml.model.IncidentType.*;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "spring.liquibase.enabled=false",
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class IncidentRepositoryTest {

    private final IncidentRepository repository;
    private final EntityManager entityManager;

    @Autowired
    IncidentRepositoryTest(IncidentRepository repository, EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @BeforeEach
    void checkDatabaseBeforeWriting() {
        assertEquals("faultlens_test_db",
                entityManager.createNativeQuery("select database()").getSingleResult());
    }

    @Test
    void reloadsFiveRankedNeighborsWithTheirOriginalEvidence() {
        long before = repository.count();
        var prediction = paymentDelay();
        var saved = repository.saveAndFlush(Incident.open("local-demo", sample(), prediction));
        Long id = saved.getId();
        assertNotNull(id);
        assertNotNull(saved.getCreatedAt());
        entityManager.clear(); // Force the next lookup to read from MySQL.

        var detail = repository.findWithNeighborsById(id).orElseThrow();
        var util = entityManager.getEntityManagerFactory().getPersistenceUnitUtil();
        assertTrue(util.isLoaded(detail, "neighbors"), "Detail query must fetch neighbors");
        assertEquals(before + 1, repository.count());
        assertEquals(saved.getCreatedAt(), detail.getCreatedAt());
        assertEquals(PAYMENT_DELAY, detail.getPredictedCause());
        assertEquals(IncidentStatus.OPEN, detail.getStatus());
        var evidence = detail.getNeighbors();
        assertEquals(5, evidence.size());
        for (int i = 0; i < evidence.size(); i++) {
            var expected = prediction.neighbors().get(i);
            var actual = evidence.get(i);
            assertNotNull(actual.getId());
            assertEquals(id, actual.getIncident().getId());
            assertEquals(i + 1, actual.getNeighborRank());
            assertEquals(expected.caseId(), actual.getTrainingCaseId());
            assertEquals(expected.label(), actual.getLabel());
            assertEquals(expected.distance(), actual.getDistance(), 1e-12);
        }
    }

    @Test
    void historyUsesOneLightweightQueryAndBreaksTimestampTiesById() {
        var time = LocalDateTime.of(2026, 12, 31, 7, 30, 0, 123456000);
        // Save the oldest row last so ordering by ID alone cannot pass.
        var first = saveAt(time);
        var second = saveAt(time);
        var oldest = saveAt(time.minusMinutes(1));
        var ids = Set.of(first.getId(), second.getId(), oldest.getId());
        entityManager.clear();

        var stats = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        long statementsBefore = stats.getPrepareStatementCount();
        long loadsBefore = stats.getEntityLoadCount();
        var rows = repository.findHistory().stream()
                .filter(row -> ids.contains(row.getId()))
                .toList();

        assertEquals(List.of(second.getId(), first.getId(), oldest.getId()),
                rows.stream().map(IncidentRepository.HistoryRow::getId).toList());
        var newest = rows.getFirst();
        assertEquals("local-demo", newest.getApplicationName());
        assertEquals(second.getCreatedAt(), newest.getCreatedAtUtc().toInstant(ZoneOffset.UTC));
        assertEquals(PAYMENT_DELAY, newest.getPredictedCause());
        assertEquals(IncidentStatus.OPEN, newest.getStatus());
        assertEquals(new BigDecimal("100.00"), newest.getAgreementPercentage());
        assertEquals(1L, stats.getPrepareStatementCount() - statementsBefore);
        assertEquals(loadsBefore, stats.getEntityLoadCount(), "History should only read scalar values");
    }

    @Test
    void returnsEmptyForAMissingIncident() {
        long missingId = Long.MAX_VALUE;
        while (repository.existsById(missingId)) {
            missingId--;
        }
        assertTrue(repository.findById(missingId).isEmpty());
        assertTrue(repository.findWithNeighborsById(missingId).isEmpty());
    }

    private Incident saveAt(LocalDateTime utc) {
        var incident = Incident.open("local-demo", sample(), paymentDelay());
        // Only test code sets the clock. The entity callback preserves a supplied value.
        ReflectionTestUtils.setField(incident, "createdAt", utc);
        return repository.saveAndFlush(incident);
    }

    private static MetricSample sample() {
        return new MetricSample(1500, 50, 1300, 10, 40, 5);
    }

    private static PredictionResult paymentDelay() {
        // Fixed Day 4 example. This test exercises persistence without invoking KNN.
        return new PredictionResult(PAYMENT_DELAY, 5, 5, 100.0, List.of(
                new Neighbor("train-179", PAYMENT_DELAY, 0.4511353157924591),
                new Neighbor("train-373", PAYMENT_DELAY, 0.6525620256985344),
                new Neighbor("train-309", PAYMENT_DELAY, 0.7489060743763436),
                new Neighbor("train-147", PAYMENT_DELAY, 1.0437191086314546),
                new Neighbor("train-209", PAYMENT_DELAY, 1.0458570511567118)
        ), Map.of(HEALTHY, 0, SLOW_SQL, 0, PAYMENT_DELAY, 5, POOL_SATURATION, 0));
    }
}

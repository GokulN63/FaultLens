package com.faultlensAI.faultlens.incident.service;

import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "spring.liquibase.enabled=false",
        "faultlens.monitored-application=step9-test"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import(IncidentService.class)
class IncidentServiceMySqlTest {

    private final IncidentService service;
    private final EntityManager em;

    @Autowired
    IncidentServiceMySqlTest(IncidentService service, EntityManager em) {
        this.service = service;
        this.em = em;
    }

    @Test
    void reloadsBothDtosAndRollsBackTheIncidentAndItsEvidence() {
        assertTrue(TestTransaction.isActive());
        assertEquals("faultlens_test_db", em.createNativeQuery("select database()").getSingleResult());
        assertEquals("faultlens_test@127.0.0.1", em.createNativeQuery("select current_user()").getSingleResult());

        var result = IncidentExamples.unanimous(IncidentType.PAYMENT_DELAY);
        Long id = service.saveIfRequired(IncidentExamples.sample(), result).orElseThrow();
        em.flush();
        em.clear();

        var summary = service.getHistory().stream().filter(row -> row.id().equals(id))
                .findFirst().orElseThrow();
        var detail = service.getDetail(id).orElseThrow();
        assertEquals(id, detail.id());
        assertEquals("step9-test", detail.applicationName());
        assertEquals(summary.createdAt(), detail.createdAt());
        assertEquals(IncidentStatus.OPEN, detail.status());
        assertEquals(IncidentType.PAYMENT_DELAY, detail.predictedCause());
        assertEquals(IncidentExamples.sample(), new MetricSample(
                detail.apiP95Ms(), detail.sqlP95Ms(), detail.paymentP95Ms(),
                detail.dbWaitP95Ms(), detail.poolUsedPct(), detail.errorPct()));
        assertEquals(result.votes(), detail.votes());
        assertEquals(5, detail.neighbors().size());
        assertEquals(5L, neighborCount(id));

        // A controlled rollback of the test transaction, never a permanent insert.
        TestTransaction.flagForRollback();
        TestTransaction.end();
        TestTransaction.start();
        assertTrue(service.getDetail(id).isEmpty());
        assertEquals(0L, neighborCount(id));
    }

    private long neighborCount(Long id) {
        return ((Number) em.createNativeQuery(
                "select count(*) from incident_neighbors where incident_id = ?1")
                .setParameter(1, id).getSingleResult()).longValue();
    }
}

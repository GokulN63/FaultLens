package com.faultlensAI.faultlens.analysis;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "spring.liquibase.enabled=false",
        "faultlens.monitored-application=step10-synthetic"
})
@ActiveProfiles("test")
@Transactional
class AnalysisPersistenceMySqlTest {

    private final EntityManager em;
    private final ObjectMapper mapper;
    private final MockMvc mvc;
    private long beforeIncidents;
    private long beforeNeighbors;

    @Autowired
    AnalysisPersistenceMySqlTest(EntityManager em, ObjectMapper mapper, WebApplicationContext context) {
        this.em = em;
        this.mapper = mapper;
        this.mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @BeforeEach
    void verifyConnectionAndRecordBaseline() {
        assertTrue(TestTransaction.isActive());
        assertEquals("faultlens_test_db", scalar("SELECT DATABASE()"));
        assertEquals("faultlens_test@127.0.0.1", scalar("SELECT CURRENT_USER()"));
        beforeIncidents = countIncidents();
        beforeNeighbors = countNeighbors();
    }

    // These synthetic examples reuse Day 4's regression inputs, never the evaluation dataset.
    @Test
    void healthySkipsBothTables() throws Exception {
        check("HEALTHY", 221, 31, 155, 11, 41.3, 0.2);
    }

    @Test
    void invalidInputReturns400WithoutWriting() throws Exception {
        check(null, -1500, 50, 1300, 10, 150, 5);
    }

    @Test
    void paymentStoresOneIncidentAndFiveNeighbors() throws Exception {
        check("PAYMENT_DELAY", 1500, 50, 1300, 10, 40, 5);
    }

    @Test
    void slowSqlStoresOneIncidentAndFiveNeighbors() throws Exception {
        check("SLOW_SQL", 1176, 968, 108, 221, 92.7, 4.6);
    }

    @Test
    void poolSaturationStoresOneIncidentAndFiveNeighbors() throws Exception {
        check("POOL_SATURATION", 895, 402, 8, 626, 100, 5);
    }

    @Test
    void reviewKeepsSplitVoteEvidence() throws Exception {
        check("REVIEW", 700, 250, 300, 50, 80, 4);
    }

    private void check(String expectedCause, double api, double sql, double payment,
                       double waitMs, double pool, double error) throws Exception {
        String request = """
                {"apiP95Ms":%s,"sqlP95Ms":%s,"paymentP95Ms":%s,
                 "dbWaitP95Ms":%s,"poolUsedPct":%s,"errorPct":%s}
                """.formatted(api, sql, payment, waitMs, pool, error);
        var outcome = mvc.perform(post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().is(expectedCause == null ? 400 : 200)).andReturn();
        assertFalse(outcome.getRequest().isAsyncStarted());
        var body = mapper.readTree(outcome.getResponse().getContentAsString(StandardCharsets.UTF_8));
        em.flush();
        em.clear();
        if (expectedCause != null) {
            assertEquals(expectedCause, body.path("cause").asString(""));
            assertFalse(body.has("incidentId"));
        }
        if (expectedCause == null || "HEALTHY".equals(expectedCause)) {
            assertEquals(beforeIncidents, countIncidents());
            assertEquals(beforeNeighbors, countNeighbors());
            return;
        }

        assertEquals(beforeIncidents + 1, countIncidents());
        assertEquals(beforeNeighbors + 5, countNeighbors());
        Object[] saved = (Object[]) scalar("""
                SELECT id, predicted_cause, status, top_votes, total_neighbors, agreement_percentage,
                       api_p95_ms, sql_p95_ms, payment_p95_ms, db_wait_p95_ms, pool_used_pct, error_pct,
                       confirmed_cause, resolution_note, resolved_at
                FROM incidents WHERE application_name = 'step10-synthetic' ORDER BY id DESC LIMIT 1
                """);
        assertEquals(expectedCause, saved[1]);
        assertEquals("OPEN", saved[2]);
        assertEquals(body.path("topVotes").asInt(-1), ((Number) saved[3]).intValue());
        assertEquals(5, ((Number) saved[4]).intValue());
        assertEquals(body.path("agreementPercentage").asDouble(-1), ((Number) saved[5]).doubleValue(), 1e-9);
        double[] inputs = {api, sql, payment, waitMs, pool, error};
        for (int i = 0; i < inputs.length; i++) {
            assertEquals(inputs[i], ((Number) saved[i + 6]).doubleValue(), 1e-9);
        }
        assertNull(saved[12]);
        assertNull(saved[13]);
        assertNull(saved[14]);

        List<?> rows = em.createNativeQuery("""
                SELECT neighbor_rank, training_case_id, label, distance FROM incident_neighbors
                WHERE incident_id = ?1 ORDER BY neighbor_rank
                """).setParameter(1, saved[0]).getResultList();
        assertEquals(5, rows.size());
        assertEquals(5, body.path("neighbors").size());
        for (int i = 0; i < 5; i++) {
            Object[] row = (Object[]) rows.get(i);
            var neighbor = body.path("neighbors").path(i);
            assertEquals(i + 1, ((Number) row[0]).intValue());
            assertEquals(neighbor.path("caseId").asString(""), row[1]);
            assertEquals(neighbor.path("label").asString(""), row[2]);
            assertEquals(neighbor.path("distance").asDouble(-1), ((Number) row[3]).doubleValue(), 1e-9);
        }
    }

    private Object scalar(String query) {
        return em.createNativeQuery(query).getSingleResult();
    }

    private long countIncidents() {
        return ((Number) scalar("SELECT COUNT(*) FROM incidents")).longValue();
    }

    private long countNeighbors() {
        return ((Number) scalar("SELECT COUNT(*) FROM incident_neighbors")).longValue();
    }
}

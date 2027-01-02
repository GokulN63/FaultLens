package com.faultlensAI.faultlens.incident.service;

import com.faultlensAI.faultlens.ml.model.IncidentType;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/faultlens_test_db?sslMode=REQUIRED",
        "spring.datasource.username=${TEST_DB_USERNAME}",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=never",
        "spring.flyway.enabled=false",
        "spring.liquibase.enabled=false",
        "faultlens.monitored-application=step12-synthetic"
})
@ActiveProfiles("test")
@Transactional
class IncidentDetailMySqlTest {

    private final IncidentService service;
    private final EntityManager em;
    private final ObjectMapper mapper;
    private final MockMvc mvc;

    @Autowired
    IncidentDetailMySqlTest(IncidentService service, EntityManager em,
                            ObjectMapper mapper, WebApplicationContext context) {
        this.service = service;
        this.em = em;
        this.mapper = mapper;
        this.mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @BeforeEach
    void verifyDatabase() {
        assertTrue(TestTransaction.isActive());
        assertEquals("faultlens_test_db", em.createNativeQuery("SELECT DATABASE()").getSingleResult());
        assertEquals("faultlens_test@127.0.0.1", em.createNativeQuery("SELECT CURRENT_USER()").getSingleResult());
    }

    @Test
    @Transactional(readOnly = true)
    void missingIdReturns404() throws Exception {
        long id = Long.MAX_VALUE;
        while (exists(id)) {
            id--;
        }
        mvc.perform(get("/api/incidents/" + id).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Incident not found"))
                .andExpect(jsonPath("$.path").value("/api/incidents/" + id));
    }

    @Test
    void readsStoredEvidenceAndRollsBackFixture() throws Exception {
        // Reuse the Step 9 synthetic fixture. No prediction or dataset access in this request.
        var prediction = IncidentExamples.unanimous(IncidentType.PAYMENT_DELAY);
        Long id = service.saveIfRequired(IncidentExamples.sample(), prediction).orElseThrow();
        em.flush();
        em.clear();

        var response = mvc.perform(get("/api/incidents/" + id).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.predictedCause").value("PAYMENT_DELAY"))
                .andExpect(jsonPath("$.applicationName").value("step12-synthetic"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.votes.PAYMENT_DELAY").value(5))
                .andExpect(jsonPath("$.topVotes").value(5))
                .andExpect(jsonPath("$.agreementPercentage").value(100.0))
                .andReturn().getResponse();
        var body = mapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        assertEquals(id.longValue(), body.path("id").asLong(-1L));
        String[] keys = {"apiP95Ms", "sqlP95Ms", "paymentP95Ms", "dbWaitP95Ms", "poolUsedPct", "errorPct"};
        double[] original = {1500, 50, 1300, 10, 40, 5};
        for (int i = 0; i < keys.length; i++) {
            assertEquals(original[i], body.path(keys[i]).asDouble(-1), 1e-9);
        }
        assertEquals(5, body.path("neighbors").size());
        for (int i = 0; i < 5; i++) {
            var expected = prediction.neighbors().get(i);
            var actual = body.path("neighbors").path(i);
            assertEquals(i + 1, actual.path("rank").asInt(-1));
            assertEquals(expected.caseId(), actual.path("caseId").asString(""));
            assertEquals(expected.label().name(), actual.path("label").asString(""));
            assertEquals(expected.distance(), actual.path("distance").asDouble(-1), 1e-12);
        }

        TestTransaction.flagForRollback();
        TestTransaction.end();
        TestTransaction.start();
        assertFalse(exists(id));
        assertEquals(0L, ((Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM incident_neighbors WHERE incident_id = ?1")
                .setParameter(1, id).getSingleResult()).longValue());
    }

    private boolean exists(long id) {
        return ((Number) em.createNativeQuery("SELECT COUNT(*) FROM incidents WHERE id = ?1")
                .setParameter(1, id).getSingleResult()).longValue() > 0;
    }
}

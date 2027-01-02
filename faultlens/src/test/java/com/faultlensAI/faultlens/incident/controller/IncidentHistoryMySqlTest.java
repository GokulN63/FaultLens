package com.faultlensAI.faultlens.incident.controller;

import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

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
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@ActiveProfiles("test")
@Transactional(readOnly = true)
class IncidentHistoryMySqlTest {

    private final EntityManager em;
    private final ObjectMapper mapper;
    private final MockMvc mvc;

    @Autowired
    IncidentHistoryMySqlTest(EntityManager em, ObjectMapper mapper, WebApplicationContext context) {
        this.em = em;
        this.mapper = mapper;
        this.mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void matchesTheExistingMySqlHistoryInOneProjectionQuery() throws Exception {
        assertEquals("faultlens_test_db", em.createNativeQuery("SELECT DATABASE()").getSingleResult());
        assertEquals("faultlens_test@127.0.0.1", em.createNativeQuery("SELECT CURRENT_USER()").getSingleResult());

        // An independent SQL baseline. This test works even when the test database is empty.
        List<?> expected = em.createNativeQuery("""
                SELECT id, application_name, CAST(created_at AS CHAR), predicted_cause,
                       agreement_percentage, status
                FROM incidents ORDER BY created_at DESC, id DESC
                """).getResultList();
        var stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        assertTrue(stats.isStatisticsEnabled());
        long before = stats.getPrepareStatementCount();
        long loaded = stats.getEntityLoadCount();

        var response = mvc.perform(get("/api/incidents").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse();
        assertEquals(1L, stats.getPrepareStatementCount() - before, "Expected one history query");
        assertEquals(loaded, stats.getEntityLoadCount(), "History should load no JPA entities");

        var body = mapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        assertTrue(body.isArray());
        assertEquals(expected.size(), body.size());
        for (int i = 0; i < expected.size(); i++) {
            var actual = body.path(i);
            Object[] row = (Object[]) expected.get(i);
            assertEquals(6, actual.size());
            assertEquals(((Number) row[0]).longValue(), actual.path("id").asLong(-1L));
            assertEquals(row[1], actual.path("applicationName").asString(""));
            var utc = LocalDateTime.parse(row[2].toString().replace(' ', 'T')).toInstant(ZoneOffset.UTC);
            assertEquals(utc, Instant.parse(actual.path("createdAt").asString("")));
            assertEquals(row[3], actual.path("predictedCause").asString(""));
            assertEquals(((Number) row[4]).doubleValue(), actual.path("agreementPercentage").asDouble(-1), 1e-9);
            assertEquals(row[5], actual.path("status").asString(""));
        }
    }
}

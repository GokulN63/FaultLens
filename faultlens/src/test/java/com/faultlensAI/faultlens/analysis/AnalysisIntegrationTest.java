package com.faultlensAI.faultlens.analysis;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@org.springframework.context.annotation.Import(AnalysisHttpRollbackConfig.class)
class AnalysisIntegrationTest {

    private static final String PATH = "/api/analyze";
    private static final List<String> LABELS = List.of(
            "HEALTHY", "SLOW_SQL", "PAYMENT_DELAY", "POOL_SATURATION"
    );

    // Synthetic regression inputs from Day 4. No test.csv data is used.
    private static final String HEALTHY = metrics(221, 31, 155, 11, 41.3, 0.2);
    private static final String SQL = metrics(1176, 968, 108, 221, 92.7, 4.6);
    private static final String PAYMENT = metrics(1500, 50, 1300, 10, 40, 5);
    private static final String POOL = metrics(895, 402, 8, 626, 100, 5);
    private static final String SPLIT = metrics(700, 250, 300, 50, 80, 4);

    private final URI endpoint;
    private final ObjectMapper mapper;

    @Autowired
    AnalysisIntegrationTest(@LocalServerPort int port, ObjectMapper mapper) {
        this.endpoint = URI.create("http://127.0.0.1:" + port + PATH);
        this.mapper = mapper;
    }

    @BeforeAll
    static void checkTestDatabase(@Autowired DataSource dataSource) throws SQLException {
        // Read only. Refuse to send test requests if the active database or account is wrong.
        try (var connection = dataSource.getConnection();
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT DATABASE(), CURRENT_USER()")) {
            assertTrue(rows.next(), "MySQL returned no connection details");
            assertEquals("faultlens_test_db", rows.getString(1), "Wrong database");
            assertEquals("faultlens_test@127.0.0.1", rows.getString(2), "Wrong MySQL account");
        }
    }

    @Test
    void classifiesHealthyWindow() throws Exception {
        assertPrediction(HEALTHY, "HEALTHY", Map.of("HEALTHY", 5),
                List.of("train-233", "train-322", "train-049", "train-365", "train-033"),
                0.0808877317);
    }

    @Test
    void identifiesSlowSqlDespiteHighPoolUse() throws Exception {
        assertPrediction(SQL, "SLOW_SQL", Map.of("SLOW_SQL", 5),
                List.of("train-340", "train-229", "train-293", "train-249", "train-395"),
                0.6952308008);
    }

    @Test
    void reproducesThePaymentDelayCurlExample() throws Exception {
        assertPrediction(PAYMENT, "PAYMENT_DELAY", Map.of("PAYMENT_DELAY", 5),
                List.of("train-179", "train-373", "train-309", "train-147", "train-209"),
                0.4511353158);
    }

    @Test
    void acceptsFullPoolAndIdentifiesSaturation() throws Exception {
        assertPrediction(POOL, "POOL_SATURATION", Map.of("POOL_SATURATION", 5),
                List.of("train-138", "train-054", "train-007", "train-065", "train-018"),
                0.6337716055);
    }

    @Test
    void returnsReviewForTwoTwoOneSplit() throws Exception {
        assertPrediction(SPLIT, "REVIEW",
                Map.of("SLOW_SQL", 2, "PAYMENT_DELAY", 1, "POOL_SATURATION", 2),
                List.of("train-260", "train-263", "train-364", "train-162", "train-158"),
                0.8120075503);
    }

    @Test
    void preservesTwoFieldErrorsOverHttp() throws Exception {
        JsonNode body = post(metrics(-1500, 50, 1300, 10, 150, 5), 400);
        assertBadRequest(body, "Request validation failed");
        JsonNode errors = body.path("fieldErrors");
        assertEquals(2, errors.size());
        assertEquals("API response time must be zero or greater",
                errors.path("apiP95Ms").asString(""));
        assertEquals("Pool utilization cannot exceed 100",
                errors.path("poolUsedPct").asString(""));
    }

    @Test
    void rejectsQuotedNumberBeforePrediction() throws Exception {
        String input = """
                {"apiP95Ms":"1500","sqlP95Ms":50,"paymentP95Ms":1300,
                 "dbWaitP95Ms":10,"poolUsedPct":40,"errorPct":5}
                """;
        JsonNode body = post(input, 400);
        assertBadRequest(body, "Invalid or missing JSON request body");
        assertEquals(0, body.path("fieldErrors").size());
    }

    @Test
    void repeatingPaymentAfterAnotherRequestPreservesEvidence() throws Exception {
        JsonNode first = post(PAYMENT, 200);
        assertEquals("PAYMENT_DELAY", first.path("cause").asString(""));
        assertEquals("REVIEW", post(SPLIT, 200).path("cause").asString(""));
        JsonNode repeated = post(PAYMENT, 200);
        assertEquals(first, repeated, "Prediction or evidence changed across requests");
    }

    private JsonNode post(String input, int expectedStatus) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(input))
                .build();

        try (var client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .version(HttpClient.Version.HTTP_1_1)
                .build()) {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(expectedStatus, response.statusCode(), "POST " + PATH);
            String contentType = response.headers().firstValue("Content-Type").orElseThrow();
            assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(
                    MediaType.parseMediaType(contentType)), "Expected JSON");
            JsonNode body = mapper.readTree(response.body());
            assertTrue(body.isObject(), "Expected a JSON object");
            return body;
        }
    }

    private void assertPrediction(String input, String cause, Map<String, Integer> counts,
                                  List<String> orderedIds, double nearestDistance) throws Exception {
        JsonNode body = post(input, 200);
        assertEquals(cause, body.path("cause").asString(""));
        int topVotes = counts.values().stream().mapToInt(Integer::intValue).max().orElseThrow();
        assertEquals(topVotes, body.path("topVotes").asInt(-1));
        assertEquals(5, body.path("totalNeighbors").asInt(-1));
        assertEquals(topVotes * 100.0 / 5, body.path("agreementPercentage").asDouble(-1), 1e-9);

        JsonNode votes = body.path("votes");
        JsonNode neighbors = body.path("neighbors");
        assertTrue(votes.isObject());
        assertEquals(4, votes.size());
        assertTrue(neighbors.isArray());
        assertEquals(5, neighbors.size());

        double previous = 0.0;
        for (int i = 0; i < 5; i++) {
            JsonNode neighbor = neighbors.path(i);
            assertEquals(orderedIds.get(i), neighbor.path("caseId").asString(""), "Rank " + (i + 1));
            assertTrue(LABELS.contains(neighbor.path("label").asString("")), "Invalid neighbor label");
            assertTrue(neighbor.path("distance").isNumber());
            double distance = neighbor.path("distance").asDouble(-1);
            assertTrue(Double.isFinite(distance) && distance >= previous, "Invalid distance order");
            if (i == 0) {
                assertEquals(nearestDistance, distance, 1e-8, "Closest neighbor distance");
            }
            previous = distance;
        }

        for (String label : LABELS) {
            int expected = counts.getOrDefault(label, 0);
            assertEquals(expected, votes.path(label).asInt(-1), "Vote count for " + label);
            int observed = 0;
            for (int i = 0; i < 5; i++) {
                if (label.equals(neighbors.path(i).path("label").asString(""))) {
                    observed++;
                }
            }
            assertEquals(expected, observed, "Neighbor labels for " + label);
        }
    }

    private static void assertBadRequest(JsonNode body, String message) {
        assertEquals(400, body.path("status").asInt(-1));
        assertEquals("Bad Request", body.path("error").asString(""));
        assertEquals(message, body.path("message").asString(""));
        assertEquals(PATH, body.path("path").asString(""));
        assertTrue(body.path("fieldErrors").isObject());
        assertFalse(body.has("cause"));
        assertFalse(body.has("neighbors"));
        assertFalse(body.has("trace"));
    }

    private static String metrics(double api, double sql, double payment, double waitMs,
                                  double poolPct, double errorPct) {
        return """
                {"apiP95Ms":%s,"sqlP95Ms":%s,"paymentP95Ms":%s,
                 "dbWaitP95Ms":%s,"poolUsedPct":%s,"errorPct":%s}
                """.formatted(api, sql, payment, waitMs, poolPct, errorPct);
    }
}

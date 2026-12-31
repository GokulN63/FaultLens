package com.faultlensAI.faultlens.analysis.controller;

import com.faultlensAI.faultlens.analysis.dto.AnalyzeRequest;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse.NeighborResponse;
import com.faultlensAI.faultlens.analysis.service.AnalysisService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.faultlensAI.faultlens.ml.model.IncidentType.HEALTHY;
import static com.faultlensAI.faultlens.ml.model.IncidentType.PAYMENT_DELAY;
import static com.faultlensAI.faultlens.ml.model.IncidentType.POOL_SATURATION;
import static com.faultlensAI.faultlens.ml.model.IncidentType.SLOW_SQL;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnalysisController.class)
class AnalyzeRequestValidationTest {

    private static final String ENDPOINT = "/api/analyze";

    private final MockMvc mockMvc;

    @MockitoBean
    private AnalysisService analysisService;

    @Autowired
    AnalyzeRequestValidationTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    // Each parameterized test below runs once per measurement.
    static Stream<String> fields() {
        return Stream.of("apiP95Ms", "sqlP95Ms", "paymentP95Ms",
                "dbWaitP95Ms", "poolUsedPct", "errorPct");
    }

    @ParameterizedTest(name = "Missing {0}")
    @MethodSource("fields")
    void rejectsMissingField(String field) throws Exception {
        var values = validTokens();
        values.remove(field);
        expectFieldError(values, field);
    }

    @ParameterizedTest(name = "Explicit null for {0}")
    @MethodSource("fields")
    void rejectsNull(String field) throws Exception {
        var values = validTokens();
        values.put(field, "null");
        expectFieldError(values, field);
    }

    @ParameterizedTest(name = "Negative value for {0}")
    @MethodSource("fields")
    void rejectsNegativeValue(String field) throws Exception {
        var values = validTokens();
        values.put(field, "-0.1");
        expectFieldError(values, field);
    }

    @ParameterizedTest(name = "Quoted number for {0}")
    @MethodSource("fields")
    void rejectsQuotedNumbers(String field) throws Exception {
        // 42 is valid for every field. Only the quotation marks make it invalid.
        expectUnreadableNumber(field, "\"42\"");
    }

    @ParameterizedTest(name = "Numeric overflow for {0}")
    @MethodSource("fields")
    void rejectsOverflow(String field) throws Exception {
        expectUnreadableNumber(field, "1e400");
    }

    @ParameterizedTest(name = "Above 100 percent for {0}")
    @ValueSource(strings = {"poolUsedPct", "errorPct"})
    void rejectsPercentagesAboveOneHundred(String field) throws Exception {
        var values = validTokens();
        values.put(field, "100.1");
        expectFieldError(values, field);
    }

    @ParameterizedTest(name = "Invalid token {0}")
    @ValueSource(strings = {"\"abc\"", "true", "[]", "{}", "NaN", "Infinity", "-Infinity"})
    void rejectsNonNumericOrNonFiniteTokens(String token) throws Exception {
        expectUnreadableNumber("apiP95Ms", token);
    }

    @Test
    void reportsBothErrorsFromTheManualCurlExample() throws Exception {
        var values = validTokens();
        values.put("apiP95Ms", "-1500");
        values.put("poolUsedPct", "150");

        expectBadRequest(values)
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors", aMapWithSize(2)))
                .andExpect(jsonPath("$.fieldErrors.apiP95Ms")
                        .value("API response time must be zero or greater"))
                .andExpect(jsonPath("$.fieldErrors.poolUsedPct")
                        .value("Pool utilization cannot exceed 100"));
    }

    @Test
    void acceptsZeroForAllSixMeasurements() throws Exception {
        var values = validTokens();
        values.replaceAll((key, value) -> "0");
        expectAccepted(values, new AnalyzeRequest(0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
    }

    @Test
    void acceptsDecimalLatenciesAndOneHundredPercent() throws Exception {
        var values = validTokens();
        values.put("apiP95Ms", "1500.75");
        values.put("poolUsedPct", "100");
        values.put("errorPct", "100");
        expectAccepted(values, new AnalyzeRequest(1500.75, 50.0, 1300.0, 10.0, 100.0, 100.0));
    }

    private void expectFieldError(Map<String, String> values, String field) throws Exception {
        expectBadRequest(values)
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.fieldErrors", aMapWithSize(1)))
                .andExpect(jsonPath("$.fieldErrors." + field).isNotEmpty());
    }

    private void expectUnreadableNumber(String field, String token) throws Exception {
        var values = validTokens();
        values.put(field, token);
        expectBadRequest(values)
                .andExpect(jsonPath("$.message").value("Invalid or missing JSON request body"))
                .andExpect(jsonPath("$.fieldErrors", aMapWithSize(0)));
    }

    private ResultActions expectBadRequest(Map<String, String> values) throws Exception {
        ResultActions result = send(values);
        verifyNoInteractions(analysisService);
        return result.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.path").value(ENDPOINT))
                .andExpect(jsonPath("$.cause").doesNotExist())
                .andExpect(jsonPath("$.neighbors").doesNotExist());
    }

    private void expectAccepted(Map<String, String> values, AnalyzeRequest expected) throws Exception {
        // A fixed stub lets the controller return JSON. It makes no claim about the real model.
        var stub = new AnalyzeResponse(
                PAYMENT_DELAY, 5, 5, 100.0,
                Map.of(HEALTHY, 0, SLOW_SQL, 0, PAYMENT_DELAY, 5, POOL_SATURATION, 0),
                List.of(
                        new NeighborResponse("test-a", PAYMENT_DELAY, 0.1),
                        new NeighborResponse("test-b", PAYMENT_DELAY, 0.2),
                        new NeighborResponse("test-c", PAYMENT_DELAY, 0.3),
                        new NeighborResponse("test-d", PAYMENT_DELAY, 0.4),
                        new NeighborResponse("test-e", PAYMENT_DELAY, 0.5)
                )
        );
        when(analysisService.analyze(expected)).thenReturn(stub);
        send(values).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        verify(analysisService).analyze(expected);
        verifyNoMoreInteractions(analysisService);
    }

    private ResultActions send(Map<String, String> values) throws Exception {
        return mockMvc.perform(post(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(toJson(values)));
    }

    // Test-only raw JSON tokens preserve the difference between 42, "42", null and omission.
    // Use fixed test values only. Do not build production JSON this way.
    private static Map<String, String> validTokens() {
        var values = new LinkedHashMap<String, String>();
        values.put("apiP95Ms", "1500");
        values.put("sqlP95Ms", "50");
        values.put("paymentP95Ms", "1300");
        values.put("dbWaitP95Ms", "10");
        values.put("poolUsedPct", "40");
        values.put("errorPct", "5");
        return values;
    }

    private static String toJson(Map<String, String> values) {
        return values.entrySet().stream()
                .map(entry -> "\"" + entry.getKey() + "\":" + entry.getValue())
                .collect(Collectors.joining(",", "{", "}"));
    }
}

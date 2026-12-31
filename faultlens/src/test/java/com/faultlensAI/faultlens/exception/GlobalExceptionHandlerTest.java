package com.faultlensAI.faultlens.exception;

import com.faultlensAI.faultlens.analysis.controller.AnalysisController;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeRequest;
import com.faultlensAI.faultlens.analysis.service.AnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnalysisController.class)
class GlobalExceptionHandlerTest {

    private static final String ENDPOINT = "/api/analyze";
    private static final String INVALID_BODY = "Invalid or missing JSON request body";
    private static final String INTERNAL_MARKER = "private-test-detail-42";

    private static final String VALID_BODY = """
            {
              "apiP95Ms": 1500,
              "sqlP95Ms": 50,
              "paymentP95Ms": 1300,
              "dbWaitP95Ms": 10,
              "poolUsedPct": 40,
              "errorPct": 5
            }
            """;

    private final MockMvc mockMvc;

    @MockitoBean
    private AnalysisService analysisService;

    @Autowired
    GlobalExceptionHandlerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void emptyJsonBodyReturns400() throws Exception {
        ResultActions result = sendJson("");

        assertApiError(result, 400, "Bad Request", INVALID_BODY, ENDPOINT);
        verifyNoInteractions(analysisService);
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        // Deliberately omit the closing brace.
        ResultActions result = sendJson("{\"apiP95Ms\":1500");

        assertApiError(result, 400, "Bad Request", INVALID_BODY, ENDPOINT);
        verifyNoInteractions(analysisService);
    }

    @Test
    void unknownEndpointReturns404WithRequestedPath() throws Exception {
        String path = "/api/unknown";
        ResultActions result = mockMvc.perform(get(path).accept(MediaType.APPLICATION_JSON));

        assertApiError(result, 404, "Not Found", "Requested resource was not found", path);
        verifyNoInteractions(analysisService);
    }

    @Test
    void wrongMethodReturns405AndPreservesAllowHeader() throws Exception {
        ResultActions result = mockMvc.perform(get(ENDPOINT).accept(MediaType.APPLICATION_JSON));

        assertApiError(result, 405, "Method Not Allowed",
                "HTTP method is not allowed for this endpoint", ENDPOINT);
        result.andExpect(header().string(HttpHeaders.ALLOW, containsString("POST")));
        verifyNoInteractions(analysisService);
    }

    @Test
    void textPlainWithValidJsonReturns415() throws Exception {
        // Only the media type is wrong. The JSON itself is valid.
        ResultActions result = mockMvc.perform(post(ENDPOINT)
                .contentType(MediaType.TEXT_PLAIN)
                .accept(MediaType.APPLICATION_JSON)
                .content(VALID_BODY));

        assertApiError(result, 415, "Unsupported Media Type",
                "Unsupported request content type", ENDPOINT);
        verifyNoInteractions(analysisService);
    }

    @Test
    void unexpectedServiceFailureReturnsSafe500() throws Exception {
        assertInternalFailure(new IllegalStateException(INTERNAL_MARKER));
    }

    @Test
    void internalPredictionInvariantFailureIsNotAClientError() throws Exception {
        // A valid request reached the service. An inconsistent model result is a server fault.
        assertInternalFailure(new IllegalArgumentException(INTERNAL_MARKER));
    }

    private ResultActions sendJson(String body) throws Exception {
        return mockMvc.perform(post(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private void assertInternalFailure(RuntimeException failure) throws Exception {
        var request = new AnalyzeRequest(1500.0, 50.0, 1300.0, 10.0, 40.0, 5.0);
        when(analysisService.analyze(request)).thenThrow(failure);

        ResultActions result = sendJson(VALID_BODY);

        verify(analysisService).analyze(request);
        verifyNoMoreInteractions(analysisService);
        assertApiError(result, 500, "Internal Server Error",
                "An unexpected server error occurred", ENDPOINT);

        // Confirm the intended exception caused this response, not an unrelated failure.
        assertSame(failure, result.andReturn().getResolvedException());
        result.andExpect(content().string(not(containsString(INTERNAL_MARKER))))
                .andExpect(content().string(not(containsString(failure.getClass().getSimpleName()))));
    }

    private static void assertApiError(ResultActions result, int code, String reason,
                                       String message, String path) throws Exception {
        // Only the five public ApiError fields may appear. These cases have no field errors.
        result.andExpect(status().is(code))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", aMapWithSize(5)))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.error").value(reason))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.fieldErrors", aMapWithSize(0)))
                .andExpect(jsonPath("$.trace").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.exception").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.stackTrace").doesNotHaveJsonPath());
    }
}

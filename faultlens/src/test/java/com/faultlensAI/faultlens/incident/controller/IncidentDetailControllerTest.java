package com.faultlensAI.faultlens.incident.controller;

import com.faultlensAI.faultlens.incident.dto.IncidentDetailResponse;
import com.faultlensAI.faultlens.incident.dto.IncidentNeighborResponse;
import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.incident.service.IncidentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.faultlensAI.faultlens.ml.model.IncidentType.*;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(IncidentController.class)
class IncidentDetailControllerTest {

    private static final String PATH = "/api/incidents/";
    private final MockMvc mvc;

    @MockitoBean
    private IncidentService service;

    @Autowired
    IncidentDetailControllerTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    void reviewReturnsTheSavedMetricsVotesAndRankedEvidence() throws Exception {
        // Synthetic split vote. REVIEW is the saved outcome, never a neighbor label.
        var neighbors = List.of(
                new IncidentNeighborResponse(1, "train-260", POOL_SATURATION, 0.812008),
                new IncidentNeighborResponse(2, "train-263", SLOW_SQL, 0.836727),
                new IncidentNeighborResponse(3, "train-364", SLOW_SQL, 0.904438),
                new IncidentNeighborResponse(4, "train-162", POOL_SATURATION, 0.930681),
                new IncidentNeighborResponse(5, "train-158", PAYMENT_DELAY, 1.025834));
        var detail = new IncidentDetailResponse(7L, "local-demo",
                Instant.parse("2027-01-01T09:40:00Z"), IncidentStatus.OPEN,
                700, 250, 300, 50, 80, 4, REVIEW, 2, 5, new BigDecimal("40.00"),
                Map.of(HEALTHY, 0, SLOW_SQL, 2, PAYMENT_DELAY, 1, POOL_SATURATION, 2), neighbors);
        when(service.getDetail(7L)).thenReturn(Optional.of(detail));

        var result = fetch("7").andExpect(status().isOk())
                .andExpect(jsonPath("$", aMapWithSize(16)))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.applicationName").value("local-demo"))
                .andExpect(jsonPath("$.createdAt").value("2027-01-01T09:40:00Z"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.apiP95Ms").value(700.0))
                .andExpect(jsonPath("$.sqlP95Ms").value(250.0))
                .andExpect(jsonPath("$.paymentP95Ms").value(300.0))
                .andExpect(jsonPath("$.dbWaitP95Ms").value(50.0))
                .andExpect(jsonPath("$.poolUsedPct").value(80.0))
                .andExpect(jsonPath("$.errorPct").value(4.0))
                .andExpect(jsonPath("$.predictedCause").value("REVIEW"))
                .andExpect(jsonPath("$.topVotes").value(2))
                .andExpect(jsonPath("$.totalNeighbors").value(5))
                .andExpect(jsonPath("$.agreementPercentage").value(40.0))
                .andExpect(jsonPath("$.votes", aMapWithSize(4)))
                .andExpect(jsonPath("$.votes.HEALTHY").value(0))
                .andExpect(jsonPath("$.votes.PAYMENT_DELAY").value(1))
                .andExpect(jsonPath("$.votes.SLOW_SQL").value(2))
                .andExpect(jsonPath("$.votes.POOL_SATURATION").value(2))
                .andExpect(jsonPath("$.neighbors", hasSize(5)));
        for (int i = 0; i < 5; i++) {
            String key = "$.neighbors[" + i + "]";
            var n = neighbors.get(i);
            result.andExpect(jsonPath(key, aMapWithSize(4)))
                    .andExpect(jsonPath(key + ".rank").value(i + 1))
                    .andExpect(jsonPath(key + ".caseId").value(n.caseId()))
                    .andExpect(jsonPath(key + ".label").value(n.label().name()))
                    .andExpect(jsonPath(key + ".distance").value(n.distance()));
        }
        verify(service).getDetail(7L);
        verifyNoMoreInteractions(service);
    }

    @Test
    void unknownPositiveIdReturns404() throws Exception {
        when(service.getDetail(99L)).thenReturn(Optional.empty());
        checkError("99", 404, "Not Found", "Incident not found");
        verify(service).getDetail(99L);
        verifyNoMoreInteractions(service);
    }

    @Test
    void malformedZeroNegativeAndOverflowIdsReturn400BeforeLookup() throws Exception {
        for (String id : List.of("abc", "0", "-1", "1.5", "9223372036854775808")) {
            checkError(id, 400, "Bad Request", "Incident ID must be a positive integer");
        }
        verifyNoInteractions(service);
    }

    @Test
    void internalFailureStillReturnsSafe500() throws Exception {
        when(service.getDetail(12L)).thenThrow(new IllegalArgumentException("private-test-marker"));
        checkError("12", 500, "Internal Server Error", "An unexpected server error occurred");
        verify(service).getDetail(12L);
        verifyNoMoreInteractions(service);
    }

    private ResultActions fetch(String id) throws Exception {
        return mvc.perform(get(PATH + id).accept(MediaType.APPLICATION_JSON))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    private void checkError(String id, int code, String reason, String message) throws Exception {
        fetch(id).andExpect(status().is(code))
                .andExpect(jsonPath("$", aMapWithSize(5)))
                .andExpect(jsonPath("$.status").value(code))
                .andExpect(jsonPath("$.error").value(reason))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(PATH + id))
                .andExpect(jsonPath("$.fieldErrors", aMapWithSize(0)))
                .andExpect(content().string(not(containsString("private-test-marker"))));
    }
}

package com.faultlensAI.faultlens.incident.controller;

import com.faultlensAI.faultlens.incident.dto.IncidentSummaryResponse;
import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.incident.service.IncidentService;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(IncidentController.class)
class IncidentControllerTest {

    private static final String PATH = "/api/incidents";
    private final MockMvc mvc;

    @MockitoBean
    private IncidentService incidentService;

    @Autowired
    IncidentControllerTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @Test
    void emptyHistoryReturns200AndAnEmptyArray() throws Exception {
        when(incidentService.getHistory()).thenReturn(List.of());

        history().andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$", hasSize(0)));
        verifyOnlyHistory();
    }

    @Test
    void sendsOnlySummaryFieldsInTheOrderGivenByTheService() throws Exception {
        // Synthetic data. A lower ID can be newer because creation time takes priority.
        var newest = new IncidentSummaryResponse(7L, "local-demo",
                Instant.parse("2027-01-01T09:40:00Z"), IncidentType.REVIEW,
                new BigDecimal("40.00"), IncidentStatus.OPEN);
        var older = new IncidentSummaryResponse(9L, "local-demo",
                Instant.parse("2027-01-01T09:35:00Z"), IncidentType.PAYMENT_DELAY,
                new BigDecimal("100.00"), IncidentStatus.RESOLVED);
        when(incidentService.getHistory()).thenReturn(List.of(newest, older));

        history().andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0]", aMapWithSize(6)))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].applicationName").value("local-demo"))
                .andExpect(jsonPath("$[0].createdAt").value("2027-01-01T09:40:00Z"))
                .andExpect(jsonPath("$[0].predictedCause").value("REVIEW"))
                .andExpect(jsonPath("$[0].agreementPercentage").value(40.0))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[1]", aMapWithSize(6)))
                .andExpect(jsonPath("$[1].id").value(9))
                .andExpect(jsonPath("$[1].predictedCause").value("PAYMENT_DELAY"))
                .andExpect(jsonPath("$[1].status").value("RESOLVED"))
                .andExpect(jsonPath("$[0].neighbors").doesNotExist())
                .andExpect(jsonPath("$[0].votes").doesNotExist());
        verifyOnlyHistory();
    }

    @Test
    void databaseFailureReturnsTheExistingSafeErrorInsteadOfAnEmptyHistory() throws Exception {
        var error = new DataAccessResourceFailureException("synthetic-private-marker");
        when(incidentService.getHistory()).thenThrow(error);

        history().andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.path").value(PATH))
                .andExpect(jsonPath("$.message").value("An unexpected server error occurred"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("synthetic-private-marker"))));
        verifyOnlyHistory();
    }

    private ResultActions history() throws Exception {
        return mvc.perform(get(PATH).accept(MediaType.APPLICATION_JSON))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    private void verifyOnlyHistory() {
        verify(incidentService).getHistory();
        verifyNoMoreInteractions(incidentService);
    }
}

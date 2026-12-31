package com.faultlensAI.faultlens.analysis.controller;

import com.faultlensAI.faultlens.analysis.dto.AnalyzeRequest;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse.NeighborResponse;
import com.faultlensAI.faultlens.analysis.service.AnalysisService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;

import static com.faultlensAI.faultlens.ml.model.IncidentType.HEALTHY;
import static com.faultlensAI.faultlens.ml.model.IncidentType.PAYMENT_DELAY;
import static com.faultlensAI.faultlens.ml.model.IncidentType.POOL_SATURATION;
import static com.faultlensAI.faultlens.ml.model.IncidentType.REVIEW;
import static com.faultlensAI.faultlens.ml.model.IncidentType.SLOW_SQL;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.status;

@WebMvcTest(AnalysisController.class)
class AnalysisControllerTest {

    private final MockMvc mockMvc;

    @MockitoBean
    private AnalysisService analysisService;

    @Autowired
    AnalysisControllerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void returnsPaymentDelayWithFiveNeighbors() throws Exception {

        // Arrange
        var request = new AnalyzeRequest(
                1500.0,
                50.0,
                1300.0,
                10.0,
                40.0,
                5.0
        );

        var response = new AnalyzeResponse(
                PAYMENT_DELAY,
                5,
                5,
                100.0,
                Map.of(
                        HEALTHY, 0,
                        SLOW_SQL, 0,
                        PAYMENT_DELAY, 5,
                        POOL_SATURATION, 0
                ),
                List.of(
                        new NeighborResponse(
                                "train-179", PAYMENT_DELAY, 0.451135
                        ),
                        new NeighborResponse(
                                "train-373", PAYMENT_DELAY, 0.652562
                        ),
                        new NeighborResponse(
                                "train-309", PAYMENT_DELAY, 0.748906
                        ),
                        new NeighborResponse(
                                "train-147", PAYMENT_DELAY, 1.043719
                        ),
                        new NeighborResponse(
                                "train-209", PAYMENT_DELAY, 1.045857
                        )
                )
        );

        when(analysisService.analyze(request))
                .thenReturn(response);

        // Act
        ResultActions result = postAnalysis("""
                {
                  "apiP95Ms": 1500,
                  "sqlP95Ms": 50,
                  "paymentP95Ms": 1300,
                  "dbWaitP95Ms": 10,
                  "poolUsedPct": 40,
                  "errorPct": 5
                }
                """);

        // Assert
        verify(analysisService).analyze(request);

        verifyNoMoreInteractions(analysisService);

        result.andExpect(status().isOk())

                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))

                .andExpect(jsonPath("$.cause")
                        .value("PAYMENT_DELAY"))

                .andExpect(jsonPath("$.topVotes")
                        .value(5))

                .andExpect(jsonPath("$.totalNeighbors")
                        .value(5))

                .andExpect(jsonPath("$.agreementPercentage")
                        .value(100.0))

                .andExpect(jsonPath("$.votes.PAYMENT_DELAY")
                        .value(5))

                .andExpect(jsonPath("$.votes.SLOW_SQL")
                        .value(0))

                .andExpect(jsonPath("$.votes.POOL_SATURATION")
                        .value(0))

                .andExpect(jsonPath("$.votes.HEALTHY")
                        .value(0))

                .andExpect(jsonPath("$.predictedType")
                        .doesNotExist())

                .andExpect(jsonPath("$.highestVoteCount")
                        .doesNotExist());

        assertNeighbors(result, response.neighbors());
    }

    @Test
    void returnsHttp200ForReviewWithSplitVotes() throws Exception {

        // Arrange
        var request = new AnalyzeRequest(
                700.0,
                250.0,
                300.0,
                50.0,
                80.0,
                4.0
        );

        // Synthetic test fixture with no majority
        var response = new AnalyzeResponse(
                REVIEW,
                2,
                5,
                40.0,
                Map.of(
                        HEALTHY, 0,
                        SLOW_SQL, 2,
                        PAYMENT_DELAY, 1,
                        POOL_SATURATION, 2
                ),
                List.of(
                        new NeighborResponse(
                                "train-260", POOL_SATURATION, 0.812008
                        ),
                        new NeighborResponse(
                                "train-263", SLOW_SQL, 0.836727
                        ),
                        new NeighborResponse(
                                "train-364", SLOW_SQL, 0.904438
                        ),
                        new NeighborResponse(
                                "train-162", POOL_SATURATION, 0.930681
                        ),
                        new NeighborResponse(
                                "train-158", PAYMENT_DELAY, 1.025834
                        )
                )
        );

        when(analysisService.analyze(request))
                .thenReturn(response);

        // Act
        ResultActions result = postAnalysis("""
                {
                  "apiP95Ms": 700,
                  "sqlP95Ms": 250,
                  "paymentP95Ms": 300,
                  "dbWaitP95Ms": 50,
                  "poolUsedPct": 80,
                  "errorPct": 4
                }
                """);

        // Assert
        verify(analysisService).analyze(request);

        verifyNoMoreInteractions(analysisService);

        result.andExpect(status().isOk())

                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))

                .andExpect(jsonPath("$.cause")
                        .value("REVIEW"))

                .andExpect(jsonPath("$.topVotes")
                        .value(2))

                .andExpect(jsonPath("$.totalNeighbors")
                        .value(5))

                .andExpect(jsonPath("$.agreementPercentage")
                        .value(40.0))

                .andExpect(jsonPath("$.votes.SLOW_SQL")
                        .value(2))

                .andExpect(jsonPath("$.votes.POOL_SATURATION")
                        .value(2))

                .andExpect(jsonPath("$.votes.PAYMENT_DELAY")
                        .value(1))

                .andExpect(jsonPath("$.votes.HEALTHY")
                        .value(0))

                .andExpect(jsonPath("$.votes.REVIEW")
                        .doesNotExist());

        assertNeighbors(result, response.neighbors());
    }

    // Common method to send POST requests
    private ResultActions postAnalysis(String body)
            throws Exception {

        return mockMvc.perform(
                post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content(body)
        );
    }

    // Verify all five nearest neighbors
    private static void assertNeighbors(
            ResultActions result,
            List<NeighborResponse> expected
    ) throws Exception {

        result.andExpect(jsonPath("$.neighbors").isArray())
                .andExpect(jsonPath("$.neighbors.length()")
                        .value(5));

        for (int i = 0; i < expected.size(); i++) {

            NeighborResponse neighbor = expected.get(i);

            String path = "$.neighbors[" + i + "]";

            result.andExpect(jsonPath(path + ".caseId")
                            .value(neighbor.caseId()))

                    .andExpect(jsonPath(path + ".label")
                            .value(neighbor.label().name()))

                    .andExpect(jsonPath(path + ".distance")
                            .value(neighbor.distance()));
        }
    }
}
package com.faultlensAI.faultlens.analysis.service;

import com.faultlensAI.faultlens.incident.service.IncidentService;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import org.springframework.dao.DataAccessResourceFailureException;
import java.util.stream.IntStream;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verifyNoInteractions;

import com.faultlensAI.faultlens.analysis.dto.AnalyzeRequest;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse.NeighborResponse;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import com.faultlensAI.faultlens.ml.service.PredictionService;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.faultlensAI.faultlens.ml.model.IncidentType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AnalysisServiceTest {

    private final PredictionService predictionService =
            mock(PredictionService.class);

    private final IncidentService incidentService = mock(IncidentService.class);
    private final AnalysisService service = new AnalysisService(predictionService, incidentService);

    // Test 1 - Successful payment delay prediction
    @Test
    void mapsAllSixMetricsAndReturnsPaymentDelayEvidence() {

        // Arrange
        var request = new AnalyzeRequest(
                1500.0, 50.0, 1300.0,
                10.0, 40.0, 5.0
        );

        var expectedSample = new MetricSample(
                1500, 50, 1300, 10, 40, 5
        );

        var neighbors = List.of(
                new Neighbor("train-179", PAYMENT_DELAY, 0.451135),
                new Neighbor("train-373", PAYMENT_DELAY, 0.652562),
                new Neighbor("train-309", PAYMENT_DELAY, 0.748906),
                new Neighbor("train-147", PAYMENT_DELAY, 1.043719),
                new Neighbor("train-209", PAYMENT_DELAY, 1.045857)
        );

        var votes = Map.of(
                HEALTHY, 0,
                SLOW_SQL, 0,
                PAYMENT_DELAY, 5,
                POOL_SATURATION, 0
        );

        var result = new PredictionResult(
                PAYMENT_DELAY,
                5,
                5,
                100.0,
                neighbors,
                votes
        );

        when(predictionService.predict(any(MetricSample.class)))
                .thenReturn(result);

        // Act
        AnalyzeResponse response = service.analyze(request);

        // Assert
        verify(predictionService).predict(expectedSample);
        verifyNoMoreInteractions(predictionService);

        verify(incidentService).saveIfRequired(eq(expectedSample), same(result));
        verifyNoMoreInteractions(incidentService);
        assertEquals(PAYMENT_DELAY, response.cause());
        assertEquals(5, response.topVotes());
        assertEquals(5, response.totalNeighbors());

        assertEquals(
                100.0,
                response.agreementPercentage(),
                1e-9
        );

        assertEquals(votes, response.votes());

        assertEvidence(neighbors, response);
    }

    // Test 2 - REVIEW prediction
    @Test
    void preservesReviewWhenVotesAreSplitTwoTwoOne() {

        var request = new AnalyzeRequest(
                700.0, 250.0, 300.0,
                50.0, 80.0, 4.0
        );

        var expectedSample = new MetricSample(
                700, 250, 300, 50, 80, 4
        );

        var neighbors = List.of(
                new Neighbor("train-260", POOL_SATURATION, 0.812008),
                new Neighbor("train-263", SLOW_SQL, 0.836727),
                new Neighbor("train-364", SLOW_SQL, 0.904438),
                new Neighbor("train-162", POOL_SATURATION, 0.930681),
                new Neighbor("train-158", PAYMENT_DELAY, 1.025834)
        );

        var votes = Map.of(
                HEALTHY, 0,
                SLOW_SQL, 2,
                PAYMENT_DELAY, 1,
                POOL_SATURATION, 2
        );

        var result = new PredictionResult(
                REVIEW,
                2,
                5,
                40.0,
                neighbors,
                votes
        );

        when(predictionService.predict(any(MetricSample.class)))
                .thenReturn(result);

        AnalyzeResponse response = service.analyze(request);

        verify(predictionService).predict(expectedSample);
        verifyNoMoreInteractions(predictionService);

        verify(incidentService).saveIfRequired(eq(expectedSample), same(result));
        verifyNoMoreInteractions(incidentService);
        assertEquals(REVIEW, response.cause());
        assertEquals(2, response.topVotes());
        assertEquals(5, response.totalNeighbors());

        assertEquals(
                40.0,
                response.agreementPercentage(),
                1e-9
        );

        assertEquals(votes, response.votes());

        assertEvidence(neighbors, response);
    }

    // Test 3 - Unexpected prediction failure
    @Test
    void propagatesPredictionFailureToTheCaller() {

        var request = new AnalyzeRequest(
                221.0, 31.0, 155.0,
                11.0, 41.3, 0.2
        );

        var expectedSample = new MetricSample(
                221, 31, 155, 11, 41.3, 0.2
        );

        var failure = new IllegalStateException(
                "Simulated prediction failure"
        );

        when(predictionService.predict(expectedSample))
                .thenThrow(failure);

        IllegalStateException actual = assertThrows(
                IllegalStateException.class,
                () -> service.analyze(request)
        );

        assertSame(failure, actual);
        verifyNoInteractions(incidentService);

        verify(predictionService).predict(expectedSample);
        verifyNoMoreInteractions(predictionService);
    }

    // Verify all five nearest neighbors
    @Test
    void healthyDoesNotEnterThePersistenceService() {
        var request = new AnalyzeRequest(221.0, 31.0, 155.0, 11.0, 41.3, 0.2);
        var sample = new MetricSample(221, 31, 155, 11, 41.3, 0.2);
        var result = unanimousPrediction(HEALTHY);
        when(predictionService.predict(sample)).thenReturn(result);

        assertEquals(HEALTHY, service.analyze(request).cause());

        verify(predictionService).predict(sample);
        verifyNoMoreInteractions(predictionService);
        verifyNoInteractions(incidentService);
    }

    @Test
    void propagatesPersistenceFailureWithoutPredictingTwice() {
        var request = new AnalyzeRequest(1500.0, 50.0, 1300.0, 10.0, 40.0, 5.0);
        var sample = new MetricSample(1500, 50, 1300, 10, 40, 5);
        var result = unanimousPrediction(PAYMENT_DELAY);
        var failure = new DataAccessResourceFailureException("Simulated write failure");
        when(predictionService.predict(sample)).thenReturn(result);
        when(incidentService.saveIfRequired(sample, result)).thenThrow(failure);

        assertSame(failure, assertThrows(DataAccessResourceFailureException.class,
                () -> service.analyze(request)));

        verify(predictionService).predict(sample);
        verify(incidentService).saveIfRequired(sample, result);
        verifyNoMoreInteractions(predictionService, incidentService);
    }

    // Synthetic unit-test evidence. No classifier or dataset access.
    private static PredictionResult unanimousPrediction(IncidentType type) {
        var neighbors = IntStream.rangeClosed(1, 5)
                .mapToObj(rank -> new Neighbor("train-00" + rank, type, rank / 10.0))
                .toList();
        return new PredictionResult(type, 5, 5, 100.0, neighbors,
                Map.of(HEALTHY, type == HEALTHY ? 5 : 0, PAYMENT_DELAY, type == PAYMENT_DELAY ? 5 : 0,
                        SLOW_SQL, 0, POOL_SATURATION, 0));
    }

    private static void assertEvidence(
            List<Neighbor> expected,
            AnalyzeResponse response) {

        assertEquals(
                expected.size(),
                response.neighbors().size()
        );

        for (int i = 0; i < expected.size(); i++) {

            Neighbor source = expected.get(i);

            NeighborResponse actual =
                    response.neighbors().get(i);

            assertEquals(
                    source.caseId(),
                    actual.caseId()
            );

            assertEquals(
                    source.label(),
                    actual.label()
            );

            assertEquals(
                    source.distance(),
                    actual.distance(),
                    1e-9
            );
        }
    }
}
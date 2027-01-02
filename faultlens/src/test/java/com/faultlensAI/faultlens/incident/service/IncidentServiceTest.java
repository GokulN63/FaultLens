package com.faultlensAI.faultlens.incident.service;

import com.faultlensAI.faultlens.incident.entity.Incident;
import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.incident.repository.IncidentRepository;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.faultlensAI.faultlens.ml.model.IncidentType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IncidentServiceTest {

    private final IncidentRepository repository = mock(IncidentRepository.class);
    private final IncidentService service = new IncidentService(repository, "local-demo");

    @Test
    void healthySkipsTheRepository() {
        assertTrue(service.saveIfRequired(IncidentExamples.sample(),
                IncidentExamples.unanimous(HEALTHY)).isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void eachFaultSavesOnceWithTheOriginalMeasurementsAndEvidence() {
        simulateGeneratedId();
        for (IncidentType type : List.of(PAYMENT_DELAY, SLOW_SQL, POOL_SATURATION)) {
            var prediction = IncidentExamples.unanimous(type);
            assertEquals(Optional.of(41L), service.saveIfRequired(IncidentExamples.sample(), prediction));
            var captor = ArgumentCaptor.forClass(Incident.class);
            verify(repository, times(1)).save(captor.capture());
            var incident = captor.getValue();
            assertEquals(IncidentStatus.OPEN, incident.getStatus());
            assertEquals("local-demo", incident.getApplicationName());
            assertEquals(type, incident.getPredictedCause());
            assertEquals(IncidentExamples.sample(), new MetricSample(
                    incident.getApiP95Ms(), incident.getSqlP95Ms(), incident.getPaymentP95Ms(),
                    incident.getDbWaitP95Ms(), incident.getPoolUsedPct(), incident.getErrorPct()));
            var evidence = incident.getNeighbors();
            assertEquals(5, evidence.size());
            for (int i = 0; i < evidence.size(); i++) {
                var row = evidence.get(i);
                assertSame(incident, row.getIncident());
                assertEquals(i + 1, row.getNeighborRank());
                var expected = prediction.neighbors().get(i);
                assertEquals(expected.caseId(), row.getTrainingCaseId());
                assertEquals(expected.label(), row.getLabel());
                assertEquals(expected.distance(), row.getDistance());
            }
            verifyNoMoreInteractions(repository);
            clearInvocations(repository);
        }
    }

    @Test
    void splitVoteOpensAReviewAndReconstructsAllFourVoteKeys() {
        simulateGeneratedId();
        var prediction = IncidentExamples.review();
        var sample = new MetricSample(700, 250, 300, 50, 80, 4);
        assertEquals(Optional.of(41L), service.saveIfRequired(sample, prediction));
        var captor = ArgumentCaptor.forClass(Incident.class);
        verify(repository).save(captor.capture());
        when(repository.findWithNeighborsById(41L)).thenReturn(Optional.of(captor.getValue()));
        var detail = service.getDetail(41L).orElseThrow();
        assertEquals(IncidentStatus.OPEN, detail.status());
        assertEquals(REVIEW, detail.predictedCause());
        assertEquals(2, detail.topVotes());
        assertEquals(5, detail.totalNeighbors());
        assertEquals(new BigDecimal("40.00"), detail.agreementPercentage());
        assertEquals(prediction.votes(), detail.votes());
        assertFalse(detail.votes().containsKey(REVIEW));
        assertEquals(5, detail.neighbors().size());
        assertEquals("train-260", detail.neighbors().getFirst().caseId());
        assertEquals(5, detail.neighbors().getLast().rank());
        assertThrows(UnsupportedOperationException.class, () -> detail.neighbors().clear());
        assertThrows(UnsupportedOperationException.class, () -> detail.votes().clear());
    }

    @Test
    void databaseErrorPropagatesInsteadOfLookingLikeAHealthyResult() {
        var failure = new DataAccessResourceFailureException("Simulated database failure");
        when(repository.save(any(Incident.class))).thenThrow(failure);
        var actual = assertThrows(DataAccessResourceFailureException.class,
                () -> service.saveIfRequired(IncidentExamples.sample(),
                        IncidentExamples.unanimous(PAYMENT_DELAY)));
        assertSame(failure, actual);
        verify(repository, times(1)).save(any(Incident.class));
    }

    @Test
    void missingGeneratedIdIsAnError() {
        when(repository.save(any(Incident.class))).thenAnswer(call -> call.getArgument(0, Incident.class));
        assertThrows(IllegalStateException.class, () -> service.saveIfRequired(
                IncidentExamples.sample(), IncidentExamples.unanimous(PAYMENT_DELAY)));
    }

    @Test
    void emptyHistoryAndMissingIdHaveDistinctResults() {
        when(repository.findHistory()).thenReturn(List.of());
        when(repository.findWithNeighborsById(99L)).thenReturn(Optional.empty());
        assertEquals(List.of(), service.getHistory());
        assertTrue(service.getDetail(99L).isEmpty());
    }

    @Test
    void historyKeepsRepositoryOrderAndConvertsUtcWithoutLoadingDetails() {
        LocalDateTime timestamp = LocalDateTime.of(2026, 12, 31, 7, 30, 0, 123456000);
        var rows = List.of(row(12L, timestamp), row(11L, timestamp));
        when(repository.findHistory()).thenReturn(rows);
        var history = service.getHistory();
        assertEquals(2, history.size());
        assertEquals(Long.valueOf(12L), history.getFirst().id());
        assertEquals(Long.valueOf(11L), history.getLast().id());
        assertEquals("local-demo", history.getFirst().applicationName());
        assertEquals(PAYMENT_DELAY, history.getFirst().predictedCause());
        assertEquals(IncidentStatus.OPEN, history.getFirst().status());
        assertEquals(new BigDecimal("100.00"), history.getFirst().agreementPercentage());
        assertEquals(timestamp.toInstant(ZoneOffset.UTC), history.getFirst().createdAt());
        verify(repository).findHistory();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void invalidIdIsRejectedBeforeLookup() {
        assertThrows(IllegalArgumentException.class, () -> service.getDetail(0L));
        assertThrows(IllegalArgumentException.class, () -> service.getDetail(-1L));
        verifyNoInteractions(repository);
    }

    @Test
    void incompleteEvidenceIsNotReturnedAsACompleteDetail() {
        Incident incomplete = mock(Incident.class);
        when(incomplete.getTotalNeighbors()).thenReturn(5);
        when(incomplete.getNeighbors()).thenReturn(List.of());
        when(repository.findWithNeighborsById(42L)).thenReturn(Optional.of(incomplete));
        assertThrows(IllegalStateException.class, () -> service.getDetail(42L));
    }

    private void simulateGeneratedId() {
        when(repository.save(any(Incident.class))).thenAnswer(call -> {
            Incident incident = call.getArgument(0, Incident.class);
            ReflectionTestUtils.setField(incident, "id", 41L);
            return incident;
        });
    }

    private static IncidentRepository.HistoryRow row(long id, LocalDateTime timestamp) {
        var row = mock(IncidentRepository.HistoryRow.class);
        when(row.getId()).thenReturn(id);
        when(row.getCreatedAtUtc()).thenReturn(timestamp);
        when(row.getApplicationName()).thenReturn("local-demo");
        when(row.getPredictedCause()).thenReturn(PAYMENT_DELAY);
        when(row.getStatus()).thenReturn(IncidentStatus.OPEN);
        when(row.getAgreementPercentage()).thenReturn(new BigDecimal("100.00"));
        return row;
    }
}

// Test-only predictions. No inference is performed in these tests.
final class IncidentExamples {
    private IncidentExamples() {}

    static MetricSample sample() {
        return new MetricSample(1500, 50, 1300, 10, 40, 5);
    }

    static PredictionResult unanimous(IncidentType type) {
        // PAYMENT_DELAY uses the supplied example. Other categories are synthetic fixtures.
        return new PredictionResult(type, 5, 5, 100.0, List.of(
                new Neighbor("train-179", type, 0.4511353157924591),
                new Neighbor("train-373", type, 0.6525620256985344),
                new Neighbor("train-309", type, 0.7489060743763436),
                new Neighbor("train-147", type, 1.0437191086314546),
                new Neighbor("train-209", type, 1.0458570511567118)
        ), Map.of(HEALTHY, type == HEALTHY ? 5 : 0, SLOW_SQL, type == SLOW_SQL ? 5 : 0,
                PAYMENT_DELAY, type == PAYMENT_DELAY ? 5 : 0, POOL_SATURATION, type == POOL_SATURATION ? 5 : 0));
    }

    static PredictionResult review() {
        return new PredictionResult(REVIEW, 2, 5, 40.0, List.of(
                new Neighbor("train-260", POOL_SATURATION, 0.812008),
                new Neighbor("train-263", SLOW_SQL, 0.836727),
                new Neighbor("train-364", SLOW_SQL, 0.904438),
                new Neighbor("train-162", POOL_SATURATION, 0.930681),
                new Neighbor("train-158", PAYMENT_DELAY, 1.025834)
        ), Map.of(HEALTHY, 0, SLOW_SQL, 2, PAYMENT_DELAY, 1, POOL_SATURATION, 2));
    }
}

package com.faultlensAI.faultlens.incident.entity;

import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.faultlensAI.faultlens.ml.model.IncidentType.*;
import static org.junit.jupiter.api.Assertions.*;

class IncidentTest {

    private static final MetricSample SAMPLE = new MetricSample(1500, 50, 1300, 10, 40, 5);

    // Fixed examples for entity tests. No classifier, training file, Spring context or database.
    private static PredictionResult unanimous(IncidentType cause) {
        var neighbors = List.of(
                new Neighbor("train-179", cause, 0.4511353157924591),
                new Neighbor("train-373", cause, 0.6525620256985344),
                new Neighbor("train-309", cause, 0.7489060743763436),
                new Neighbor("train-147", cause, 1.0437191086314546),
                new Neighbor("train-209", cause, 1.0458570511567118)
        );
        var votes = Map.of(HEALTHY, cause == HEALTHY ? 5 : 0, SLOW_SQL, 0,
                PAYMENT_DELAY, cause == PAYMENT_DELAY ? 5 : 0, POOL_SATURATION, 0);
        return new PredictionResult(cause, 5, 5, 100.0, neighbors, votes);
    }

    @Test
    void opensAnIncidentWithTheOriginalMeasurementsAndNoFeedback() {
        Incident incident = Incident.open("local-demo", SAMPLE, unanimous(PAYMENT_DELAY));
        assertNull(incident.getId());
        assertEquals("local-demo", incident.getApplicationName());
        assertEquals(IncidentStatus.OPEN, incident.getStatus());
        assertEquals(PAYMENT_DELAY, incident.getPredictedCause());
        assertEquals(5, incident.getTopVotes());
        assertEquals(5, incident.getTotalNeighbors());
        assertEquals(new BigDecimal("100.00"), incident.getAgreementPercentage());
        assertEquals(1500.0, incident.getApiP95Ms());
        assertEquals(50.0, incident.getSqlP95Ms());
        assertEquals(1300.0, incident.getPaymentP95Ms());
        assertEquals(10.0, incident.getDbWaitP95Ms());
        assertEquals(40.0, incident.getPoolUsedPct());
        assertEquals(5.0, incident.getErrorPct());
        assertNull(incident.getRuleResult());
        assertNull(incident.getSuggestedCheck());
        assertNull(incident.getConfirmedCause());
        assertNull(incident.getResolutionNote());
        assertNull(incident.getResolvedAt());
    }

    @Test
    void keepsEveryRankAndDistanceAndLinksBothSides() {
        var result = unanimous(PAYMENT_DELAY);
        Incident incident = Incident.open("local-demo", SAMPLE, result);
        var rows = incident.getNeighbors();
        assertEquals(5, rows.size());
        for (int i = 0; i < rows.size(); i++) {
            Neighbor original = result.neighbors().get(i);
            IncidentNeighbor row = rows.get(i);
            assertSame(incident, row.getIncident());
            assertEquals(i + 1, row.getNeighborRank());
            assertEquals(original.caseId(), row.getTrainingCaseId());
            assertEquals(original.label(), row.getLabel());
            assertEquals(original.distance(), row.getDistance());
        }
        assertThrows(UnsupportedOperationException.class, rows::clear);
    }

    @Test
    void preservesReviewForAnIllustrativeTwoTwoOneSplit() {
        var result = new PredictionResult(REVIEW, 2, 5, 40.0, List.of(
                new Neighbor("train-260", POOL_SATURATION, 0.812008),
                new Neighbor("train-263", SLOW_SQL, 0.836727),
                new Neighbor("train-364", SLOW_SQL, 0.904438),
                new Neighbor("train-162", POOL_SATURATION, 0.930681),
                new Neighbor("train-158", PAYMENT_DELAY, 1.025834)
        ), Map.of(HEALTHY, 0, SLOW_SQL, 2, PAYMENT_DELAY, 1, POOL_SATURATION, 2));
        var incident = Incident.open("local-demo", new MetricSample(700, 250, 300, 50, 80, 4), result);
        assertEquals(REVIEW, incident.getPredictedCause());
        assertEquals(IncidentStatus.OPEN, incident.getStatus());
        assertEquals(2, incident.getTopVotes());
        assertEquals(new BigDecimal("40.00"), incident.getAgreementPercentage());
        assertEquals(5, incident.getNeighbors().size());
    }

    @Test
    void guardsAgainstAccidentallyOpeningAHealthyIncident() {
        var healthy = unanimous(HEALTHY);
        assertThrows(IllegalArgumentException.class, () -> Incident.open("local-demo", SAMPLE, healthy));
    }

    @Test
    void creationCallbackSetsMicrosecondPrecisionOnlyOnce() {
        var incident = Incident.open("local-demo", SAMPLE, unanimous(PAYMENT_DELAY));
        incident.assignCreationTime();
        var first = incident.getCreatedAt();
        assertNotNull(first);
        assertEquals(0, first.getNano() % 1000);
        incident.assignCreationTime();
        assertEquals(first, incident.getCreatedAt());
    }
}

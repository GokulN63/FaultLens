package com.faultlensAI.faultlens.ml.classifier;

import com.faultlensAI.faultlens.ml.dataset.DatasetLoader.LabeledSample;
import com.faultlensAI.faultlens.ml.dataset.DatasetValidator;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.faultlensAI.faultlens.ml.model.IncidentType.HEALTHY;
import static com.faultlensAI.faultlens.ml.model.IncidentType.PAYMENT_DELAY;
import static com.faultlensAI.faultlens.ml.model.IncidentType.REVIEW;
import static com.faultlensAI.faultlens.ml.model.IncidentType.SLOW_SQL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KnnClassifierTest {

    // Synthetic cases isolate voting. Only API latency varies.
    private static MetricSample metrics(int apiMs) {
        return new MetricSample(apiMs, 1, 1, 1, 1, 1);
    }

    private static LabeledSample row(String id, int apiMs, IncidentType label) {
        return new LabeledSample(id, metrics(apiMs), label);
    }

    private static final List<LabeledSample> TRAINING = List.of(
            row("D", 9, HEALTHY),
            row("E", 11, SLOW_SQL),
            row("B", 8, HEALTHY),
            row("C", 12, SLOW_SQL),
            row("Z", 7, SLOW_SQL)
    );

    private static KnnClassifier build(List<LabeledSample> rows) {
        return new KnnClassifier(rows, new DatasetValidator());
    }

    @Test
    void threeVotesAreEnoughForAMajority() {
        var result = build(TRAINING).predict(metrics(10));

        assertEquals(SLOW_SQL, result.predictedType());
        assertEquals(3, result.highestVoteCount());
        assertEquals(60.0, result.agreementPercentage());
    }

    @Test
    void twoTwoOneSplitRequiresReview() {
        var rows = new ArrayList<>(TRAINING);
        rows.set(4, row("A", 13, PAYMENT_DELAY));
        var result = build(rows).predict(metrics(10));

        assertEquals(REVIEW, result.predictedType());
        assertEquals(2, result.highestVoteCount());
        assertEquals(40.0, result.agreementPercentage());
    }

    @Test
    void equalDistancesUseCaseIdEvenWhenRowOrderChanges() {
        // For a query of 10 ms, A (13 ms) and Z (7 ms) tie for fifth place.
        var rows = new ArrayList<>(TRAINING);
        rows.add(row("A", 13, PAYMENT_DELAY));
        var result = build(rows).predict(metrics(10));

        assertEquals(List.of("D", "E", "B", "C", "A"),
                result.neighbors().stream().map(Neighbor::caseId).toList());
        assertEquals(REVIEW, result.predictedType());
        assertEquals(result, build(rows.reversed()).predict(metrics(10)));
    }

    @Test
    void rejectsFewerThanFiveTrainingRows() {
        assertThrows(IllegalArgumentException.class,
                () -> build(TRAINING.subList(0, 4)));
    }
}

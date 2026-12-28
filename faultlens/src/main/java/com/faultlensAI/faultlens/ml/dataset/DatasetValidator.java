package com.faultlensAI.faultlens.ml.dataset;

import com.faultlensAI.faultlens.ml.dataset.DatasetLoader.LabeledSample;
import com.faultlensAI.faultlens.ml.model.IncidentType;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DatasetValidator {

    private static final int K = 5;

    public void validateTrainingData(
            List<LabeledSample> training) {

        checkTrainingSize(training);

        checkRows(training, "train",
                new HashSet<>(), new HashMap<>());
    }

    public void validateSplits(
            List<LabeledSample> training,
            List<LabeledSample> test) {

        checkTrainingSize(training);

        if (test == null || test.isEmpty()) {
            throw new IllegalArgumentException(
                    "Test data is required"
            );
        }

        Set<String> ids = new HashSet<>();

        Map<List<Double>, String> measurements =
                new HashMap<>();

        checkRows(training, "train", ids, measurements);
        checkRows(test, "test", ids, measurements);
    }

    private void checkTrainingSize(
            List<LabeledSample> training) {

        if (training == null || training.size() < K) {
            throw new IllegalArgumentException(
                    "KNN requires at least " + K
                            + " training rows"
            );
        }
    }

    private void checkRows(
            List<LabeledSample> rows,
            String split,
            Set<String> ids,
            Map<List<Double>, String> measurements) {

        int number = 0;

        for (LabeledSample row : rows) {

            String location = split + " row " + (++number);

            if (row == null || row.caseId() == null
                    || row.caseId().isBlank()) {

                throw new IllegalArgumentException(
                        location + ": missing sample or case ID"
                );
            }

            String id = row.caseId().strip();

            if (!ids.add(id)) {
                throw new IllegalArgumentException(
                        location + ": duplicate case ID " + id
                );
            }

            if (row.metrics() == null) {
                throw new IllegalArgumentException(
                        location + ": missing metrics for " + id
                );
            }

            if (row.label() == null
                    || row.label() == IncidentType.REVIEW) {

                throw new IllegalArgumentException(
                        location + ": invalid label for " + id
                );
            }

            List<Double> key =
                    Arrays.stream(row.metrics().values())
                            .map(value -> value == 0.0
                                    ? 0.0 : value)
                            .boxed()
                            .toList();

            String previous = measurements.putIfAbsent(
                    key, split + "/" + id
            );

            if (previous != null) {
                throw new IllegalArgumentException(
                        location + ": " + id
                                + " repeats measurements from "
                                + previous
                );
            }
        }
    }
}
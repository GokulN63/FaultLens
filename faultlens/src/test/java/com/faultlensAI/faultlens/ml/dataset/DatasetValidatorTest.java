package com.faultlensAI.faultlens.ml.dataset;

import com.faultlensAI.faultlens.ml.dataset.DatasetLoader.LabeledSample;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.faultlensAI.faultlens.ml.model.IncidentType.*;
import static org.junit.jupiter.api.Assertions.*;

class DatasetValidatorTest {

    private final DatasetValidator validator =
            new DatasetValidator();

    private static MetricSample metrics(double apiMs) {
        return new MetricSample(
                apiMs, 50, 150, 10, 40, 1
        );
    }

    private final List<LabeledSample> training = List.of(
            new LabeledSample("train-1", metrics(250), HEALTHY),
            new LabeledSample("train-2", metrics(260), HEALTHY),
            new LabeledSample("train-3", metrics(270), HEALTHY),
            new LabeledSample("train-4", metrics(280), HEALTHY),
            new LabeledSample("train-5", metrics(290), HEALTHY)
    );

    private final LabeledSample testRow =
            new LabeledSample("test-1", metrics(300), HEALTHY);

    @Test
    void acceptsExactlyFiveTrainingRows() {
        assertDoesNotThrow(
                () -> validator.validateTrainingData(training)
        );
    }

    @Test
    void rejectsFourTrainingRows() {

        var fourRows = training.subList(0, 4);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateTrainingData(fourRows)
        );
    }

    @Test
    void rejectsMissingTrainingData() {
        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateTrainingData(null)
        );
    }

    @Test
    void acceptsSeparateDatasetsAndCanRunTwice() {

        var test = List.of(testRow);

        assertDoesNotThrow(
                () -> validator.validateSplits(training, test)
        );

        assertDoesNotThrow(
                () -> validator.validateSplits(training, test)
        );
    }

    @Test
    void rejectsEmptyTestData() {
        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateSplits(training, List.of())
        );
    }

    @Test
    void rejectsMissingTestData() {
        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateSplits(training, null)
        );
    }

    @Test
    void rejectsDuplicateTrainingIdWithDifferentMeasurements() {
        expectInvalidTrainingRow(
                new LabeledSample("train-1", metrics(310), HEALTHY)
        );
    }

    @Test
    void rejectsDuplicateTrainingMeasurementsWithANewId() {
        expectInvalidTrainingRow(
                new LabeledSample("train-6", metrics(250), HEALTHY)
        );
    }

    @Test
    void rejectsSharedIdAcrossSplits() {

        var reusedId =
                new LabeledSample("train-1", metrics(320), HEALTHY);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateSplits(
                        training, List.of(reusedId)
                )
        );
    }

    @Test
    void rejectsCopiedMeasurementsEvenIfIdAndLabelChange() {

        var copy =
                new LabeledSample("test-9", metrics(250), SLOW_SQL);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateSplits(
                        training, List.of(copy)
                )
        );
    }

    @Test
    void rejectsDuplicateMeasurementsWithinTestData() {

        var duplicate =
                new LabeledSample("test-2", metrics(300), HEALTHY);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateSplits(
                        training, List.of(testRow, duplicate)
                )
        );
    }

    @Test
    void rejectsMissingRow() {
        expectInvalidTrainingRow(null);
    }

    @Test
    void rejectsBlankCaseId() {
        expectInvalidTrainingRow(
                new LabeledSample("  ", metrics(310), HEALTHY)
        );
    }

    @Test
    void rejectsMissingMeasurements() {
        expectInvalidTrainingRow(
                new LabeledSample("train-6", null, HEALTHY)
        );
    }

    @Test
    void rejectsMissingLabel() {
        expectInvalidTrainingRow(
                new LabeledSample("train-6", metrics(310), null)
        );
    }

    @Test
    void rejectsReviewAsATrainingLabel() {
        expectInvalidTrainingRow(
                new LabeledSample("train-6", metrics(310), REVIEW)
        );
    }

    private void expectInvalidTrainingRow(LabeledSample row) {

        var rows = new ArrayList<>(training);

        rows.add(row);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateTrainingData(rows)
        );
    }
}
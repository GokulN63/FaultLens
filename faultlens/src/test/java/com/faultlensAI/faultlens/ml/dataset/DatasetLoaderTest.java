package com.faultlensAI.faultlens.ml.dataset;

import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import org.junit.jupiter.api.Test;

import java.io.FileNotFoundException;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class DatasetLoaderTest {

    private final DatasetLoader loader = new DatasetLoader();

    @Test
    void loadsTrainingRowsAndMapsAllSixFeatures()
            throws IOException {

        var training = loader.loadTrainingData();

        assertEquals(400, training.size());

        var first = training.getFirst();

        assertEquals("train-001", first.caseId());

        assertEquals(
                new MetricSample(1074, 105, 885, 29, 72.1, 1.8),
                first.metrics()
        );

        assertEquals(
                IncidentType.PAYMENT_DELAY,
                first.label()
        );
    }

    @Test
    void loadsTestDataSeparately() throws IOException {

        var test = loader.load("/data/test.csv");

        assertEquals(100, test.size());

        assertEquals("test-001", test.getFirst().caseId());
    }

    @Test
    void starterFilesHaveNoDuplicateIdsOrMeasurements()
            throws IOException {

        var training = loader.loadTrainingData();

        var test = loader.load("/data/test.csv");

        var validator = new DatasetValidator();

        assertDoesNotThrow(
                () -> validator.validateSplits(training, test)
        );
    }

    @Test
    void rejectsMissingCsvFile() {

        assertThrows(
                FileNotFoundException.class,
                () -> loader.load("/data/missing.csv")
        );
    }
}
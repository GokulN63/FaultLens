package com.faultlensAI.faultlens.ml.preprocessing;

import com.faultlensAI.faultlens.ml.dataset.DatasetLoader;
import com.faultlensAI.faultlens.ml.dataset.DatasetLoader.LabeledSample;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FeatureNormalizerTest {

    private static final double EPSILON = 1e-9;

    private final DatasetLoader loader = new DatasetLoader();

    private static LabeledSample row(int apiMs) {

        var metrics = new MetricSample(
                apiMs, 50, 150, 10, 40, 1
        );

        return new LabeledSample(
                "case-" + apiMs,
                metrics,
                IncidentType.HEALTHY
        );
    }

    private final List<LabeledSample> training = List.of(
            row(100),
            row(200),
            row(300),
            row(400),
            row(500)
    );

    @Test
    void usesPopulationStandardDeviation() {

        var normalizer = FeatureNormalizer.fit(training);

        double[] result =
                normalizer.transform(row(500).metrics());

        assertEquals(Math.sqrt(2), result[0], EPSILON);
    }

    @Test
    void mapsMeanAndUnchangedConstantFeaturesToZero() {

        var normalizer = FeatureNormalizer.fit(training);

        double[] result =
                normalizer.transform(row(300).metrics());

        assertArrayEquals(new double[6], result, EPSILON);
    }

    @Test
    void usesScaleOneWhenAConstantFeatureChanges() {

        var normalizer = FeatureNormalizer.fit(training);

        var input = new MetricSample(
                300, 54, 150, 10, 40, 1
        );

        assertEquals(
                4.0,
                normalizer.transform(input)[1],
                EPSILON
        );
    }

    @Test
    void matchesTheStepSixCalculationForAllSixFeatures()
            throws IOException {

        var normalizer = FeatureNormalizer.fit(
                loader.loadTrainingData()
        );

        var input = new MetricSample(
                900, 400, 180, 200, 95, 7
        );

        double[] expected = {
                0.1754835142,
                0.6238781041,
                -0.4999829626,
                0.2094205836,
                1.2737341429,
                0.9672361077
        };

        assertArrayEquals(
                expected,
                normalizer.transform(input),
                EPSILON
        );
    }

    @Test
    void allSixTrainingFeaturesHaveZeroMeanAndUnitSpread()
            throws IOException {

        var rows = loader.loadTrainingData();

        var normalizer = FeatureNormalizer.fit(rows);

        double[] sums = new double[6];
        double[] sumSquares = new double[6];

        for (var sample : rows) {

            double[] z =
                    normalizer.transform(sample.metrics());

            for (int i = 0; i < 6; i++) {

                sums[i] += z[i];

                sumSquares[i] += z[i] * z[i];
            }
        }

        for (int i = 0; i < 6; i++) {

            double mean = sums[i] / rows.size();

            double variance =
                    sumSquares[i] / rows.size() - mean * mean;

            assertEquals(
                    0.0, mean, EPSILON,
                    "Mean at index " + i
            );

            assertEquals(
                    1.0, Math.sqrt(variance), EPSILON,
                    "SD at index " + i
            );
        }
    }

    @Test
    void transformingTestRowsDoesNotChangeTrainingParameters()
            throws IOException {

        var normalizer = FeatureNormalizer.fit(
                loader.loadTrainingData()
        );

        var input = new MetricSample(
                900, 400, 180, 200, 95, 7
        );

        double[] before =
                normalizer.transform(input).clone();

        for (var testRow : loader.load("/data/test.csv")) {

            normalizer.transform(testRow.metrics());
        }

        assertArrayEquals(
                before,
                normalizer.transform(input),
                EPSILON
        );
    }

    @Test
    void changingTheResultDoesNotAffectLaterPredictions() {

        var normalizer = FeatureNormalizer.fit(training);

        var input = row(100).metrics();

        double[] first = normalizer.transform(input);

        first[0] = 999;

        assertEquals(100.0, input.apiP95Ms());

        assertEquals(
                -Math.sqrt(2),
                normalizer.transform(input)[0],
                EPSILON
        );
    }

    @Test
    void rejectsNullTrainingData() {

        assertThrows(
                IllegalArgumentException.class,
                () -> FeatureNormalizer.fit(null)
        );
    }

    @Test
    void rejectsEmptyTrainingData() {

        assertThrows(
                IllegalArgumentException.class,
                () -> FeatureNormalizer.fit(List.of())
        );
    }

    @Test
    void rejectsMissingTrainingRow() {

        var rows =
                Collections.<LabeledSample>singletonList(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> FeatureNormalizer.fit(rows)
        );
    }

    @Test
    void rejectsMissingTrainingMetrics() {

        var invalid = new LabeledSample(
                "bad-row", null, IncidentType.HEALTHY
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> FeatureNormalizer.fit(List.of(invalid))
        );
    }

    @Test
    void rejectsNullInputForTransform() {

        var normalizer = FeatureNormalizer.fit(training);

        assertThrows(
                IllegalArgumentException.class,
                () -> normalizer.transform(null)
        );
    }
}
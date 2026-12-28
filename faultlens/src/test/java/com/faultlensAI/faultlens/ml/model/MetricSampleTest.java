package com.faultlensAI.faultlens.ml.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MetricSampleTest {

    @Test
    void preservesFeatureOrder() {

        var sample = new MetricSample(
                900, 400, 180, 200, 95.5, 7.2
        );

        assertArrayEquals(
                new double[]{900, 400, 180, 200, 95.5, 7.2},
                sample.values()
        );
    }

    @Test
    void acceptsZeroInEveryField() {

        assertDoesNotThrow(
                () -> new MetricSample(0, 0, 0, 0, 0, 0)
        );
    }

    @Test
    void acceptsExactlyOneHundredPercent() {

        assertDoesNotThrow(
                () -> new MetricSample(
                        800, 200, 150, 300, 100, 100
                )
        );
    }

    @Test
    void rejectsPoolUsageAboveOneHundred() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new MetricSample(
                        800, 200, 150, 300, 100.1, 2
                )
        );
    }

    @Test
    void rejectsErrorRateAboveOneHundred() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new MetricSample(
                        800, 200, 150, 300, 60, 100.1
                )
        );
    }

    @Test
    void rejectsNegativeMeasurements() {
        checkEveryField(-0.1);
    }

    @Test
    void rejectsNaN() {
        checkEveryField(Double.NaN);
    }

    @Test
    void rejectsPositiveInfinity() {
        checkEveryField(Double.POSITIVE_INFINITY);
    }

    @Test
    void rejectsNegativeInfinity() {
        checkEveryField(Double.NEGATIVE_INFINITY);
    }

    @Test
    void changingReturnedArrayDoesNotChangeSample() {

        var sample = new MetricSample(
                800, 200, 150, 300, 60, 2
        );

        double[] copy = sample.values();

        copy[0] = 0;

        assertEquals(800.0, sample.values()[0]);
    }

    private void checkEveryField(double invalid) {

        for (int i = 0; i < 6; i++) {

            double[] v = {800, 200, 150, 300, 60, 2};

            v[i] = invalid;

            assertThrows(
                    IllegalArgumentException.class,
                    () -> new MetricSample(
                            v[0], v[1], v[2],
                            v[3], v[4], v[5]
                    ),
                    "Expected rejection at feature index " + i
            );
        }
    }
}
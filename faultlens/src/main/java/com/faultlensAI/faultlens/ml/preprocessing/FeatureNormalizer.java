package com.faultlensAI.faultlens.ml.preprocessing;

import com.faultlensAI.faultlens.ml.dataset.DatasetLoader.LabeledSample;
import com.faultlensAI.faultlens.ml.model.MetricSample;

import java.util.List;

public final class FeatureNormalizer {

    private static final int FEATURE_COUNT = 6;

    private final double[] mean;
    private final double[] scale;

    private FeatureNormalizer(double[] mean, double[] scale) {
        this.mean = mean;
        this.scale = scale;
    }

    public static FeatureNormalizer fit(
            List<LabeledSample> training) {

        if (training == null || training.isEmpty()) {
            throw new IllegalArgumentException(
                    "Training data is required"
            );
        }

        double[] mean = new double[FEATURE_COUNT];
        double[] sumSquares = new double[FEATURE_COUNT];

        int count = 0;

        // Calculate mean
        for (LabeledSample row : training) {

            if (row == null || row.metrics() == null) {
                throw new IllegalArgumentException(
                        "Missing training measurement"
                );
            }

            double[] values = row.metrics().values();

            count++;

            for (int i = 0; i < FEATURE_COUNT; i++) {
                mean[i] += (values[i] - mean[i]) / count;
            }
        }

        // Calculate squared differences
        for (LabeledSample row : training) {

            double[] values = row.metrics().values();

            for (int i = 0; i < FEATURE_COUNT; i++) {

                double difference = values[i] - mean[i];

                sumSquares[i] += difference * difference;
            }
        }

        // Calculate standard deviation
        double[] scale = new double[FEATURE_COUNT];

        for (int i = 0; i < FEATURE_COUNT; i++) {

            double sd = Math.sqrt(sumSquares[i] / count);

            if (!Double.isFinite(sd)) {
                throw new IllegalArgumentException(
                        "Feature spread is too large at index " + i
                );
            }

            scale[i] = sd == 0.0 ? 1.0 : sd;
        }

        return new FeatureNormalizer(mean, scale);
    }

    // Apply Z-score standardization
    public double[] transform(MetricSample sample) {

        if (sample == null) {
            throw new IllegalArgumentException(
                    "A measurement is required"
            );
        }

        double[] values = sample.values();

        for (int i = 0; i < FEATURE_COUNT; i++) {

            values[i] = (values[i] - mean[i]) / scale[i];
        }

        return values;
    }
}
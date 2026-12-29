package com.faultlensAI.faultlens.ml.classifier;

public final class EuclideanDistance {

    private static final int FEATURE_COUNT = 6;

    private EuclideanDistance() {}

    // Both vectors must use the same fitted normalizer and feature order.
    public static double calculate(double[] a, double[] b) {
        if (a == null || b == null ||
                a.length != FEATURE_COUNT || b.length != FEATURE_COUNT) {
            throw new IllegalArgumentException(
                    "Both vectors must contain exactly six features"
            );
        }

        double sumOfSquares = 0.0;

        for (int i = 0; i < FEATURE_COUNT; i++) {
            if (!Double.isFinite(a[i]) || !Double.isFinite(b[i])) {
                throw new IllegalArgumentException(
                        "Non-finite feature at index " + i
                );
            }

            double difference = a[i] - b[i];
            sumOfSquares += difference * difference;
        }

        if (!Double.isFinite(sumOfSquares)) {
            throw new IllegalArgumentException("Squared distance overflowed");
        }

        return Math.sqrt(sumOfSquares);
    }
}
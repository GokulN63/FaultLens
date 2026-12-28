package com.faultlensAI.faultlens.ml.model;

public record MetricSample(
        double apiP95Ms,
        double sqlP95Ms,
        double paymentP95Ms,
        double dbWaitP95Ms,
        double poolUsedPct,
        double errorPct
) {
    public MetricSample {
        check("apiP95Ms", apiP95Ms);
        check("sqlP95Ms", sqlP95Ms);
        check("paymentP95Ms", paymentP95Ms);
        check("dbWaitP95Ms", dbWaitP95Ms);
        check("poolUsedPct", poolUsedPct);
        check("errorPct", errorPct);

        if (poolUsedPct > 100 || errorPct > 100) {
            throw new IllegalArgumentException(
                    "Percentages cannot exceed 100"
            );
        }
    }

    private static void check(String name, double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(
                    name + " must be finite and non-negative"
            );
        }
    }

    public double[] values() {
        return new double[] {
                apiP95Ms,
                sqlP95Ms,
                paymentP95Ms,
                dbWaitP95Ms,
                poolUsedPct,
                errorPct
        };
    }
}
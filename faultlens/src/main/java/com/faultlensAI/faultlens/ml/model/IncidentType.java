package com.faultlensAI.faultlens.ml.model;

public enum IncidentType {
    HEALTHY,
    SLOW_SQL,
    PAYMENT_DELAY,
    POOL_SATURATION,
    REVIEW;

    public static IncidentType fromTrainingLabel(String label) {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("Training label is required");
        }

        IncidentType type = IncidentType.valueOf(label.strip());

        if (type == REVIEW) {
            throw new IllegalArgumentException("REVIEW is for predictions only");
        }

        return type;
    }
}
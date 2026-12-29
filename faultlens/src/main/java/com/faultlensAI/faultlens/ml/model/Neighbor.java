package com.faultlensAI.faultlens.ml.model;

public record Neighbor(
        String caseId,
        IncidentType label,
        double distance
) {

    public Neighbor {

        if (caseId == null || caseId.isBlank()) {
            throw new IllegalArgumentException(
                    "Case ID cannot be null or blank"
            );
        }

        if (label == null || label == IncidentType.REVIEW) {
            throw new IllegalArgumentException(
                    "A valid training incident type is required"
            );
        }

        if (!Double.isFinite(distance) || distance < 0) {
            throw new IllegalArgumentException(
                    "Distance must be finite and non-negative"
            );
        }
    }
}
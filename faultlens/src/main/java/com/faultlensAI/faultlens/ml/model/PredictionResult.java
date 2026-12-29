package com.faultlensAI.faultlens.ml.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record PredictionResult(
        IncidentType predictedType,
        int highestVoteCount,
        int totalNeighbors,
        double agreementPercentage,
        List<Neighbor> neighbors,
        Map<IncidentType, Integer> votes
) {

    public static final int K = 5;

    public PredictionResult {

        // Validate predicted incident type
        if (predictedType == null) {
            throw new IllegalArgumentException(
                    "Predicted incident type is required"
            );
        }

        // Validate nearest neighbors
        if (neighbors == null || neighbors.size() != K) {
            throw new IllegalArgumentException(
                    "Exactly five neighbors are required"
            );
        }

        // Validate total neighbor count
        if (totalNeighbors != neighbors.size()) {
            throw new IllegalArgumentException(
                    "Total neighbors must match the neighbor list"
            );
        }

        // Validate voting distribution
        if (votes == null || votes.isEmpty()) {
            throw new IllegalArgumentException(
                    "Voting distribution is required"
            );
        }

        // Create an immutable copy of neighbors
        neighbors = List.copyOf(neighbors);

        // Verify votes against actual neighbors
        EnumMap<IncidentType, Integer> actualVotes =
                new EnumMap<>(IncidentType.class);

        for (IncidentType type : IncidentType.values()) {
            if (type != IncidentType.REVIEW) {
                actualVotes.put(type, 0);
            }
        }

        for (Neighbor neighbor : neighbors) {
            actualVotes.merge(
                    neighbor.label(),
                    1,
                    Integer::sum
            );
        }

        if (!actualVotes.equals(votes)) {
            throw new IllegalArgumentException(
                    "Votes must match the neighbor labels"
            );
        }

        // Validate highest vote count
        int maximumVotes = Collections.max(
                actualVotes.values()
        );

        if (highestVoteCount != maximumVotes) {
            throw new IllegalArgumentException(
                    "Incorrect highest vote count"
            );
        }

        // Validate agreement percentage
        double expectedAgreement =
                highestVoteCount * 100.0 / totalNeighbors;

        if (Double.compare(
                agreementPercentage,
                expectedAgreement
        ) != 0) {
            throw new IllegalArgumentException(
                    "Incorrect agreement percentage"
            );
        }

        // Validate majority voting result
        if (highestVoteCount > K / 2) {

            if (actualVotes.getOrDefault(predictedType, 0)
                    != highestVoteCount) {

                throw new IllegalArgumentException(
                        "Prediction must match the majority category"
                );
            }

        } else if (predictedType != IncidentType.REVIEW) {

            throw new IllegalArgumentException(
                    "Prediction must be REVIEW without a majority"
            );
        }

        // Prevent modification of voting results
        votes = Collections.unmodifiableMap(actualVotes);
    }
}
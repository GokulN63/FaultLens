package com.faultlensAI.faultlens.analysis.dto;

import com.faultlensAI.faultlens.ml.model.IncidentType;

import java.util.List;
import java.util.Map;

public record AnalyzeResponse(
        IncidentType cause,
        int topVotes,
        int totalNeighbors,
        double agreementPercentage,
        Map<IncidentType, Integer> votes,
        List<NeighborResponse> neighbors

) {

    public AnalyzeResponse {
        votes = Map.copyOf(votes);
        neighbors = List.copyOf(neighbors);
    }

    public record NeighborResponse(
            String caseId,
            IncidentType label,
            double distance

    ) {
    }
}
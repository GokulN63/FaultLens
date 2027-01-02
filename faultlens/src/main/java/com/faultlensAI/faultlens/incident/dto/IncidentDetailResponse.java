package com.faultlensAI.faultlens.incident.dto;

import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.IncidentType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record IncidentDetailResponse(
        Long id,
        String applicationName,
        Instant createdAt,
        IncidentStatus status,
        double apiP95Ms,
        double sqlP95Ms,
        double paymentP95Ms,
        double dbWaitP95Ms,
        double poolUsedPct,
        double errorPct,
        IncidentType predictedCause,
        int topVotes,
        int totalNeighbors,
        BigDecimal agreementPercentage,
        Map<IncidentType, Integer> votes,
        List<IncidentNeighborResponse> neighbors
) {
    public IncidentDetailResponse {
        votes = Map.copyOf(votes);
        neighbors = List.copyOf(neighbors);
    }
}

package com.faultlensAI.faultlens.incident.dto;

import com.faultlensAI.faultlens.ml.model.IncidentType;

// No parent reference. A response can be serialized without traversing the JPA relationship.
public record IncidentNeighborResponse(
        int rank,
        String caseId,
        IncidentType label,
        double distance
) {}

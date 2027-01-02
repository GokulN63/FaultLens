package com.faultlensAI.faultlens.incident.dto;

import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.IncidentType;

import java.math.BigDecimal;
import java.time.Instant;

public record IncidentSummaryResponse(
        Long id,
        String applicationName,
        Instant createdAt,
        IncidentType predictedCause,
        BigDecimal agreementPercentage,
        IncidentStatus status
) {}

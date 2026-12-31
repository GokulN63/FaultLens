package com.faultlensAI.faultlens.analysis.dto;

import com.faultlensAI.faultlens.analysis.validation.FiniteDoubleDeserializer;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import tools.jackson.databind.annotation.JsonDeserialize;

public record AnalyzeRequest(

        @NotNull(message = "API response time is required")
        @PositiveOrZero(
                message = "API response time must be zero or greater"
        )
        @JsonDeserialize(using = FiniteDoubleDeserializer.class)
        Double apiP95Ms,

        @NotNull(message = "SQL execution time is required")
        @PositiveOrZero(
                message = "SQL execution time must be zero or greater"
        )
        @JsonDeserialize(using = FiniteDoubleDeserializer.class)
        Double sqlP95Ms,

        @NotNull(message = "Payment response time is required")
        @PositiveOrZero(
                message = "Payment response time must be zero or greater"
        )
        @JsonDeserialize(using = FiniteDoubleDeserializer.class)
        Double paymentP95Ms,

        @NotNull(message = "Database connection wait time is required")
        @PositiveOrZero(
                message = "Database connection wait time must be zero or greater"
        )
        @JsonDeserialize(using = FiniteDoubleDeserializer.class)
        Double dbWaitP95Ms,

        @NotNull(message = "Pool utilization is required")
        @DecimalMin(
                value = "0.0",
                message = "Pool utilization cannot be negative"
        )
        @DecimalMax(
                value = "100.0",
                message = "Pool utilization cannot exceed 100"
        )
        @JsonDeserialize(using = FiniteDoubleDeserializer.class)
        Double poolUsedPct,

        @NotNull(message = "Error rate is required")
        @DecimalMin(
                value = "0.0",
                message = "Error rate cannot be negative"
        )
        @DecimalMax(
                value = "100.0",
                message = "Error rate cannot exceed 100"
        )
        @JsonDeserialize(using = FiniteDoubleDeserializer.class)
        Double errorPct

) {
}
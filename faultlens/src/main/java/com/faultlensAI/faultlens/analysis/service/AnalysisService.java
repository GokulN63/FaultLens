package com.faultlensAI.faultlens.analysis.service;

import com.faultlensAI.faultlens.incident.service.IncidentService;
import com.faultlensAI.faultlens.ml.model.IncidentType;

import com.faultlensAI.faultlens.analysis.dto.AnalyzeRequest;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse;
import com.faultlensAI.faultlens.analysis.dto.AnalyzeResponse.NeighborResponse;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import com.faultlensAI.faultlens.ml.service.PredictionService;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AnalysisService {

    private final PredictionService predictionService;
    private final IncidentService incidentService;

    // Constructor dependency injection
    public AnalysisService(PredictionService predictionService, IncidentService incidentService) {
        this.predictionService = predictionService;
        this.incidentService = incidentService;
    }

    // Main analysis operation
    public AnalyzeResponse analyze(AnalyzeRequest request) {

        // Convert API request into ML input
        MetricSample sample = toMetricSample(request);

        // Execute the existing KNN prediction
        PredictionResult result = predictionService.predict(sample);
        // Avoid opening a write transaction for a healthy window.
        if (result.predictedType() != IncidentType.HEALTHY) {
            incidentService.saveIfRequired(sample, result);
        }

        // Convert ML result into API response
        return toAnalyzeResponse(result);
    }

    // Map request DTO to ML model
    private MetricSample toMetricSample(AnalyzeRequest request) {

        return new MetricSample(
                request.apiP95Ms(),
                request.sqlP95Ms(),
                request.paymentP95Ms(),
                request.dbWaitP95Ms(),
                request.poolUsedPct(),
                request.errorPct()
        );
    }

    // Map ML prediction to response DTO
    private AnalyzeResponse toAnalyzeResponse(
            PredictionResult result) {

        // Convert nearest neighbors into response objects
        List<NeighborResponse> neighbors = result.neighbors()
                .stream()
                .map(neighbor -> new NeighborResponse(
                        neighbor.caseId(),
                        neighbor.label(),
                        neighbor.distance()
                ))
                .toList();

        // Preserve prediction and voting evidence
        return new AnalyzeResponse(
                result.predictedType(),
                result.highestVoteCount(),
                result.totalNeighbors(),
                result.agreementPercentage(),
                result.votes(),
                neighbors
        );
    }
}
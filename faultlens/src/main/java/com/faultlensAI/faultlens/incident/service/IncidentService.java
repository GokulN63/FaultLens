package com.faultlensAI.faultlens.incident.service;

import com.faultlensAI.faultlens.incident.dto.IncidentDetailResponse;
import com.faultlensAI.faultlens.incident.dto.IncidentNeighborResponse;
import com.faultlensAI.faultlens.incident.dto.IncidentSummaryResponse;
import com.faultlensAI.faultlens.incident.entity.Incident;
import com.faultlensAI.faultlens.incident.entity.IncidentNeighbor;
import com.faultlensAI.faultlens.incident.repository.IncidentRepository;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class IncidentService {

    private static final Logger log = LoggerFactory.getLogger(IncidentService.class);

    private final IncidentRepository repository;
    private final String applicationName;

    public IncidentService(
            IncidentRepository repository,
            @Value("${faultlens.monitored-application:${MONITORED_APPLICATION:local-demo}}")
            String applicationName) {
        this.repository = Objects.requireNonNull(repository);
        if (applicationName == null || applicationName.isBlank() || applicationName.length() > 100) {
            throw new IllegalArgumentException("Configure a monitored application name of 1 to 100 characters");
        }
        this.applicationName = applicationName.strip();
    }

    /** Empty means HEALTHY only. Allow persistence failures to reach the transaction boundary. */
    @Transactional
    public Optional<Long> saveIfRequired(MetricSample sample, PredictionResult result) {
        Objects.requireNonNull(sample, "Missing measurements");
        Objects.requireNonNull(result, "Missing prediction");
        if (result.predictedType() == IncidentType.HEALTHY) {
            return Optional.empty();
        }

        // Incident.open validates the five distinct cases and assigns their original ranks.
        Incident incident = Incident.open(applicationName, sample, result);
        log.debug("Persisting incident with probable cause {}", incident.getPredictedCause());
        Incident saved = repository.save(incident);
        if (saved.getId() == null) {
            throw new IllegalStateException("MySQL did not return an incident ID");
        }
        return Optional.of(saved.getId());
    }

    @Transactional(readOnly = true)
    public List<IncidentSummaryResponse> getHistory() {
        return repository.findHistory().stream()
                .map(row -> new IncidentSummaryResponse(
                        row.getId(),
                        row.getApplicationName(),
                        row.getCreatedAtUtc().toInstant(ZoneOffset.UTC),
                        row.getPredictedCause(),
                        row.getAgreementPercentage(),
                        row.getStatus()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<IncidentDetailResponse> getDetail(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("Incident ID must be positive");
        }
        return repository.findWithNeighborsById(id).map(this::toDetail);
    }

    private IncidentDetailResponse toDetail(Incident incident) {
        List<IncidentNeighbor> evidence = incident.getNeighbors();
        if (evidence.size() != incident.getTotalNeighbors()) {
            throw new IllegalStateException("Stored incident evidence is incomplete");
        }

        // Reconstruct only the histogram. Keep the original decision and agreement unchanged.
        var votes = new EnumMap<IncidentType, Integer>(IncidentType.class);
        for (IncidentType label : IncidentType.values()) {
            if (label != IncidentType.REVIEW) {
                votes.put(label, 0);
            }
        }

        var neighbors = new ArrayList<IncidentNeighborResponse>(evidence.size());
        for (IncidentNeighbor row : evidence) {
            if (row.getNeighborRank() != neighbors.size() + 1 || !votes.containsKey(row.getLabel())) {
                throw new IllegalStateException("Invalid stored neighbor rank or label");
            }
            votes.merge(row.getLabel(), 1, Integer::sum);
            neighbors.add(new IncidentNeighborResponse(
                    row.getNeighborRank(), row.getTrainingCaseId(), row.getLabel(), row.getDistance()));
        }

        return new IncidentDetailResponse(
                incident.getId(), incident.getApplicationName(), incident.getCreatedAt(), incident.getStatus(),
                incident.getApiP95Ms(), incident.getSqlP95Ms(), incident.getPaymentP95Ms(),
                incident.getDbWaitP95Ms(), incident.getPoolUsedPct(), incident.getErrorPct(),
                incident.getPredictedCause(), incident.getTopVotes(), incident.getTotalNeighbors(),
                incident.getAgreementPercentage(), votes, neighbors);
    }
}

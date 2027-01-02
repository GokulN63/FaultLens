package com.faultlensAI.faultlens.incident.entity;

import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.MetricSample;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import com.faultlensAI.faultlens.ml.model.PredictionResult;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "incidents")
public class Incident {

    // The V1 and V2 schema constraints fix this snapshot format at five neighbors.
    private static final int EVIDENCE_COUNT = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "application_name", length = 100, nullable = false, updatable = false)
    private String applicationName;

    // MySQL DATETIME has no zone. Store UTC calendar fields and expose Instant to callers.
    @JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "DATETIME(6)")
    private LocalDateTime createdAt;

    @Column(name = "api_p95_ms", nullable = false, updatable = false)
    private double apiP95Ms;

    @Column(name = "sql_p95_ms", nullable = false, updatable = false)
    private double sqlP95Ms;

    @Column(name = "payment_p95_ms", nullable = false, updatable = false)
    private double paymentP95Ms;

    @Column(name = "db_wait_p95_ms", nullable = false, updatable = false)
    private double dbWaitP95Ms;

    @Column(name = "pool_used_pct", nullable = false, updatable = false)
    private double poolUsedPct;

    @Column(name = "error_pct", nullable = false, updatable = false)
    private double errorPct;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "predicted_cause", length = 30, nullable = false, updatable = false)
    private IncidentType predictedCause;

    @Column(name = "top_votes", nullable = false, updatable = false)
    private int topVotes;

    @Column(name = "total_neighbors", nullable = false, updatable = false)
    private int totalNeighbors;

    @Column(name = "agreement_percentage", precision = 5, scale = 2, nullable = false, updatable = false)
    private BigDecimal agreementPercentage;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", length = 20, nullable = false)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "rule_result", length = 30)
    private IncidentType ruleResult;

    @Column(name = "suggested_check", columnDefinition = "TEXT")
    private String suggestedCheck;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "confirmed_cause", length = 30)
    private IncidentType confirmedCause;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    @JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)
    @Column(name = "resolved_at", columnDefinition = "DATETIME(6)")
    private LocalDateTime resolvedAt;

    @OneToMany(mappedBy = "incident", fetch = FetchType.LAZY,
            cascade = CascadeType.PERSIST, orphanRemoval = false)
    @OrderBy("neighborRank ASC")
    private List<IncidentNeighbor> neighbors = new ArrayList<>();

    protected Incident() {
        // Required for JPA field access.
    }

    /**
     * Copy one completed prediction. The service skips HEALTHY before calling this factory.
     * Never normalize, sort, or invoke the classifier a second time here.
     */
    public static Incident open(String applicationName, MetricSample sample, PredictionResult result) {
        Objects.requireNonNull(sample, "Measurements are required");
        Objects.requireNonNull(result, "Prediction is required");
        if (applicationName == null || applicationName.isBlank() || applicationName.length() > 100) {
            throw new IllegalArgumentException("Application name must contain 1 to 100 characters");
        }
        IncidentType cause = Objects.requireNonNull(result.predictedType(), "Missing prediction");
        if (cause == IncidentType.HEALTHY) {
            throw new IllegalArgumentException("A healthy prediction cannot open an incident");
        }
        List<Neighbor> evidence = List.copyOf(result.neighbors());
        if (result.totalNeighbors() != EVIDENCE_COUNT || evidence.size() != EVIDENCE_COUNT) {
            throw new IllegalArgumentException("An incident requires exactly five neighbors");
        }

        Incident incident = new Incident();
        incident.applicationName = applicationName;
        incident.apiP95Ms = sample.apiP95Ms();
        incident.sqlP95Ms = sample.sqlP95Ms();
        incident.paymentP95Ms = sample.paymentP95Ms();
        incident.dbWaitP95Ms = sample.dbWaitP95Ms();
        incident.poolUsedPct = sample.poolUsedPct();
        incident.errorPct = sample.errorPct();
        incident.predictedCause = cause;
        incident.topVotes = result.highestVoteCount();
        incident.totalNeighbors = result.totalNeighbors();
        incident.agreementPercentage = BigDecimal.valueOf(result.agreementPercentage()).setScale(2);

        var caseIds = new HashSet<String>();
        for (Neighbor source : evidence) {
            if (!caseIds.add(source.caseId())) {
                throw new IllegalArgumentException("Duplicate training case in incident evidence");
            }
            incident.addNeighbor(source);
        }
        return incident;
    }

    private void addNeighbor(Neighbor source) {
        int rank = neighbors.size() + 1;
        neighbors.add(new IncidentNeighbor(this, rank, source));
    }

    @PrePersist
    void assignCreationTime() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        }
    }

    public Long getId() { return id; }
    public String getApplicationName() { return applicationName; }
    public Instant getCreatedAt() { return createdAt == null ? null : createdAt.toInstant(ZoneOffset.UTC); }
    public double getApiP95Ms() { return apiP95Ms; }
    public double getSqlP95Ms() { return sqlP95Ms; }
    public double getPaymentP95Ms() { return paymentP95Ms; }
    public double getDbWaitP95Ms() { return dbWaitP95Ms; }
    public double getPoolUsedPct() { return poolUsedPct; }
    public double getErrorPct() { return errorPct; }
    public IncidentType getPredictedCause() { return predictedCause; }
    public int getTopVotes() { return topVotes; }
    public int getTotalNeighbors() { return totalNeighbors; }
    public BigDecimal getAgreementPercentage() { return agreementPercentage; }
    public IncidentStatus getStatus() { return status; }
    public IncidentType getRuleResult() { return ruleResult; }
    public String getSuggestedCheck() { return suggestedCheck; }
    public IncidentType getConfirmedCause() { return confirmedCause; }
    public String getResolutionNote() { return resolutionNote; }
    public Instant getResolvedAt() { return resolvedAt == null ? null : resolvedAt.toInstant(ZoneOffset.UTC); }
    public List<IncidentNeighbor> getNeighbors() { return List.copyOf(neighbors); }
}

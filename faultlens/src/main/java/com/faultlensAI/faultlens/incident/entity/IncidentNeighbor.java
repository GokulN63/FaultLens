package com.faultlensAI.faultlens.incident.entity;

import com.faultlensAI.faultlens.ml.model.IncidentType;
import com.faultlensAI.faultlens.ml.model.Neighbor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Objects;

@Entity
@Table(name = "incident_neighbors", uniqueConstraints = {
        @UniqueConstraint(name = "uq_incident_neighbors_rank",
                columnNames = {"incident_id", "neighbor_rank"}),
        @UniqueConstraint(name = "uq_incident_neighbors_case",
                columnNames = {"incident_id", "training_case_id"})
})
public class IncidentNeighbor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", nullable = false, updatable = false)
    private Incident incident;

    @Column(name = "neighbor_rank", nullable = false, updatable = false)
    private int neighborRank;

    @Column(name = "training_case_id", length = 100, nullable = false, updatable = false)
    private String trainingCaseId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "label", length = 30, nullable = false, updatable = false)
    private IncidentType label;

    @Column(name = "distance", nullable = false, updatable = false)
    private double distance;

    protected IncidentNeighbor() {
        // JPA uses this constructor when it loads an existing row.
    }

    // The parent supplies the rank and the foreign-key owner together.
    IncidentNeighbor(Incident incident, int rank, Neighbor source) {
        this.incident = Objects.requireNonNull(incident, "Incident is required");
        this.neighborRank = rank;
        this.trainingCaseId = source.caseId();
        this.label = Objects.requireNonNull(source.label(), "Training label is required");
        this.distance = source.distance();

        if (trainingCaseId == null || trainingCaseId.isBlank() || trainingCaseId.length() > 100) {
            throw new IllegalArgumentException("Training case ID must contain 1 to 100 characters");
        }
        if (label == IncidentType.REVIEW) {
            throw new IllegalArgumentException("REVIEW cannot be a training label");
        }
        if (!Double.isFinite(distance) || distance < 0) {
            throw new IllegalArgumentException("Neighbor distance must be finite and nonnegative");
        }
    }

    public Long getId() { return id; }
    public Incident getIncident() { return incident; }
    public int getNeighborRank() { return neighborRank; }
    public String getTrainingCaseId() { return trainingCaseId; }
    public IncidentType getLabel() { return label; }
    public double getDistance() { return distance; }
}

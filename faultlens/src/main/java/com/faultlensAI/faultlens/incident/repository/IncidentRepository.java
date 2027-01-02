package com.faultlensAI.faultlens.incident.repository;

import com.faultlensAI.faultlens.incident.entity.Incident;
import com.faultlensAI.faultlens.incident.model.IncidentStatus;
import com.faultlensAI.faultlens.ml.model.IncidentType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    // Internal query result. The service will convert the UTC timestamp to Instant.
    interface HistoryRow {
        Long getId();
        String getApplicationName();
        LocalDateTime getCreatedAtUtc();
        IncidentType getPredictedCause();
        BigDecimal getAgreementPercentage();
        IncidentStatus getStatus();
    }

    @Query("""
            select i.id as id,
                   i.applicationName as applicationName,
                   i.createdAt as createdAtUtc,
                   i.predictedCause as predictedCause,
                   i.agreementPercentage as agreementPercentage,
                   i.status as status
            from Incident i
            order by i.createdAt desc, i.id desc
            """)
    List<HistoryRow> findHistory();

    @EntityGraph(attributePaths = "neighbors")
    Optional<Incident> findWithNeighborsById(Long id);
}

package com.openlab.qualitos.quality.kpi;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KpiMeasurementRepository extends JpaRepository<KpiMeasurement, UUID> {

    Optional<KpiMeasurement> findByKpiIdAndPeriodStart(UUID kpiId, Instant periodStart);

    Page<KpiMeasurement> findByKpiIdOrderByPeriodStartDesc(UUID kpiId, Pageable pageable);

    /** Pour le calcul de tendance : N dernières mesures par ordre décroissant. */
    List<KpiMeasurement> findTop24ByKpiIdOrderByPeriodStartDesc(UUID kpiId);

    /**
     * Les relevés d'un KPI dont la période COMMENCE dans [from, to), du plus ancien
     * au plus récent. Le client est dans la requête : un relevé d'un autre client ne
     * remonte pas, même avec l'identifiant de son KPI.
     */
    @Query("""
            select m from KpiMeasurement m
            where m.tenantId = :tenantId and m.kpiId = :kpiId
              and m.periodStart >= :from and m.periodStart < :to
            order by m.periodStart asc
            """)
    List<KpiMeasurement> findStartingBetween(@Param("tenantId") UUID tenantId,
                                             @Param("kpiId") UUID kpiId,
                                             @Param("from") Instant from,
                                             @Param("to") Instant to);

    /** Le dernier relevé d'un KPI commencé avant {@code before}, pour ce client. */
    Optional<KpiMeasurement> findFirstByTenantIdAndKpiIdAndPeriodStartLessThanOrderByPeriodStartDesc(
            UUID tenantId, UUID kpiId, Instant before);

    long countByKpiId(UUID kpiId);

    void deleteByKpiId(UUID kpiId);
}

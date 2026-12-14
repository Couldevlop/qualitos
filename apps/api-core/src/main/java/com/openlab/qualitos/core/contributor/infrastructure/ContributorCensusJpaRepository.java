package com.openlab.qualitos.core.contributor.infrastructure;

import com.openlab.qualitos.core.user.AppUser;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;

/**
 * Les décomptes de la licence (ADR 0162), en lecture seule.
 *
 * <p>Le client est un paramètre explicite de chaque requête, en plus du filtre
 * Hibernate et de la RLS : un décompte sans client ne doit pas pouvoir s'écrire.
 */
public interface ContributorCensusJpaRepository extends Repository<AppUser, UUID> {

    /** Les membres actifs qui portent au moins l'un des rôles donnés, chacun une fois. */
    @Query("""
            select count(distinct u.id) from AppUser u join u.roles r
            where u.tenantId = :tenantId and u.active = true and r in :roles
            """)
    long countActiveHolding(@Param("tenantId") UUID tenantId, @Param("roles") Collection<String> roles);

    @Query("select count(u) from AppUser u where u.tenantId = :tenantId and u.active = true")
    long countActive(@Param("tenantId") UUID tenantId);

    /**
     * Les consultants actifs des cabinets PARTENAIRES actifs auxquels ce client
     * a accordé un accord {@code INTERVENE} en vigueur ce jour, chacun une fois.
     * Mêmes conditions que {@code PartnerEngagement.opensAccessOn} et que la
     * garde {@code PartnerAccessService.requireAccess} pour un geste qui écrit.
     */
    @Query("""
            select count(distinct c.id)
            from PartnerConsultant c, PartnerFirm f, PartnerEngagement e
            where c.firmId = f.id and e.firmId = f.id
              and e.tenantId = :tenantId
              and e.status = com.openlab.qualitos.core.partner.EngagementStatus.GRANTED
              and e.scope = com.openlab.qualitos.core.partner.EngagementScope.INTERVENE
              and (e.startsOn is null or e.startsOn <= :day)
              and (e.endsOn is null or e.endsOn >= :day)
              and c.active = true and f.active = true
              and f.kind = com.openlab.qualitos.core.partner.FirmKind.PARTNER
            """)
    long countInterveningConsultants(@Param("tenantId") UUID tenantId, @Param("day") LocalDate day);

    /** Les fiches actives d'un cabinet PARTENAIRE actif ; zéro pour un autre cabinet. */
    @Query("""
            select count(c.id) from PartnerConsultant c, PartnerFirm f
            where c.firmId = f.id and f.id = :firmId
              and c.active = true and f.active = true
              and f.kind = com.openlab.qualitos.core.partner.FirmKind.PARTNER
            """)
    long countConsultantsOpenedBy(@Param("firmId") UUID firmId);
}

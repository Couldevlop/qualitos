package com.openlab.qualitos.core.partnerbranding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PartnerFirmBrandJpaRepository extends JpaRepository<PartnerFirmBrandJpaEntity, UUID> {
}

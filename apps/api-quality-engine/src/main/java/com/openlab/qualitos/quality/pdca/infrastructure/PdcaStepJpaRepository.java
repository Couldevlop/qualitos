package com.openlab.qualitos.quality.pdca.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PdcaStepJpaRepository extends JpaRepository<PdcaStepJpaEntity, UUID> {
}

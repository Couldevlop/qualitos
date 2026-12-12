package com.openlab.qualitos.core.delegation.infrastructure;

import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Réalise le port de persistance des sessions sur JPA. */
public class DelegatedSessionRepositoryAdapter implements DelegatedSessionRepository {

    private final DelegatedSessionJpaRepository jpa;

    public DelegatedSessionRepositoryAdapter(DelegatedSessionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public DelegatedSession save(DelegatedSession session) {
        return toDomain(jpa.save(toEntity(session)));
    }

    @Override
    public Optional<DelegatedSession> findById(UUID id) {
        return id == null ? Optional.empty() : jpa.findById(id).map(DelegatedSessionRepositoryAdapter::toDomain);
    }

    @Override
    public List<DelegatedSession> findByTenant(UUID tenantId) {
        return jpa.findTop200ByTenantIdOrderByOpenedAtDesc(tenantId).stream()
                .map(DelegatedSessionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<DelegatedSession> findLiveByAccount(UUID accountId, Instant now) {
        return jpa.findLiveByAccount(accountId, now).stream()
                .map(DelegatedSessionRepositoryAdapter::toDomain)
                .toList();
    }

    static DelegatedSessionJpaEntity toEntity(DelegatedSession s) {
        AccessGrant g = s.grant();
        DelegatedSessionJpaEntity e = new DelegatedSessionJpaEntity();
        e.setId(s.id());
        e.setTenantId(g.tenantId());
        e.setTenantName(g.tenantName());
        e.setEngagementId(g.engagementId());
        e.setFirmId(g.firmId());
        e.setFirmName(g.firmName());
        e.setFirmKind(g.kind());
        e.setConsultantId(g.consultantId());
        e.setAccountId(g.accountId());
        e.setConsultantName(g.consultantName());
        e.setScope(g.scope());
        e.setOpenedAt(s.openedAt());
        e.setExpiresAt(s.expiresAt());
        e.setEndedAt(s.endedAt());
        e.setEndedBy(s.endedBy());
        e.setEndReason(s.endReason());
        return e;
    }

    static DelegatedSession toDomain(DelegatedSessionJpaEntity e) {
        AccessGrant grant = new AccessGrant(e.getEngagementId(), e.getTenantId(), e.getTenantName(),
                e.getFirmId(), e.getFirmName(), e.getFirmKind(), e.getConsultantId(),
                e.getAccountId(), e.getConsultantName(), e.getScope(), null);
        return DelegatedSession.restore(e.getId(), grant, e.getOpenedAt(), e.getExpiresAt(),
                e.getEndedAt(), e.getEndedBy(), e.getEndReason());
    }
}

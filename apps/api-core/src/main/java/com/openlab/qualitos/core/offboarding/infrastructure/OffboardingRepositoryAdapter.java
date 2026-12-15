package com.openlab.qualitos.core.offboarding.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import com.openlab.qualitos.core.offboarding.domain.ErasureCertificate;
import com.openlab.qualitos.core.offboarding.domain.Offboarding;
import com.openlab.qualitos.core.offboarding.domain.OffboardingRepository;
import com.openlab.qualitos.core.offboarding.domain.StepReport;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Réalise le port de persistance ; archive et étapes rangées en JSON, relues par ce seul adaptateur. */
public class OffboardingRepositoryAdapter implements OffboardingRepository {

    private static final TypeReference<Map<Offboarding.Step, StepReport>> STEPS = new TypeReference<>() {
    };

    private final OffboardingJpaRepository repository;
    private final ObjectMapper json;

    public OffboardingRepositoryAdapter(OffboardingJpaRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @Override
    public Offboarding save(Offboarding o) {
        OffboardingJpaEntity e = repository.findById(o.id()).orElseGet(() -> new OffboardingJpaEntity(o.id()));
        e.setTargetTenantId(o.tenantId());
        e.setTenantName(o.tenantName());
        e.setTenantSlug(o.tenantSlug());
        e.setStatus(o.status().name());
        e.setExportRequestedAt(o.exportRequestedAt());
        e.setExportRequestedBy(o.exportRequestedBy());
        e.setExportedAt(o.exportedAt());
        e.setPurgeNotBefore(o.purgeNotBefore());
        e.setFailureReason(o.failureReason());
        e.setArchiveJson(o.archive() == null ? null : write(o.archive()));
        e.setPurgeStartedAt(o.purgeStartedAt());
        e.setPurgeStartedBy(o.purgeStartedBy());
        e.setStepsJson(o.steps().isEmpty() ? null : write(o.steps()));
        e.setPurgedAt(o.purgedAt());
        ErasureCertificate c = o.certificate();
        if (c != null) {
            e.setCertificatePdf(c.pdf());
            e.setCertificateSha256(c.sha256());
            e.setCertificateSignature(c.signatureEnvelope());
            e.setCertificateAnchorRef(c.anchorRef());
            e.setCertificateIssuedAt(c.issuedAt());
        }
        repository.save(e);
        return o;
    }

    @Override
    public Optional<Offboarding> findByTenant(UUID tenantId) {
        return repository.findByTargetTenantId(tenantId).map(this::toDomain);
    }

    Offboarding toDomain(OffboardingJpaEntity e) {
        Map<Offboarding.Step, StepReport> steps = e.getStepsJson() == null
                ? new EnumMap<>(Offboarding.Step.class) : read(e.getStepsJson(), STEPS);
        ErasureCertificate certificate = e.getCertificatePdf() == null ? null
                : new ErasureCertificate(e.getCertificatePdf(), e.getCertificateSha256(),
                e.getCertificateSignature(), e.getCertificateAnchorRef(), e.getCertificateIssuedAt());
        return Offboarding.restore(e.getId(), e.getTargetTenantId(), e.getTenantName(), e.getTenantSlug(),
                Offboarding.Status.valueOf(e.getStatus()), e.getExportRequestedAt(), e.getExportRequestedBy(),
                e.getExportedAt(), e.getPurgeNotBefore(), e.getFailureReason(),
                e.getArchiveJson() == null ? null : read(e.getArchiveJson(), ArchiveFacts.class),
                e.getPurgeStartedAt(), e.getPurgeStartedBy(), steps, e.getPurgedAt(), certificate);
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("fin de contrat illisible en JSON", ex);
        }
    }

    private <T> T read(String value, Class<T> type) {
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("fin de contrat illisible en JSON", ex);
        }
    }

    private <T> T read(String value, TypeReference<T> type) {
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("fin de contrat illisible en JSON", ex);
        }
    }
}

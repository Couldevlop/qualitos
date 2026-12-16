package com.openlab.qualitos.quality.offboarding.web;

import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;

import java.time.Instant;
import java.util.UUID;

/** Représentations exposées par la surface plateforme de fin de contrat. */
public final class OffboardingWebDto {

    private OffboardingWebDto() {
    }

    /** Un travail et son résultat, tel qu'api-core le lit. */
    public record Job(UUID jobId, UUID tenantId, String kind, String status, Instant startedAt,
                      Instant finishedAt, String failureReason, ExportReceipt export, PurgeReport purge) {
        public static Job of(OffboardingJob j) {
            return new Job(j.id(), j.targetTenantId(), j.kind().name(), j.status().name(), j.startedAt(),
                    j.finishedAt(), j.failureReason(), j.export(), j.purge());
        }
    }

    /** L'empreinte du certificat à sceller. */
    public record SealRequest(String sha256) {
    }
}

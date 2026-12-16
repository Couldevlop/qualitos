package com.openlab.qualitos.core.offboarding.web;

import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import com.openlab.qualitos.core.offboarding.domain.Offboarding;
import com.openlab.qualitos.core.offboarding.domain.StepReport;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** La fin de contrat telle que la console l'affiche. */
public record OffboardingView(UUID tenantId, String tenantName, String status, Instant exportRequestedAt,
                              Instant exportedAt, Instant purgeNotBefore, String failureReason, Archive archive,
                              Instant purgeStartedAt, Instant purgedAt, List<Step> steps, String certificateSha256,
                              boolean certificateAvailable) {

    public record Archive(String sha256, long sizeBytes, int fileCount, String manifestSha256) {
    }

    public record Step(String step, boolean done, Instant completedAt, long rows, long items) {
    }

    public record Link(String url, Instant expiresAt) {
    }

    public record PurgeRequest(String tenantName) {
    }

    public static OffboardingView of(Offboarding o) {
        ArchiveFacts a = o.archive();
        List<Step> steps = new ArrayList<>();
        for (Offboarding.Step s : Offboarding.Step.values()) {
            StepReport r = o.steps().get(s);
            steps.add(r == null ? new Step(s.name(), false, null, 0, 0)
                    : new Step(s.name(), true, r.completedAt(), r.total(), r.counts().size()));
        }
        return new OffboardingView(o.tenantId(), o.tenantName(), o.status().name(), o.exportRequestedAt(),
                o.exportedAt(), o.purgeNotBefore(), o.failureReason(),
                a == null ? null : new Archive(a.sha256(), a.sizeBytes(), a.fileCount(), a.manifestSha256()),
                o.purgeStartedAt(), o.purgedAt(), steps,
                o.certificate() == null ? null : o.certificate().sha256(), o.certificate() != null);
    }
}

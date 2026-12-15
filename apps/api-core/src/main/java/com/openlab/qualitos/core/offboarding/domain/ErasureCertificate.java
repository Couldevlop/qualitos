package com.openlab.qualitos.core.offboarding.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Le certificat d'effacement : le PDF, son empreinte, la signature hybride de
 * l'empreinte et la référence de son ancrage.
 */
public record ErasureCertificate(byte[] pdf, String sha256, String signatureEnvelope, String anchorRef,
                                 Instant issuedAt) {
    public ErasureCertificate {
        Objects.requireNonNull(pdf, "pdf");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(signatureEnvelope, "signatureEnvelope");
        Objects.requireNonNull(issuedAt, "issuedAt");
        pdf = pdf.clone();
    }

    @Override
    public byte[] pdf() {
        return pdf.clone();
    }
}

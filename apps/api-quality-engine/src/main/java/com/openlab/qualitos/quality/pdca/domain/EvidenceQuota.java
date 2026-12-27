package com.openlab.qualitos.quality.pdca.domain;

/** Les plafonds d'un dossier de preuves, refusés explicitement plutôt que contournés. */
public final class EvidenceQuota {

    /** Nombre de pièces par étape. */
    public static final int MAX_PER_STEP = 5;

    /** Poids cumulé par cycle : un cycle bien fourni ne doit pas peser un disque. */
    public static final long MAX_TOTAL_BYTES = 25L * 1024 * 1024;

    private EvidenceQuota() {}

    public static void requireRoomOnStep(long alreadyOnStep) {
        if (alreadyOnStep >= MAX_PER_STEP) {
            throw new PdcaStateException(
                    "This step already carries " + MAX_PER_STEP + " documents: remove one before adding another");
        }
    }

    public static void requireRoomOnCycle(long alreadyOnCycle, long added) {
        if (alreadyOnCycle + added > MAX_TOTAL_BYTES) {
            throw new PdcaStateException("Adding this file would exceed the "
                    + (MAX_TOTAL_BYTES / (1024 * 1024)) + " MB of evidence allowed on a PDCA cycle");
        }
    }
}

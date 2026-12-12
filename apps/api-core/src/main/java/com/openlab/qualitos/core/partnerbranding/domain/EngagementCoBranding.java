package com.openlab.qualitos.core.partnerbranding.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Ce que le client a décidé, sur UN accord, de la marque du cabinet sur ses
 * rapports.
 *
 * <p><b>Le client décide, pas le cabinet ni l'éditeur.</b> Le rapport est une
 * pièce du client : signée, ancrée, conservée chez lui, présentée à son
 * auditeur. Y faire figurer un tiers est donc son choix, accord par accord, et
 * ce choix se date et se signe. Tant qu'il n'a rien décidé, c'est non.
 *
 * <p>Les invariants tiennent ici et non dans le service : un second appelant
 * ne doit pas pouvoir accepter la marque d'un cabinet sur l'accord d'un autre
 * client, ni sur un accord refusé ou repris.
 */
public final class EngagementCoBranding {

    private final UUID engagementId;
    private final UUID tenantId;
    private final UUID firmId;
    private final EngagementState state;
    private boolean allowed;
    private UUID decidedBy;
    private Instant decidedAt;

    public EngagementCoBranding(UUID engagementId, UUID tenantId, UUID firmId, EngagementState state,
                                boolean allowed, UUID decidedBy, Instant decidedAt) {
        this.engagementId = Objects.requireNonNull(engagementId, "engagementId");
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
        this.firmId = Objects.requireNonNull(firmId, "firmId");
        this.state = Objects.requireNonNull(state, "state");
        this.allowed = allowed;
        this.decidedBy = decidedBy;
        this.decidedAt = decidedAt;
    }

    /** Un accord sur lequel le client ne s'est pas encore prononcé : non. */
    public static EngagementCoBranding undecided(UUID engagementId, UUID tenantId, UUID firmId,
                                                 EngagementState state) {
        return new EngagementCoBranding(engagementId, tenantId, firmId, state, false, null, null);
    }

    /**
     * Le client accepte ou retire la marque du cabinet sur ses rapports.
     *
     * @param requestingTenant le client du jeton de la personne qui décide
     * @throws PartnerBrandingNotFoundException si l'accord n'est pas celui de ce client
     * @throws CoBrandingConflictException      si l'on accepte sur un accord refusé ou repris
     */
    public void decide(UUID requestingTenant, boolean allow, UUID actor, Instant at) {
        if (!tenantId.equals(requestingTenant)) {
            throw new PartnerBrandingNotFoundException("Accord introuvable.");
        }
        if (allow && state.closed()) {
            throw new CoBrandingConflictException(
                    "Cet accord est refusé ou repris : il n'ouvre plus rien, ses rapports non plus.");
        }
        this.allowed = allow;
        this.decidedBy = actor;
        this.decidedAt = Objects.requireNonNull(at, "at");
    }

    /**
     * Vrai si un rapport de ce client, établi par ce cabinet, porte sa marque.
     * L'accord doit être accordé : un consentement donné sur une proposition ne
     * vaut qu'une fois l'accès ouvert.
     */
    public boolean coBrandsReportsOf(UUID reportTenant, UUID reportFirm) {
        return allowed && state == EngagementState.GRANTED
                && tenantId.equals(reportTenant) && firmId.equals(reportFirm);
    }

    public UUID engagementId() {
        return engagementId;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID firmId() {
        return firmId;
    }

    public EngagementState state() {
        return state;
    }

    public boolean allowed() {
        return allowed;
    }

    public UUID decidedBy() {
        return decidedBy;
    }

    public Instant decidedAt() {
        return decidedAt;
    }
}

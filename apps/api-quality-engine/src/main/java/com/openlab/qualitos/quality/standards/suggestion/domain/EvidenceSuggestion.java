package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Une proposition de rattacher une preuve existante à la clause équivalente
 * d'une autre norme adoptée.
 *
 * <p>Invariants portés ici, et non par le service qui l'orchestre :
 * <ul>
 *   <li>une suggestion naît « Suggéré » ({@link SuggestionStatus#PENDING}) et ne
 *       compte pour rien tant qu'une personne ne l'a pas acceptée ;</li>
 *   <li>une décision ne se prend qu'une fois ;</li>
 *   <li>un verdict partiel ne s'accepte que comme partiel : l'accepter en entier
 *       compterait comme couverte une clause que l'IA a dite incomplète ;</li>
 *   <li>un refus porte son motif ;</li>
 *   <li>un lien seulement « Liée » est consigné pour être signalé, jamais proposé.</li>
 * </ul>
 */
public final class EvidenceSuggestion {

    private final UUID id;
    private final UUID tenantId;
    private final SuggestionOrigin origin;
    private final SuggestionTarget target;
    private final Assessment assessment;
    private final Instant createdAt;
    private SuggestionStatus status;
    private UUID decidedBy;
    private Instant decidedAt;
    private RefusalReason refusalReason;

    @SuppressWarnings("java:S107") // une reconstitution reprend chaque colonne, sans détour
    private EvidenceSuggestion(UUID id, UUID tenantId, SuggestionOrigin origin, SuggestionTarget target,
                               Assessment assessment, SuggestionStatus status, Instant createdAt,
                               UUID decidedBy, Instant decidedAt, RefusalReason refusalReason) {
        if (id == null || tenantId == null || origin == null || target == null
                || status == null || createdAt == null) {
            throw new IllegalArgumentException("Une suggestion est complète ou n'est pas");
        }
        if (origin.clause().standardCode().equals(target.clause().standardCode())) {
            throw new IllegalArgumentException("Une suggestion vise une autre norme que celle de la preuve");
        }
        this.id = id;
        this.tenantId = tenantId;
        this.origin = origin;
        this.target = target;
        this.assessment = assessment;
        this.status = status;
        this.createdAt = createdAt;
        this.decidedBy = decidedBy;
        this.decidedAt = decidedAt;
        this.refusalReason = refusalReason;
    }

    /** Une suggestion à valider : lien Équivalente ou Couvre, et un verdict de l'IA. */
    public static EvidenceSuggestion propose(UUID id, UUID tenantId, SuggestionOrigin origin,
                                             SuggestionTarget target, Assessment assessment, Instant now) {
        if (!target.linkType().opensASuggestion()) {
            throw new IllegalArgumentException("Seuls les liens « Équivalente » et « Couvre » ouvrent une suggestion");
        }
        if (assessment == null) {
            throw new IllegalArgumentException("Une suggestion porte le verdict de l'IA");
        }
        return new EvidenceSuggestion(id, tenantId, origin, target, assessment,
                SuggestionStatus.PENDING, now, null, null, null);
    }

    /** Un lien seulement « Liée » : consigné pour être signalé, sans verdict ni décision. */
    public static EvidenceSuggestion tooWeak(UUID id, UUID tenantId, SuggestionOrigin origin,
                                             SuggestionTarget target, Instant now) {
        if (target.linkType().opensASuggestion()) {
            throw new IllegalArgumentException("Seul un lien « Liée » est trop faible");
        }
        return new EvidenceSuggestion(id, tenantId, origin, target, null,
                SuggestionStatus.NOT_PROPOSED, now, null, null, null);
    }

    /** Reconstitution depuis la persistance, sans rejouer les règles de création. */
    @SuppressWarnings("java:S107")
    public static EvidenceSuggestion rehydrate(UUID id, UUID tenantId, SuggestionOrigin origin,
                                               SuggestionTarget target, Assessment assessment,
                                               SuggestionStatus status, Instant createdAt,
                                               UUID decidedBy, Instant decidedAt,
                                               RefusalReason refusalReason) {
        return new EvidenceSuggestion(id, tenantId, origin, target, assessment, status, createdAt,
                decidedBy, decidedAt, refusalReason);
    }

    public void accept(UUID actor, Instant now) {
        requirePending();
        if (assessment.verdict() != SuggestionVerdict.FITS) {
            throw new SuggestionStateException("Un verdict partiel ne s'accepte que comme partiel");
        }
        decide(SuggestionStatus.ACCEPTED, actor, now, null);
    }

    public void acceptAsPartial(UUID actor, Instant now) {
        requirePending();
        decide(SuggestionStatus.ACCEPTED_PARTIAL, actor, now, null);
    }

    public void refuse(UUID actor, Instant now, RefusalReason reason) {
        requirePending();
        if (reason == null) {
            throw new SuggestionStateException("Un refus indique son motif");
        }
        decide(SuggestionStatus.REFUSED, actor, now, reason);
    }

    public boolean isPending() {
        return status == SuggestionStatus.PENDING;
    }

    /** Vrai pour tout ce qui a été proposé à une décision ; faux pour un lien trop faible. */
    public boolean isProposal() {
        return status != SuggestionStatus.NOT_PROPOSED;
    }

    private void requirePending() {
        if (!isPending()) {
            throw new SuggestionStateException("Cette suggestion a déjà fait l'objet d'une décision");
        }
    }

    private void decide(SuggestionStatus next, UUID actor, Instant now, RefusalReason reason) {
        if (actor == null || now == null) {
            throw new IllegalArgumentException("Une décision a un auteur et une date");
        }
        this.status = next;
        this.decidedBy = actor;
        this.decidedAt = now;
        this.refusalReason = reason;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public SuggestionOrigin getOrigin() { return origin; }
    public SuggestionTarget getTarget() { return target; }
    public Assessment getAssessment() { return assessment; }
    public SuggestionStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public UUID getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public RefusalReason getRefusalReason() { return refusalReason; }
}

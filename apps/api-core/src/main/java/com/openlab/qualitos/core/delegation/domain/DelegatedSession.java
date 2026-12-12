package com.openlab.qualitos.core.delegation.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * Une session déléguée : un consultant agit chez un client, pour une durée
 * bornée, au titre d'un accord que ce client a donné (ADR 0158).
 *
 * <p>Les invariants vivent ici et pas dans le service, pour qu'aucun second
 * appelant ne puisse les contourner :
 * <ul>
 *   <li>une session dure au plus {@link #MAX_DURATION}, et jamais au-delà du
 *       dernier jour de l'accord ;</li>
 *   <li>une session terminée ou échue ne se rouvre pas et ne se termine pas
 *       une seconde fois ;</li>
 *   <li>seul son titulaire la quitte, seul le client chez qui elle s'ouvre la
 *       reprend — et une session qui n'est pas la sienne est, pour l'appelant,
 *       introuvable.</li>
 * </ul>
 */
public final class DelegatedSession {

    /** La durée maximale d'une session, quelle que soit la fin de l'accord. */
    public static final Duration MAX_DURATION = Duration.ofHours(8);

    private final UUID id;
    private final AccessGrant grant;
    private final Instant openedAt;
    private final Instant expiresAt;
    private Instant endedAt;
    private UUID endedBy;
    private SessionEndReason endReason;

    private DelegatedSession(UUID id, AccessGrant grant, Instant openedAt, Instant expiresAt,
                             Instant endedAt, UUID endedBy, SessionEndReason endReason) {
        this.id = Objects.requireNonNull(id, "id");
        this.grant = Objects.requireNonNull(grant, "grant");
        this.openedAt = Objects.requireNonNull(openedAt, "openedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.endedAt = endedAt;
        this.endedBy = endedBy;
        this.endReason = endReason;
    }

    /**
     * Ouvre une session sur un accès vérifié.
     *
     * <p>L'échéance est la plus proche de deux bornes : huit heures après
     * l'ouverture, ou minuit à l'issue du dernier jour de l'accord, dans le
     * fuseau de l'horloge du serveur — celui dans lequel l'accord est daté.
     *
     * @throws DelegationRefusedException si l'accord ne laisse plus aucun temps
     */
    public static DelegatedSession open(UUID id, AccessGrant grant, Instant now, ZoneId zone) {
        Objects.requireNonNull(grant, "grant");
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(zone, "zone");
        if (grant.endsOn() == null) {
            throw new DelegationRefusedException(
                    "L'accord de ce client n'a pas de terme : aucune session ne s'ouvre dessus.");
        }
        Instant finAccord = grant.endsOn().plusDays(1).atStartOfDay(zone).toInstant();
        Instant plafond = now.plus(MAX_DURATION);
        Instant echeance = finAccord.isBefore(plafond) ? finAccord : plafond;
        if (!echeance.isAfter(now)) {
            throw new DelegationRefusedException(
                    "L'accord de ce client n'est plus en vigueur.", grant.tenantId());
        }
        return new DelegatedSession(id, grant, now, echeance, null, null, null);
    }

    /** Relit une session telle qu'elle a été enregistrée. */
    public static DelegatedSession restore(UUID id, AccessGrant grant, Instant openedAt,
                                           Instant expiresAt, Instant endedAt, UUID endedBy,
                                           SessionEndReason endReason) {
        if ((endedAt == null) != (endReason == null)) {
            throw new IllegalArgumentException("Une fin de session a toujours un motif, et réciproquement.");
        }
        return new DelegatedSession(id, grant, openedAt, expiresAt, endedAt, endedBy, endReason);
    }

    /** Vrai si la session ouvre encore quelque chose à cet instant. */
    public boolean isLiveAt(Instant now) {
        return endedAt == null && now.isBefore(expiresAt);
    }

    /** L'état de la session à cet instant. */
    public SessionStatus statusAt(Instant now) {
        if (endReason == SessionEndReason.REVOKED_BY_CUSTOMER) {
            return SessionStatus.REVOKED;
        }
        if (endReason == SessionEndReason.CLOSED_BY_DELEGATE) {
            return SessionStatus.CLOSED;
        }
        return now.isBefore(expiresAt) ? SessionStatus.OPEN : SessionStatus.EXPIRED;
    }

    /**
     * Vérifie qu'une requête peut passer par cette session.
     *
     * @param accountId le compte du jeton Keycloak de la requête
     * @param write     vrai si la requête écrit
     */
    public void admit(UUID accountId, boolean write, Instant now) {
        if (!grant.accountId().equals(accountId)) {
            throw new DelegationRefusedException(
                    "Ce jeton de délégation n'appartient pas au compte connecté.", grant.tenantId());
        }
        if (!isLiveAt(now)) {
            throw new DelegationRefusedException(
                    statusAt(now) == SessionStatus.REVOKED
                            ? "Le client a repris cette session."
                            : "Cette session déléguée est terminée.",
                    grant.tenantId());
        }
        if (write && !grant.scope().permitsWrite()) {
            throw new DelegationRefusedException(
                    "Ce client vous a accordé la lecture, pas l'intervention.", grant.tenantId());
        }
    }

    /** Le titulaire quitte sa session. */
    public void closeByDelegate(UUID accountId, Instant now) {
        if (!grant.accountId().equals(accountId)) {
            throw new DelegatedSessionNotFoundException(id);
        }
        end(accountId, SessionEndReason.CLOSED_BY_DELEGATE, now);
    }

    /** L'administrateur du client reprend la session. */
    public void revokeByCustomer(UUID tenantId, UUID actor, Instant now) {
        if (!grant.tenantId().equals(tenantId)) {
            throw new DelegatedSessionNotFoundException(id);
        }
        end(actor, SessionEndReason.REVOKED_BY_CUSTOMER, now);
    }

    /** Vrai si la session s'ouvre chez ce client. */
    public boolean belongsToTenant(UUID tenantId) {
        return grant.tenantId().equals(tenantId);
    }

    private void end(UUID actor, SessionEndReason reason, Instant now) {
        if (!isLiveAt(now)) {
            throw new DelegatedSessionEndedException(id);
        }
        this.endedAt = now;
        this.endedBy = actor;
        this.endReason = reason;
    }

    public UUID id() {
        return id;
    }

    public AccessGrant grant() {
        return grant;
    }

    public UUID tenantId() {
        return grant.tenantId();
    }

    public UUID engagementId() {
        return grant.engagementId();
    }

    public UUID accountId() {
        return grant.accountId();
    }

    public DelegationScope scope() {
        return grant.scope();
    }

    public Instant openedAt() {
        return openedAt;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant endedAt() {
        return endedAt;
    }

    public UUID endedBy() {
        return endedBy;
    }

    public SessionEndReason endReason() {
        return endReason;
    }
}

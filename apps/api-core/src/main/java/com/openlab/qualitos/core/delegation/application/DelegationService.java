package com.openlab.qualitos.core.delegation.application;

import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationAudit;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationClaims;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationTokens;
import com.openlab.qualitos.core.delegation.application.DelegationPorts.PartnerAccess;
import com.openlab.qualitos.core.delegation.application.DelegationViews.Introspection;
import com.openlab.qualitos.core.delegation.application.DelegationViews.OpenedSession;
import com.openlab.qualitos.core.delegation.application.DelegationViews.ResolvedDelegation;
import com.openlab.qualitos.core.delegation.application.DelegationViews.SessionView;
import com.openlab.qualitos.core.delegation.domain.AccessGrant;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionNotFoundException;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionRepository;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Ouvrir, vérifier et clore une session déléguée (ADR 0158).
 *
 * <p>Classe simple, sans annotation de cadre : la transaction se pose au
 * contrôleur ({@code CLAUDE.md} §18.3 règle 5).
 *
 * <p><b>Le client ne vient jamais de l'appelant.</b> À l'ouverture, il vient
 * de l'accord relu en base ; ensuite, d'un jeton signé par ce service, dont le
 * {@code sub} doit être celui du jeton Keycloak de la même requête.
 */
public class DelegationService {

    private final DelegatedSessionRepository sessions;
    private final PartnerAccess access;
    private final DelegationTokens tokens;
    private final DelegationAudit audit;
    private final Clock clock;
    private final Supplier<UUID> ids;

    public DelegationService(DelegatedSessionRepository sessions, PartnerAccess access,
                             DelegationTokens tokens, DelegationAudit audit, Clock clock,
                             Supplier<UUID> ids) {
        this.sessions = Objects.requireNonNull(sessions);
        this.access = Objects.requireNonNull(access);
        this.tokens = Objects.requireNonNull(tokens);
        this.audit = Objects.requireNonNull(audit);
        this.clock = Objects.requireNonNull(clock);
        this.ids = Objects.requireNonNull(ids);
    }

    // ---------- côté consultant ----------

    /** Ouvre une session chez le client de cet accord, si l'accès y est ouvert aujourd'hui. */
    public OpenedSession open(UUID accountId, UUID engagementId) {
        if (accountId == null) {
            throw new DelegationRefusedException("Aucun compte authentifié.");
        }
        AccessGrant grant = access.grantFor(accountId, engagementId);
        Instant now = clock.instant();
        DelegatedSession session = sessions.save(
                DelegatedSession.open(ids.get(), grant, now, clock.getZone()));
        audit.opened(session);
        return new OpenedSession(SessionView.of(session, now), tokens.issue(session));
    }

    /** Les sessions encore ouvertes de ce compte. */
    public List<SessionView> liveSessionsOf(UUID accountId) {
        if (accountId == null) {
            return List.of();
        }
        Instant now = clock.instant();
        return sessions.findLiveByAccount(accountId, now).stream()
                .map(s -> SessionView.of(s, now))
                .toList();
    }

    /** Le titulaire quitte sa session. */
    public SessionView close(UUID accountId, UUID sessionId) {
        DelegatedSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new DelegatedSessionNotFoundException(sessionId));
        Instant now = clock.instant();
        session.closeByDelegate(accountId, now);
        DelegatedSession saved = sessions.save(session);
        audit.closed(saved);
        return SessionView.of(saved, now);
    }

    // ---------- côté client ----------

    /** Les sessions ouvertes chez ce client, en cours ou passées. */
    public List<SessionView> sessionsOf(UUID tenantId) {
        Instant now = clock.instant();
        return sessions.findByTenant(tenantId).stream()
                .map(s -> SessionView.of(s, now))
                .toList();
    }

    /** L'administrateur du client reprend une session. */
    public SessionView revoke(UUID tenantId, UUID sessionId, UUID actor) {
        DelegatedSession session = sessions.findById(sessionId)
                .orElseThrow(() -> new DelegatedSessionNotFoundException(sessionId));
        Instant now = clock.instant();
        session.revokeByCustomer(tenantId, actor, now);
        DelegatedSession saved = sessions.save(session);
        audit.revoked(saved);
        return SessionView.of(saved, now);
    }

    // ---------- à chaque requête déléguée ----------

    /**
     * Admet une requête déléguée, ou lève avec la raison.
     *
     * <p>Rejoue tout, sans rien garder d'une requête à l'autre : la signature et
     * l'échéance du jeton, l'identité de son titulaire, l'état de la session,
     * les trois conditions vivantes de l'accord, et la portée.
     *
     * @param bearerAccountId le {@code sub} du jeton Keycloak validé de la requête
     * @param token           le jeton de délégation présenté
     * @param write           vrai si la requête écrit
     */
    public ResolvedDelegation resolve(UUID bearerAccountId, String token, boolean write) {
        if (bearerAccountId == null) {
            throw new DelegationRefusedException("Aucun compte authentifié.");
        }
        if (token == null || token.isBlank()) {
            throw new DelegationRefusedException("Aucun jeton de délégation.");
        }
        DelegationClaims claims = tokens.verify(token.strip());
        DelegatedSession session = sessions.findById(claims.sessionId())
                .filter(s -> s.belongsToTenant(claims.tenantId()))
                .orElseThrow(() -> new DelegationRefusedException(
                        "Cette session déléguée n'existe pas.", claims.tenantId()));
        Instant now = clock.instant();
        session.admit(bearerAccountId, write, now);
        UUID accordEnVigueur;
        try {
            accordEnVigueur = access.recheck(bearerAccountId, session.tenantId(), write);
        } catch (DelegationRefusedException e) {
            // La raison vient du domaine partenaire ; le client, lui, est sûr.
            throw new DelegationRefusedException(e.getMessage(), session.tenantId());
        }
        if (!accordEnVigueur.equals(session.engagementId())) {
            throw new DelegationRefusedException(
                    "L'accord qui fondait cette session a été repris : ouvrez-en une nouvelle.",
                    session.tenantId());
        }
        return ResolvedDelegation.of(session);
    }

    /**
     * La même vérification, rendue comme une réponse et non comme une erreur :
     * c'est ce que lit le moteur qualité, qui consigne aussi les refus.
     */
    public Introspection introspect(UUID bearerAccountId, String token, boolean write) {
        try {
            return Introspection.active(resolve(bearerAccountId, token, write));
        } catch (DelegationRefusedException e) {
            return Introspection.inactive(e.getMessage(), e.tenantId().orElse(null));
        }
    }
}

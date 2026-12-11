package com.openlab.qualitos.core.delegation.application;

import com.openlab.qualitos.core.delegation.domain.DelegateKind;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.delegation.domain.DelegationScope;
import com.openlab.qualitos.core.delegation.domain.SessionEndReason;
import com.openlab.qualitos.core.delegation.domain.SessionStatus;

import java.time.Instant;
import java.util.UUID;

/** Les types que rend le service de délégation : ni entité, ni type du cadre. */
public final class DelegationViews {

    private DelegationViews() {
    }

    /** Une session, telle que la voient son titulaire et le client. */
    public record SessionView(
            UUID id,
            UUID tenantId,
            String tenantName,
            UUID engagementId,
            UUID firmId,
            String firmName,
            DelegateKind kind,
            String consultantName,
            DelegationScope scope,
            Instant openedAt,
            Instant expiresAt,
            Instant endedAt,
            SessionEndReason endReason,
            SessionStatus status) {

        static SessionView of(DelegatedSession s, Instant now) {
            return new SessionView(s.id(), s.tenantId(), s.grant().tenantName(), s.engagementId(),
                    s.grant().firmId(), s.grant().firmName(), s.grant().kind(),
                    s.grant().consultantName(), s.scope(), s.openedAt(), s.expiresAt(),
                    s.endedAt(), s.endReason(), s.statusAt(now));
        }
    }

    /** Une session qui vient de s'ouvrir, avec le jeton qui la désigne. */
    public record OpenedSession(SessionView session, String token) {
    }

    /**
     * Une requête déléguée admise : ce dont les deux services ont besoin pour
     * poser le client, le rôle et l'acteur réel.
     */
    public record ResolvedDelegation(
            UUID sessionId,
            UUID tenantId,
            UUID accountId,
            String consultantName,
            UUID firmId,
            String firmName,
            DelegateKind kind,
            UUID engagementId,
            DelegationScope scope,
            Instant expiresAt) {

        static ResolvedDelegation of(DelegatedSession s) {
            return new ResolvedDelegation(s.id(), s.tenantId(), s.accountId(),
                    s.grant().consultantName(), s.grant().firmId(), s.grant().firmName(),
                    s.grant().kind(), s.engagementId(), s.scope(), s.expiresAt());
        }

        /** Le rôle métier que porte la session (ADR 0158 §5). */
        public String businessRole() {
            return scope.businessRole();
        }
    }

    /**
     * La réponse à une introspection (RFC 7662 dans l'esprit) : active ou non,
     * et pourquoi.
     *
     * @param tenantId le client, y compris pour un refus, quand la signature du
     *                 jeton a été vérifiée ; nul sinon
     */
    public record Introspection(boolean active, String reason, UUID tenantId,
                                ResolvedDelegation delegation) {

        static Introspection active(ResolvedDelegation d) {
            return new Introspection(true, null, d.tenantId(), d);
        }

        static Introspection inactive(String reason, UUID tenantId) {
            return new Introspection(false, reason, tenantId, null);
        }
    }
}

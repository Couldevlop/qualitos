package com.openlab.qualitos.core.delegation.infrastructure;

import com.openlab.qualitos.core.delegation.application.DelegationPorts.DelegationAudit;
import com.openlab.qualitos.core.delegation.domain.DelegatedSession;
import com.openlab.qualitos.core.platformaudit.PlatformAuditAction;
import com.openlab.qualitos.core.platformaudit.PlatformAuditService;

/**
 * Consigne l'ouverture et la fin d'une session dans la piste de la plateforme
 * (ADR 0109), à côté des décisions du client sur l'accord qu'elle utilise.
 *
 * <p>Pas de nom de personne dans le détail : ce journal sort de la plateforme
 * (§22 règle 9). Les identifiants suffisent à retrouver la ligne de session,
 * qui porte les noms figés.
 */
public class PlatformAuditDelegationAdapter implements DelegationAudit {

    private static final String TARGET = "delegated_session";

    private final PlatformAuditService trail;

    public PlatformAuditDelegationAdapter(PlatformAuditService trail) {
        this.trail = trail;
    }

    @Override
    public void opened(DelegatedSession s) {
        trail.record(PlatformAuditAction.PARTNER_SESSION_OPENED, TARGET, s.id(), s.tenantId(),
                "Session deleguee ouverte : cabinet " + s.grant().firmId() + ", portee " + s.scope()
                        + ", jusqu'a " + s.expiresAt(),
                detail(s));
    }

    @Override
    public void closed(DelegatedSession s) {
        trail.record(PlatformAuditAction.PARTNER_SESSION_CLOSED, TARGET, s.id(), s.tenantId(),
                "Session deleguee quittee par son titulaire", detail(s));
    }

    @Override
    public void revoked(DelegatedSession s) {
        trail.record(PlatformAuditAction.PARTNER_SESSION_REVOKED, TARGET, s.id(), s.tenantId(),
                "Session deleguee reprise par le client", detail(s));
    }

    private static String detail(DelegatedSession s) {
        return "{\"engagementId\":\"" + s.engagementId() + "\",\"firmId\":\"" + s.grant().firmId()
                + "\",\"kind\":\"" + s.grant().kind() + "\",\"consultantId\":\""
                + s.grant().consultantId() + "\",\"scope\":\"" + s.scope()
                + "\",\"expiresAt\":\"" + s.expiresAt() + "\"}";
    }
}

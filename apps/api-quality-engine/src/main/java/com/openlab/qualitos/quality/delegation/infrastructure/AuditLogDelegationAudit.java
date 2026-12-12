package com.openlab.qualitos.quality.delegation.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.DelegationAudit;
import com.openlab.qualitos.quality.delegation.application.DelegationPorts.RequestFacts;
import com.openlab.qualitos.quality.delegation.domain.DelegatedPrincipal;
import com.openlab.qualitos.quality.delegation.domain.DelegatedRequestPolicy;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Les requêtes déléguées dans la piste d'audit chaînée du client
 * ({@code audit_events}), celle que son administrateur lit (ADR 0158 §6).
 *
 * <p>{@code actor_type = EXTERNAL}, l'acteur réel en {@code actor_user_id}, et
 * le cabinet nommé dans le résumé : « agi par X (cabinet Y) pour le compte du
 * client ». Aucune colonne n'est ajoutée à la table, donc l'empreinte des
 * événements déjà écrits ne change pas.
 *
 * <p>{@link AuditEventService#recordForTenant} est transactionnel : appelé hors
 * de toute transaction, après la requête, l'événement est écrit dans la sienne,
 * et une écriture métier annulée laisse quand même sa trace.
 */
public class AuditLogDelegationAudit implements DelegationAudit {

    static final String RESOURCE_TYPE = "delegated_session";
    static final String READ = "delegation.read";
    static final String WRITE = "delegation.write";
    static final String REFUSED = "delegation.refused";

    private static final int SUMMARY_MAX = 500;
    private static final int IP_MAX = 64;
    private static final int AGENT_MAX = 500;

    private final AuditEventService events;
    private final ObjectMapper json;

    public AuditLogDelegationAudit(AuditEventService events, ObjectMapper json) {
        this.events = events;
        this.json = json;
    }

    @Override
    public void served(DelegatedPrincipal p, RequestFacts r, int status) {
        String action = DelegatedRequestPolicy.isWrite(r.method()) ? WRITE : READ;
        String resume = r.method() + " " + r.path() + " -> " + status + " : " + p.actorLabel()
                + " pour le compte du client, session " + (p.scope().permitsWrite() ? "en intervention" : "en lecture");
        record(p.tenantId(), p.accountId(), p.sessionId(), action, resume, payload(p, r, status, null), r);
    }

    @Override
    public void refused(UUID tenantId, UUID accountId, DelegatedPrincipal p, RequestFacts r, String reason) {
        String qui = p == null ? "compte " + accountId : p.actorLabel();
        String resume = r.method() + " " + r.path() + " refusée : " + qui + " — " + reason;
        record(tenantId, accountId, p == null ? null : p.sessionId(), REFUSED, resume,
                payload(p, r, null, reason), r);
    }

    private void record(UUID tenantId, UUID accountId, UUID sessionId, String action, String resume,
                        String payload, RequestFacts r) {
        events.recordForTenant(tenantId, new AuditEventDto.RecordEventRequest(
                null, ActorType.EXTERNAL, accountId, action, RESOURCE_TYPE, sessionId,
                cut(resume, SUMMARY_MAX), payload, cut(r.ipAddress(), IP_MAX), cut(r.userAgent(), AGENT_MAX)));
    }

    private String payload(DelegatedPrincipal p, RequestFacts r, Integer status, String reason) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (p != null) {
            m.put("sessionId", p.sessionId());
            m.put("engagementId", p.engagementId());
            m.put("firmId", p.firmId());
            m.put("firmName", p.firmName());
            m.put("kind", p.kind());
            m.put("consultantName", p.consultantName());
            m.put("scope", p.scope());
        }
        m.put("method", r.method());
        m.put("path", r.path());
        if (status != null) {
            m.put("status", status);
        }
        if (reason != null) {
            m.put("reason", reason);
        }
        try {
            return json.writeValueAsString(m);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Le détail de l'événement d'audit n'a pas pu être écrit.", e);
        }
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}

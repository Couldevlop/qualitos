package com.openlab.qualitos.quality.airouting.infrastructure;

import com.openlab.qualitos.quality.airouting.application.AiProviderKeyAuditPublisher;
import com.openlab.qualitos.quality.airouting.domain.AiKeyScope;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;

import java.util.UUID;

/**
 * Inscrit au journal chaîné la pose, le remplacement et le retrait d'une clé de
 * fournisseur (ADR 0169). La charge utile porte la portée, le fournisseur et les
 * quatre derniers caractères : de quoi reconnaître la clé devant un auditeur,
 * jamais de quoi la reconstituer. Ni la clé ni son chiffré n'y figurent.
 */
public class AuditLogAiProviderKeyPublisher implements AiProviderKeyAuditPublisher {

    static final String RESOURCE = "ai-provider-key";
    static final String STORED = "ai.provider-key.stored";
    static final String REPLACED = "ai.provider-key.replaced";
    static final String REMOVED = "ai.provider-key.removed";

    private final AuditEventService auditEvents;

    public AuditLogAiProviderKeyPublisher(AuditEventService auditEvents) {
        this.auditEvents = auditEvents;
    }

    @Override
    public void stored(UUID journalTenant, AiKeyScope scope, UUID tenantId, AiProvider provider,
                       String lastFour, boolean replaced, UUID actor) {
        auditEvents.recordForTenant(journalTenant, new AuditEventDto.RecordEventRequest(
                null, ActorType.USER, actor, replaced ? REPLACED : STORED, RESOURCE, tenantId,
                label(scope, provider) + (replaced ? " : remplacée" : " : enregistrée"),
                payload(scope, provider, lastFour), null, null));
    }

    @Override
    public void removed(UUID journalTenant, AiKeyScope scope, UUID tenantId, AiProvider provider,
                        String lastFour, UUID actor) {
        auditEvents.recordForTenant(journalTenant, new AuditEventDto.RecordEventRequest(
                null, ActorType.USER, actor, REMOVED, RESOURCE, tenantId,
                label(scope, provider) + " : retirée", payload(scope, provider, lastFour), null, null));
    }

    private static String label(AiKeyScope scope, AiProvider provider) {
        return (scope == AiKeyScope.PLATFORM ? "Clé de plateforme " : "Clé du client ") + provider.wireName();
    }

    /** Valeurs tirées d'énumérations et de quatre caractères ASCII visibles déjà validés. */
    private static String payload(AiKeyScope scope, AiProvider provider, String lastFour) {
        String safeLastFour = lastFour.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"scope\":\"" + scope.name() + "\",\"provider\":\"" + provider.wireName()
                + "\",\"lastFour\":\"" + safeLastFour + "\"}";
    }
}

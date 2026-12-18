package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.derogation.application.DirectoryUnavailableException;
import com.openlab.qualitos.quality.ims.domain.port.TenantStandardCodesProvider;
import com.openlab.qualitos.quality.procedure.application.ActorProvider;
import com.openlab.qualitos.quality.procedure.application.DirectoryPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureAuditPort;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import com.openlab.qualitos.quality.procedure.application.ProcedureSealPort;
import com.openlab.qualitos.quality.procedure.application.TenantNormsPort;
import com.openlab.qualitos.quality.procedure.application.TenantProvider;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Les adaptateurs de contexte du module : client et acteur lus du jeton, journal
 * chaîné, scellement, annuaire et normes adoptées — chacun délègue à l'outillage
 * commun de la plateforme, sans le dupliquer.
 */
final class ProcedureContextAdapters {

    private ProcedureContextAdapters() {
    }

    /** Le client du jeton validé, jamais du corps (§18.2 #2). */
    static final class Tenant implements TenantProvider {
        @Override
        public UUID requireTenantId() {
            if (!TenantContext.hasTenant()) {
                throw new MissingTenantContextException();
            }
            return UUID.fromString(TenantContext.getTenantId());
        }
    }

    /** L'utilisateur du jeton : son compte et son nom affiché. */
    static final class Actor implements ActorProvider {
        @Override
        public UUID currentUserId() {
            return CurrentUser.requireUserId();
        }

        @Override
        public String currentUserName() {
            return CurrentUser.displayName().orElse("");
        }
    }

    /** Le journal chaîné du client. L'acteur est celui que le service a lu du jeton. */
    static final class Audit implements ProcedureAuditPort {
        static final String RESOURCE_TYPE = "procedure";
        private final AuditEventService events;

        Audit(AuditEventService events) {
            this.events = events;
        }

        @Override
        public void record(UUID tenantId, UUID actorId, String action, UUID procedureId, String summary) {
            events.recordForTenant(tenantId, new AuditEventDto.RecordEventRequest(null,
                    actorId == null ? ActorType.SYSTEM : ActorType.USER, actorId, action, RESOURCE_TYPE,
                    procedureId, summary, null, null, null));
        }
    }

    /**
     * Signature hybride (Ed25519 + ML-DSA) de l'empreinte approuvée, puis ancrage par le
     * port commun — comme le rapport 8D et le plan de surveillance. Seule l'empreinte
     * part sur la chaîne.
     */
    static final class Seal implements ProcedureSealPort {
        /** Contexte propre : une signature de procédure ne se fait pas passer pour une autre. */
        static final String SIGN_CONTEXT = "procedure";
        private final HybridSignatureService signer;
        private final BlockchainAnchorPort blockchain;

        Seal(HybridSignatureService signer, BlockchainAnchorPort blockchain) {
            this.signer = signer;
            this.blockchain = blockchain;
        }

        @Override
        public ProcedureSealPort.Seal seal(UUID tenantId, String sha256Hex) {
            SignatureEnvelope envelope = signer.sign(SIGN_CONTEXT, sha256Hex.getBytes(StandardCharsets.UTF_8));
            // L'ancrage vient après la signature : on n'ancre pas ce qu'on n'a pas su signer.
            String txRef = blockchain.submitRoot(tenantId, sha256Hex);
            return new ProcedureSealPort.Seal(envelope.encode(), txRef);
        }
    }

    /**
     * L'annuaire du client, lu dans {@code api-core} par l'adaptateur commun
     * (ADR 0091). Un compte absent rend vide ; un annuaire injoignable lève.
     */
    static final class Directory implements DirectoryPort {
        private final com.openlab.qualitos.quality.derogation.application.DirectoryPort core;

        Directory(com.openlab.qualitos.quality.derogation.application.DirectoryPort core) {
            this.core = core;
        }

        @Override
        public Optional<Person> find(UUID accountId) {
            try {
                return core.displayNameOf(accountId)
                        .map(name -> new Person(name, core.emailOf(accountId).orElse("")));
            } catch (DirectoryUnavailableException e) {
                throw new ProcedureDirectoryUnavailableException(e.getMessage(), e);
            }
        }
    }

    /** Les codes des normes adoptées par le client (Standards Hub). */
    static final class Norms implements TenantNormsPort {
        private final TenantStandardCodesProvider provider;

        Norms(TenantStandardCodesProvider provider) {
            this.provider = provider;
        }

        @Override
        public List<String> adoptedStandardCodes() {
            return provider.findAdoptedStandardCodes().stream().distinct().sorted().toList();
        }
    }
}

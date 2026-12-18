package com.openlab.qualitos.quality.procedure.infrastructure;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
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
import com.openlab.qualitos.quality.procedure.application.ProcedureTransactions;
import com.openlab.qualitos.quality.procedure.application.SourceScreeningPort;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.openlab.qualitos.quality.procedure.application.TenantNormsPort;
import com.openlab.qualitos.quality.procedure.application.TenantProvider;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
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
        public ProcedureSealPort.Seal seal(UUID tenantId, UUID procedureId, String version, String sha256Hex) {
            String message = signedMessage(tenantId, procedureId, version, sha256Hex);
            SignatureEnvelope envelope = signer.sign(SIGN_CONTEXT, message.getBytes(StandardCharsets.UTF_8));
            // L'ancrage vient après la signature : on n'ancre pas ce qu'on n'a pas su signer.
            // La chaîne reçoit l'empreinte du contenu approuvé, recalculable depuis le document.
            String txRef = blockchain.submitRoot(tenantId, sha256Hex);
            return new ProcedureSealPort.Seal(envelope.encode(), txRef);
        }

        /** Le message signé, mot pour mot celui que la GED revérifie. */
        static String signedMessage(UUID tenantId, UUID procedureId, String version, String sha256Hex) {
            return SIGN_CONTEXT + ":" + tenantId + ":" + procedureId + ":" + version + ":" + sha256Hex;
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

    /**
     * Le filtrage anti-injection par source, par la passerelle IA (même filtre que
     * {@code /v1/ai/complete}). Une réponse mal formée lève : le service traite alors
     * le filtrage comme indisponible.
     */
    static final class Screening implements SourceScreeningPort {
        private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Screening.class);
        private final AiGatewayClient ai;

        Screening(AiGatewayClient ai) {
            this.ai = ai;
        }

        @Override
        public List<Boolean> suspicious(List<String> fragments) {
            try {
                Object raw = ai.screenPrompts(fragments).get("results");
                if (!(raw instanceof List<?> results) || results.size() != fragments.size()) {
                    throw new IllegalStateException("Réponse de filtrage inattendue");
                }
                List<Boolean> out = new ArrayList<>();
                for (Object r : results) {
                    if (!(r instanceof Map<?, ?> m) || !(m.get("suspicious") instanceof Boolean b)) {
                        throw new IllegalStateException("Verdict de filtrage inattendu");
                    }
                    out.add(b);
                }
                return List.copyOf(out);
            } catch (RuntimeException e) {
                // Les sources extérieures sont alors écartées : la rédaction le dit au journal.
                LOG.warn("Filtrage anti-injection des sources indisponible ({})", e.getClass().getSimpleName());
                throw e;
            }
        }
    }

    /**
     * La transaction d'écriture du service, par le gestionnaire de transactions de
     * Spring : rejointe si une transaction est déjà ouverte, ouverte sinon.
     */
    static final class Transactions implements ProcedureTransactions {
        private final TransactionTemplate template;

        Transactions(PlatformTransactionManager manager) {
            this.template = new TransactionTemplate(manager);
        }

        @Override
        public <T> T write(Supplier<T> work) {
            return template.execute(status -> work.get());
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

package com.openlab.qualitos.quality.docs.sealed.application;

import com.openlab.qualitos.quality.docs.sealed.domain.SealVerifier;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRecord;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRepository;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedGedVersion;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * L'entrée de la GED pour une approbation scellée et ancrée hors d'elle (ADR 0168).
 *
 * <p>Point d'entrée EN PROCESSUS seulement : aucun contrôleur ne l'expose en
 * écriture. Le module appelant (« Nouveau processus ») vérifie d'abord le sceau
 * par {@link #verify}, AVANT tout dépôt dans la GED ; puis, la version créée et son
 * fichier joint, il la fait accepter par {@link #accept}, qui revérifie tout.
 * Un sceau invérifiable fait tout refuser : rien n'est approuvé ni publié.
 */
public class SealedApprovalService {

    static final String ACTION = "document.version.sealed_approval.accepted";

    private final SealedApprovalRepository repository;
    private final SealVerifier verifier;
    private final GedLifecyclePort lifecycle;
    private final SealedApprovalAuditPort audit;
    private final TenantProvider tenants;
    private final ActorProvider actors;
    private final Clock clock;

    public SealedApprovalService(SealedApprovalRepository repository, SealVerifier verifier,
                                 GedLifecyclePort lifecycle, SealedApprovalAuditPort audit,
                                 TenantProvider tenants, ActorProvider actors, Clock clock) {
        this.repository = repository;
        this.verifier = verifier;
        this.lifecycle = lifecycle;
        this.audit = audit;
        this.tenants = tenants;
        this.actors = actors;
        this.clock = clock;
    }

    /** Vérifie le sceau sans rien écrire : à appeler avant tout dépôt. */
    public void verify(SealedApproval approval) {
        if (approval == null) {
            throw new SealedApprovalRefusedException("Aucune approbation scellée présentée.");
        }
        approval.verify(tenants.requireTenantId(), verifier);
    }

    /**
     * Accepte l'approbation scellée sur une version déposée : la preuve est
     * conservée, la version passe approuvée puis publiée, et l'acceptation entre au
     * journal d'audit du client.
     */
    public SealedApprovalView accept(UUID documentId, UUID versionId, SealedApproval approval) {
        UUID tenant = tenants.requireTenantId();
        UUID actor = actors.currentUserId();
        SealedGedVersion version = repository.findVersion(tenant, documentId, versionId)
                .orElseThrow(() -> new SealedDocumentNotFoundException(versionId));
        SealedApprovalRecord record = version.acceptSealedApproval(approval, verifier, actor, clock.instant());
        repository.save(record);
        lifecycle.approveAndPublish(documentId, versionId, approval.lastSignatory().accountId(),
                approval.approvedAt());
        audit.record(tenant, actor, ACTION, documentId,
                "Version v" + record.versionNumber() + " approuvée et scellée dans Nouveau processus ("
                        + approval.source().prefix() + " " + approval.sourceVersion() + ")",
                "{\"versionId\":\"" + versionId + "\",\"sealedHash\":\"" + approval.sealedHash()
                        + "\",\"sourceId\":\"" + approval.sourceId() + "\",\"signatories\":"
                        + approval.signatories().size() + "}");
        return SealedApprovalView.of(record);
    }

    /** Les preuves d'approbation scellée d'un document du client. */
    public List<SealedApprovalView> list(UUID documentId) {
        UUID tenant = tenants.requireTenantId();
        if (!repository.documentExists(tenant, documentId)) {
            throw new SealedDocumentNotFoundException(documentId);
        }
        return repository.findByDocument(tenant, documentId).stream().map(SealedApprovalView::of).toList();
    }
}

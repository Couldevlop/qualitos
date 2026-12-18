package com.openlab.qualitos.quality.docs.sealed.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Une version de la GED vue sous l'angle de l'approbation scellée : ce qu'il faut
 * savoir d'elle pour décider si elle peut la recevoir.
 *
 * <p>Règles (ADR 0168) :
 * <ul>
 *   <li>seul un document de type PROCÉDURE, non archivé, reçoit une approbation
 *       scellée ;</li>
 *   <li>la version est un brouillon qui porte son fichier — on approuve sur pièce,
 *       comme dans le circuit ordinaire — et n'a pas déjà reçu de sceau ;</li>
 *   <li>le sceau se vérifie entièrement ({@link SealedApproval#verify}).</li>
 * </ul>
 * La règle « l'auteur ne signe pas » du circuit ordinaire ne s'applique pas ici :
 * l'approbation a été recueillie hors de la GED, et le rédacteur peut y avoir signé
 * seul (décision des fondateurs).
 */
public final class SealedGedVersion {

    private final UUID tenantId;
    private final UUID documentId;
    private final UUID versionId;
    private final int versionNumber;
    private final boolean procedureDocument;
    private final boolean documentArchived;
    private final boolean draft;
    private final boolean hasFile;
    private final boolean alreadySealed;

    public SealedGedVersion(UUID tenantId, UUID documentId, UUID versionId, int versionNumber,
                            boolean procedureDocument, boolean documentArchived, boolean draft, boolean hasFile,
                            boolean alreadySealed) {
        this.tenantId = tenantId;
        this.documentId = documentId;
        this.versionId = versionId;
        this.versionNumber = versionNumber;
        this.procedureDocument = procedureDocument;
        this.documentArchived = documentArchived;
        this.draft = draft;
        this.hasFile = hasFile;
        this.alreadySealed = alreadySealed;
    }

    /**
     * Accepte l'approbation scellée : rend la preuve à conserver. La version passe
     * alors approuvée puis publiée.
     *
     * @throws SealedApprovalRefusedException si la version ne peut pas la recevoir
     *                                        ou si le sceau ne se vérifie pas
     */
    public SealedApprovalRecord acceptSealedApproval(SealedApproval approval, SealVerifier verifier,
                                                     UUID actorId, Instant now) {
        if (approval == null) {
            throw new SealedApprovalRefusedException("Aucune approbation scellée présentée.");
        }
        if (!procedureDocument) {
            throw new SealedApprovalRefusedException("Seul un document de type procédure reçoit une approbation scellée.");
        }
        if (documentArchived) {
            throw new SealedApprovalRefusedException("Un document archivé ne reçoit plus d'approbation.");
        }
        if (alreadySealed) {
            throw new SealedApprovalRefusedException("Cette version a déjà reçu une approbation scellée.");
        }
        if (!draft) {
            throw new SealedApprovalRefusedException("Seule une version en brouillon reçoit une approbation scellée.");
        }
        if (!hasFile) {
            throw new SealedApprovalRefusedException("Joignez le fichier de la version : on approuve sur pièce.");
        }
        approval.verify(tenantId, verifier);
        return new SealedApprovalRecord(UUID.randomUUID(), tenantId, documentId, versionId, versionNumber,
                approval, actorId, now);
    }

    public UUID tenantId() { return tenantId; }
    public UUID documentId() { return documentId; }
    public UUID versionId() { return versionId; }
    public int versionNumber() { return versionNumber; }
}

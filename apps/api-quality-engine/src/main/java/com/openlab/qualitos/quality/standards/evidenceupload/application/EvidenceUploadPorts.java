package com.openlab.qualitos.quality.standards.evidenceupload.application;

import com.openlab.qualitos.quality.standards.EvidenceType;

import java.time.Instant;
import java.util.UUID;

/**
 * Les ports sortants du dépôt d'une preuve, déclarés par celui qui s'en sert
 * (CLAUDE.md §18.3, règle 3) et réalisés dans {@code infrastructure/}.
 */
public final class EvidenceUploadPorts {

    private EvidenceUploadPorts() {
    }

    /** La personne qui dépose, lue du jeton validé — jamais d'un corps de requête. */
    public interface ActorProvider {
        UUID requireActorId();
    }

    /**
     * La GED : un document neuf, dont la première version porte le fichier. Ses règles
     * (code unique, type admis, signature binaire, taille, quota, empreinte) s'appliquent
     * comme à tout dépôt.
     */
    public interface GedDeposit {

        record Request(String code, String title, String fileName, String contentType, byte[] content,
                       UUID ownerId) {
        }

        record Deposited(UUID documentId, UUID versionId, String code) {
        }

        Deposited deposit(Request request);
    }

    /** Le Standards Hub : la preuve posée sur l'exigence, par son service existant. */
    public interface EvidenceLink {

        record Linked(UUID evidenceId, UUID requirementId, String requirementCode, Instant linkedAt) {
        }

        Linked linkDocument(UUID adoptionId, UUID requirementId, EvidenceType type, UUID documentId, String note,
                            UUID actorId);
    }
}

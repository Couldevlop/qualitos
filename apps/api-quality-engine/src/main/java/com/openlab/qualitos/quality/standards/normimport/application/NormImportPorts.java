package com.openlab.qualitos.quality.standards.normimport.application;

import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import com.openlab.qualitos.quality.standards.normimport.domain.RawWorkbook;

import java.time.Instant;
import java.util.UUID;

/** Les ports sortants de l'import d'une norme (ADR 0182). */
public final class NormImportPorts {

    private NormImportPorts() {
    }

    /** Le classeur Excel : le modèle à remplir, et la lecture du fichier rempli. */
    public interface Workbook {

        byte[] template();

        /** @throws UnreadableWorkbookException si ce n'est pas un classeur .xlsx lisible et borné */
        RawWorkbook read(byte[] content);
    }

    /**
     * Ce que la personne a attesté à l'import.
     *
     * @param aiTextAllowed le droit d'utiliser ce texte couvre son envoi à l'IA
     */
    public record Attestation(UUID actorId, Instant at, boolean aiTextAllowed) {
    }

    public record Registered(UUID standardId, UUID adoptionId) {
    }

    /** Le catalogue du client courant. */
    public interface NormRegistry {

        /** Vrai si une norme livrée ou un référentiel du client porte déjà ce code. */
        boolean codeInUse(String code);

        /** Ajoute la norme au catalogue du client et l'adopte aussitôt. */
        Registered register(ImportedNorm norm, Attestation attestation);
    }

    /** Le journal d'audit : qui a importé quoi, et ce qui a été attesté. Jamais le texte de la norme. */
    public interface ImportTrail {

        void recordImport(ImportedNorm norm, Attestation attestation, Registered registered);
    }

    /** La personne qui importe, lue du jeton validé. */
    public interface ActorProvider {

        UUID requireActorId();
    }
}

package com.openlab.qualitos.quality.standards.evidenceupload.application;

import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.evidenceupload.domain.EvidenceDeposit;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Charger une preuve depuis l'espace d'une norme : un fichier ou une image entre dans
 * la GED, puis il est lié comme preuve à l'exigence, sous le type choisi (document,
 * audit, formation…).
 *
 * <p>Il n'y a pas de second stockage : le fichier devient un document de la GED, par
 * ses services, et passe ses contrôles comme tout dépôt (ADR 0094). La preuve est
 * ensuite posée par le service du Standards Hub, qui vérifie que l'exigence appartient
 * à la norme adoptée et que l'adoption n'est pas retirée.
 *
 * <p>Les deux écritures forment un tout : la transaction se pose au contrôleur, et un
 * refus de l'une défait l'autre — pas de document orphelin dans la GED pour une preuve
 * refusée, pas de preuve sans document.
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3).
 */
public class EvidenceUploadService {

    /** Ce que la GED et le Standards Hub ont enregistré. */
    public record UploadedEvidence(UUID evidenceId, UUID requirementId, String requirementCode, UUID documentId,
                                   String documentCode, String documentTitle, String fileName, boolean image) {
    }

    /** Ce que la personne a déposé ; le client et l'acteur n'y figurent jamais. */
    public record UploadCommand(UUID adoptionId, UUID requirementId, EvidenceType type, String note,
                                String fileName, String contentType, byte[] content) {
    }

    private final EvidenceUploadPorts.GedDeposit ged;
    private final EvidenceUploadPorts.EvidenceLink link;
    private final EvidenceUploadPorts.ActorProvider actors;
    private final Clock clock;
    private final Supplier<UUID> salts;

    public EvidenceUploadService(EvidenceUploadPorts.GedDeposit ged, EvidenceUploadPorts.EvidenceLink link,
                                 EvidenceUploadPorts.ActorProvider actors, Clock clock, Supplier<UUID> salts) {
        this.ged = Objects.requireNonNull(ged);
        this.link = Objects.requireNonNull(link);
        this.actors = Objects.requireNonNull(actors);
        this.clock = Objects.requireNonNull(clock);
        this.salts = Objects.requireNonNull(salts);
    }

    public UploadedEvidence upload(UploadCommand c) {
        UUID actor = actors.requireActorId();
        EvidenceDeposit deposit = EvidenceDeposit.of(c.fileName(), c.contentType(), c.content(), clock.instant(),
                salts.get());
        EvidenceUploadPorts.GedDeposit.Deposited stored = ged.deposit(new EvidenceUploadPorts.GedDeposit.Request(
                deposit.code(), deposit.title(), deposit.fileName(), deposit.contentType(), deposit.content(), actor));
        String note = c.note() == null || c.note().isBlank() ? null : c.note().strip();
        EvidenceUploadPorts.EvidenceLink.Linked linked = link.linkDocument(c.adoptionId(), c.requirementId(),
                c.type(), stored.documentId(), note, actor);
        return new UploadedEvidence(linked.evidenceId(), linked.requirementId(), linked.requirementCode(),
                stored.documentId(), stored.code(), deposit.title(), deposit.fileName(), deposit.isImage());
    }
}

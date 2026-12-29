package com.openlab.qualitos.quality.standards.normimport.application;

import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.ActorProvider;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.Attestation;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.ImportTrail;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.NormRegistry;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.Registered;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts.Workbook;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import com.openlab.qualitos.quality.standards.normimport.domain.NormWorkbookParser;
import com.openlab.qualitos.quality.standards.normimport.domain.ParsedNorm;
import com.openlab.qualitos.quality.standards.ObligationLevel;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Un client importe sa norme depuis un classeur Excel (ADR 0182).
 *
 * <p>L'aperçu n'enregistre rien et ne garde rien : le fichier est renvoyé à l'import, et
 * relu en entier. Ce qui est enregistré est donc toujours ce que le serveur a contrôlé.
 *
 * <p>Aucune IA n'intervient : le découpage est celui du classeur.
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3).
 */
public class NormImportService {

    /** Au-delà, l'écran ne les montrerait pas toutes ; leur nombre, lui, est rendu. */
    static final int MAX_ISSUES = 200;

    /** @param issueCount le nombre total de défauts, {@code issues} n'en portant que les premiers */
    public record Preview(ImportedNorm norm, long clauses, long requirements, long mandatory,
                          List<ImportIssue> issues, int issueCount, boolean importable) {
    }

    public record Imported(UUID standardId, UUID adoptionId, String code) {
    }

    private final Workbook workbook;
    private final NormRegistry registry;
    private final ImportTrail trail;
    private final ActorProvider actors;
    private final Clock clock;

    public NormImportService(Workbook workbook, NormRegistry registry, ImportTrail trail, ActorProvider actors,
                             Clock clock) {
        this.workbook = Objects.requireNonNull(workbook);
        this.registry = Objects.requireNonNull(registry);
        this.trail = Objects.requireNonNull(trail);
        this.actors = Objects.requireNonNull(actors);
        this.clock = Objects.requireNonNull(clock);
    }

    public byte[] template() {
        return workbook.template();
    }

    public Preview preview(byte[] content) {
        ParsedNorm parsed = parse(content);
        ImportedNorm norm = parsed.norm();
        return new Preview(norm, norm.clauses().count(), norm.requirements().count(),
                norm.requirements().filter(r -> r.obligation() == ObligationLevel.MUST).count(),
                parsed.issues().stream().limit(MAX_ISSUES).toList(), parsed.issues().size(), parsed.importable());
    }

    public Imported importNorm(byte[] content, boolean rightsConfirmed, boolean aiTextAllowed) {
        if (!rightsConfirmed) {
            throw new RightsNotConfirmedException();
        }
        ParsedNorm parsed = parse(content);
        if (!parsed.importable()) {
            throw new InvalidNormException(parsed.issues().stream().limit(MAX_ISSUES).toList());
        }
        Attestation attestation = new Attestation(actors.requireActorId(), clock.instant(), aiTextAllowed);
        Registered registered = registry.register(parsed.norm(), attestation);
        trail.recordImport(parsed.norm(), attestation, registered);
        return new Imported(registered.standardId(), registered.adoptionId(), parsed.norm().code());
    }

    private ParsedNorm parse(byte[] content) {
        ParsedNorm parsed = NormWorkbookParser.parse(workbook.read(content));
        String code = parsed.norm().code();
        return !code.isEmpty() && registry.codeInUse(code) ? parsed.with(ImportIssue.codeAlreadyUsed(code)) : parsed;
    }
}

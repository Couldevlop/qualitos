package com.openlab.qualitos.quality.procedure.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Des procédures d'essai, construites comme le ferait le service. */
public final class ProcedureSamples {

    public static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    public static final UUID CREATOR = UUID.fromString("22222222-2222-2222-2222-222222222222");
    public static final UUID PILOT = UUID.fromString("33333333-3333-3333-3333-333333333333");
    public static final UUID OTHER = UUID.fromString("44444444-4444-4444-4444-444444444444");
    public static final Instant NOW = Instant.parse("2026-12-18T09:00:00Z");
    public static final LocalDate TODAY = LocalDate.parse("2026-12-18");

    private ProcedureSamples() {
    }

    public static ProcedureCriteria criteria() {
        return ProcedureCriteria.fromCodes("ACME", CREATOR, "Claire Martin", "claire@acme.test", "RESP_QUALITE",
                "QUA", "QUA-1", "SUPPORT", "STANDARD", "AUTOMOBILE", List.of("ISO_9001", "IATF_16949"),
                "Deux sites", null);
    }

    public static List<ProcedureStep> steps() {
        return List.of(
                new ProcedureStep("Détecter l'écart", "Opérateur", StepKind.ACTION, 0, "On détecte.", "Pièce",
                        "Fiche", "Fiche NC"),
                new ProcedureStep("Le produit est-il conforme ?", "Contrôleur", StepKind.DECISION, 1, "On décide.",
                        "Fiche", "Décision", "Rapport"),
                new ProcedureStep("Clore", "Responsable qualité", StepKind.ACTION, 0, "On clôt.", "Décision",
                        "Dossier", "Dossier"));
    }

    public static List<ProcedureSection> sections() {
        List<ProcedureSection> s = new ArrayList<>();
        s.add(ProcedureSection.text("objet", "Objet", List.of("Décrire la maîtrise des écarts.")));
        s.add(ProcedureSection.list("references", "Références", List.of("ISO 9001")));
        s.add(ProcedureSection.table("risques", "Risques et opportunités",
                List.of("Risque", "Gravité (1-5)", "Probabilité (1-5)", "Maîtrise"),
                List.of(List.of("Écart non détecté", "5", "2", "Contrôle"))));
        s.add(ProcedureSection.table("indicateurs", "Indicateurs de performance",
                List.of("Indicateur", "Formule", "Cible indicative", "Fréquence"),
                List.of(List.of("Taux NC", "NC / total", "< 2 %", "Mensuelle"))));
        s.add(ProcedureSection.computed("org", "Organigramme fonctionnel du processus", SectionType.ORG));
        s.add(ProcedureSection.turtle("tortue", "Diagramme tortue du processus",
                new Turtle(List.of("Écart"), List.of("Écart traité"), List.of("Équipe"), List.of("Procédure"),
                        List.of("Métier"))));
        s.add(ProcedureSection.steps("etapes", "Description du processus", "Écart détecté", steps()));
        s.add(ProcedureSection.computed("hist", "Historique des révisions", SectionType.HIST));
        s.add(ProcedureSection.computed("sig", "Approbation", SectionType.SIG));
        return s;
    }

    public static Procedure draft() {
        return draft(GenerationMode.AI);
    }

    public static Procedure draft(GenerationMode mode) {
        return Procedure.draft(UUID.fromString("55555555-5555-5555-5555-555555555555"), TENANT, "PR-QUA-001",
                "Maîtrise des non-conformités", mode, criteria(), sections(), List.of("À confirmer"),
                List.of(new AiSource(SourceKind.WEB, "Guide", "https://exemple.org", "Extrait")), CREATOR,
                "Claire Martin", NOW, TODAY);
    }

    /** Un brouillon validé, le pilote désigné, signatures demandées. */
    public static Procedure inSignature(boolean withRequiredOther) {
        Procedure p = draft();
        p.validate("Claire Martin", NOW);
        List<Procedure.SignatoryDraft> lines = new ArrayList<>();
        lines.add(new Procedure.SignatoryDraft(null, PILOT, "Paul Pilote", "paul@acme.test", null, true));
        if (withRequiredOther) {
            lines.add(new Procedure.SignatoryDraft(null, OTHER, "Odile Autre", "odile@acme.test",
                    ProcedureCatalog.signatoryFunction("AUDITEUR_INTERNE").orElseThrow(), true));
        }
        p.replaceSignatories(lines, NOW);
        p.requestSignatures("Claire Martin", NOW);
        return p;
    }
}

package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Draft;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Section;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.Step;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiPort.TurtleContent;
import com.openlab.qualitos.quality.procedure.domain.AiDraftReview;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLabel;
import com.openlab.qualitos.quality.procedure.domain.ProcedureLanguage;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSection;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStep;
import com.openlab.qualitos.quality.procedure.domain.SectionType;
import com.openlab.qualitos.quality.procedure.domain.StepKind;
import com.openlab.qualitos.quality.procedure.domain.Turtle;

import java.util.ArrayList;
import java.util.List;

/**
 * Le contenu rédigé, mis en sections dans l'ordre et sous les titres de la maquette
 * ({@code fromAI}), et la normalisation d'une section rendue par l'IA ({@code norm}).
 */
public final class ProcedureDraftMapper {

    private ProcedureDraftMapper() {
    }

    public static List<ProcedureSection> sections(Draft d, ProcedureLanguage l) {
        List<ProcedureSection> s = new ArrayList<>();
        s.add(ProcedureSection.text("objet", ProcedureLabel.OBJET.in(l), nn(d.objet())));
        s.add(ProcedureSection.text("domaine", ProcedureLabel.DOMAINE.in(l), nn(d.domaine())));
        s.add(ProcedureSection.list(AiDraftReview.REFERENCES_ID, ProcedureLabel.REFERENCES.in(l),
                nn(d.references())));
        s.add(ProcedureSection.table("definitions", ProcedureLabel.DEFINITIONS.in(l),
                ProcedureLabel.all(l, ProcedureLabel.TERME, ProcedureLabel.DEFINITION), nn(d.definitions())));
        s.add(ProcedureSection.table("responsabilites", ProcedureLabel.RESPONSABILITES.in(l),
                ProcedureLabel.all(l, ProcedureLabel.FONCTION, ProcedureLabel.RESPONSABILITES_COL),
                nn(d.responsabilites())));
        s.add(ProcedureSection.computed("org", ProcedureLabel.ORGANIGRAMME.in(l), SectionType.ORG));
        s.add(ProcedureSection.turtle("tortue", ProcedureLabel.TORTUE.in(l), turtle(d.tortue())));
        s.add(ProcedureSection.steps("etapes", ProcedureLabel.ETAPES.in(l), d.declencheur(),
                steps(d.etapes())));
        s.add(ProcedureSection.table("risques", ProcedureLabel.RISQUES.in(l),
                ProcedureLabel.all(l, ProcedureLabel.RISQUE, ProcedureLabel.GRAVITE, ProcedureLabel.PROBABILITE,
                        ProcedureLabel.MAITRISE), nn(d.risques())));
        s.add(ProcedureSection.table(AiDraftReview.INDICATORS_ID, ProcedureLabel.INDICATEURS.in(l),
                ProcedureLabel.all(l, ProcedureLabel.INDICATEUR, ProcedureLabel.FORMULE, ProcedureLabel.CIBLE,
                        ProcedureLabel.FREQUENCE), nn(d.indicateurs())));
        s.add(ProcedureSection.table("enregistrements", ProcedureLabel.ENREGISTREMENTS.in(l),
                ProcedureLabel.all(l, ProcedureLabel.ENREGISTREMENT, ProcedureLabel.RESPONSABLE,
                        ProcedureLabel.CLASSEMENT, ProcedureLabel.CONSERVATION),
                nn(d.enregistrements())));
        s.add(ProcedureSection.list("documents", ProcedureLabel.DOCUMENTS.in(l), nn(d.documents())));
        s.add(ProcedureSection.computed("hist", ProcedureLabel.HISTORIQUE.in(l), SectionType.HIST));
        s.add(ProcedureSection.computed("sig", ProcedureLabel.APPROBATION.in(l), SectionType.SIG));
        return s;
    }

    /**
     * Une section rendue par l'IA. Sa nature est imposée quand on réécrit une section
     * existante ; sinon elle se déduit comme dans la maquette : le type annoncé s'il est
     * connu, à défaut des étapes, des lignes, des paragraphes, ou une liste.
     */
    public static ProcedureSection section(String id, Section o, SectionType forced) {
        SectionType t = forced != null ? forced : infer(o);
        return switch (t) {
            case TEXT -> ProcedureSection.text(id, o.titre(), nn(o.paras()));
            case LIST -> ProcedureSection.list(id, o.titre(), nn(o.items()));
            case TABLE -> ProcedureSection.table(id, o.titre(), nn(o.cols()), nn(o.rows()));
            case STEPS -> ProcedureSection.steps(id, o.titre(), o.declencheur(), steps(o.steps()));
            case TURTLE -> ProcedureSection.turtle(id, o.titre(), turtle(o.turtle()));
            default -> throw new ProcedureAiOutputException("Réponse non exploitable.");
        };
    }

    private static SectionType infer(Section o) {
        if (o.type() != null) {
            switch (o.type()) {
                case "text": return SectionType.TEXT;
                case "list": return SectionType.LIST;
                case "table": return SectionType.TABLE;
                case "steps": return SectionType.STEPS;
                case "turtle": return SectionType.TURTLE;
                default: break;
            }
        }
        if (o.steps() != null && !o.steps().isEmpty()) {
            return SectionType.STEPS;
        }
        if (o.rows() != null && !o.rows().isEmpty()) {
            return SectionType.TABLE;
        }
        if (o.paras() != null && !o.paras().isEmpty()) {
            return SectionType.TEXT;
        }
        return SectionType.LIST;
    }

    private static List<ProcedureStep> steps(List<Step> steps) {
        List<ProcedureStep> out = new ArrayList<>();
        for (Step x : nn(steps)) {
            out.add(new ProcedureStep(x.activite(), x.responsable(), StepKind.fromJson(x.type()), x.non(),
                    x.description(), x.entree(), x.sortie(), x.enregistrement()));
        }
        return out;
    }

    private static Turtle turtle(TurtleContent t) {
        if (t == null) {
            return Turtle.empty();
        }
        return new Turtle(nn(t.entrees()), nn(t.sorties()), nn(t.ressources()), nn(t.methodes()),
                nn(t.competences()));
    }

    private static <T> List<T> nn(List<T> l) {
        return l == null ? List.of() : l;
    }
}

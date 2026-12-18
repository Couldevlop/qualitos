package com.openlab.qualitos.quality.procedure.domain;

/**
 * Une étape du processus, telle que la maquette la décrit : activité, responsable
 * (une fonction, écrite toujours à l'identique), nature, retour « non » d'une
 * décision, description, entrée, sortie, enregistrement.
 *
 * @param non pour une décision, le numéro (à partir de 1) de l'étape où l'on revient
 *            en cas de réponse négative ; 0 pour une action
 */
public record ProcedureStep(String activite, String responsable, StepKind type, int non,
                            String description, String entree, String sortie, String enregistrement) {

    public ProcedureStep {
        activite = ProcedureText.clean(activite, ProcedureText.CELL, "activité");
        responsable = ProcedureText.clean(responsable, ProcedureText.CELL, "responsable");
        type = type == null ? StepKind.ACTION : type;
        non = type == StepKind.DECISION ? Math.max(0, non) : 0;
        description = ProcedureText.clean(description, ProcedureText.PARAGRAPH, "description");
        entree = ProcedureText.clean(entree, ProcedureText.CELL, "entrée");
        sortie = ProcedureText.clean(sortie, ProcedureText.CELL, "sortie");
        enregistrement = ProcedureText.clean(enregistrement, ProcedureText.CELL, "enregistrement");
    }

    public boolean decision() {
        return type == StepKind.DECISION;
    }
}

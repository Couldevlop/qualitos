package com.openlab.qualitos.quality.procedure.domain;

/**
 * Les états d'une procédure rédigée par l'assistant, dans l'ordre de la maquette :
 * brouillon, modification demandée, validé (prêt pour signature), en signature,
 * approuvé.
 */
public enum ProcedureStatus {
    BROUILLON("Brouillon"),
    MODIF("Modification demandée"),
    VALIDE("Validé · prêt pour signature"),
    SIGNATURE("En signature"),
    APPROUVE("Approuvé");

    private final String label;

    ProcedureStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /**
     * Une modification du contenu défait la validation et les signatures : ce qui a
     * été relu ou signé n'est plus ce qui est écrit.
     */
    boolean invalidatedByChange() {
        return this == VALIDE || this == SIGNATURE || this == APPROUVE;
    }
}

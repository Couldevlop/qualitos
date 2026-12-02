package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

/**
 * Ce par quoi l'atelier identifie la production d'ou sort la piece en defaut :
 * un numero de LOT, ou un ORDRE DE FABRICATION.
 *
 * <p><b>Pourquoi l'un OU l'autre, et jamais les deux a la fois :</b> la maquette
 * les offre au choix derriere un meme bouton (« + Add a lot or work order »),
 * parce qu'un atelier identifie sa production par l'un ou par l'autre selon son
 * outil de gestion. Exiger les deux inventerait une donnee que le declarant n'a
 * pas ; en accepter deux a la fois laisserait deux reponses a la meme question.
 *
 * <p>La reference est <b>optionnelle</b> : c'est la DATE de fabrication qui
 * porte la mesure, pas elle. Elle sert a l'enquete -- retrouver le reglage, le
 * poste, la matiere -- et une enquete se mene avec ce qu'on a.
 */
public record ProductionReference(Kind kind, String value) {

    public enum Kind {
        /** Un numero de lot ; il rejoint le champ que la fiche porte deja. */
        BATCH,
        /** Un ordre de fabrication. */
        WORK_ORDER
    }

    public ProductionReference {
        if (kind == null) {
            throw new IllegalArgumentException("Nature de la reference de production requise");
        }
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Une reference de production vide n'est pas une reference : "
                            + "ne pas en donner est la facon de ne pas en donner");
        }
        value = value.trim();
    }

    public static ProductionReference batch(String number) {
        return new ProductionReference(Kind.BATCH, number);
    }

    public static ProductionReference workOrder(String number) {
        return new ProductionReference(Kind.WORK_ORDER, number);
    }

    /** Le numero de lot, ou {@code null} si la reference est un OF. */
    public String batchNumber() {
        return kind == Kind.BATCH ? value : null;
    }

    /** L'ordre de fabrication, ou {@code null} si la reference est un lot. */
    public String workOrder() {
        return kind == Kind.WORK_ORDER ? value : null;
    }
}

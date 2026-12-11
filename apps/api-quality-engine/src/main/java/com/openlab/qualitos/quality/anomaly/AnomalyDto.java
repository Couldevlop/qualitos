package com.openlab.qualitos.quality.anomaly;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * DTO de détection d'anomalies non-supervisée multivariée (CLAUDE.md §3.4, §12.1).
 * La matrice (échantillons × features) est envoyée à la passerelle IA ({@code ai-service})
 * qui exécute soit un <b>Isolation Forest</b>, soit une <b>reconstruction par ACP</b>
 * (auto-encodeur linéaire) en NumPy pur, et renvoie un score d'anomalie par échantillon.
 *
 * <p>Le tenant n'est JAMAIS lu ici : il provient du JWT (règle 18.2 #2). La taille de la
 * matrice est bornée (anti-DoS, OWASP LLM04 — cohérent avec les garde-fous du chemin IA).
 */
public final class AnomalyDto {

    private AnomalyDto() {}

    /**
     * Requête de détection. {@code samples} borné (1..50000, aligné sur le schéma
     * ai-service). {@code method} : {@code isolation_forest} (défaut) ou
     * {@code reconstruction}. {@code contamination} ∈ (0, 0.5] (fraction d'anomalies
     * attendue) ; {@code threshold} optionnel (seuil explicite sur le score, sinon
     * quantile de contamination). Optionnels nuls non transmis à la passerelle.
     */
    public record DetectRequest(
            @NotEmpty @Size(max = 50000) List<List<Double>> samples,
            String method,
            @DecimalMin(value = "0.0", inclusive = false) @DecimalMax("0.5") Double contamination,
            Double threshold,
            /**
             * Ce que décrit la matrice — une ligne de production, un équipement,
             * un lot. Obligatoire pour ouvrir une CAPA : une action corrective
             * qui ne dit pas SUR QUOI elle porte n'est pas exploitable, et sert
             * aussi de clé anti-doublon. Borné et assaini avant tout usage.
             */
            @Size(max = 120) String subject,
            /** Ouvre une CAPA si des anomalies ressortent (ADR 0022). */
            Boolean openCapa
    ) {
        /**
         * Une CAPA ne s'ouvre que sur les points qui dépassent un seuil EXPLICITE,
         * jamais sur le seul quantile de contamination : ce quantile marque
         * toujours une part des points comme anormaux, même sur des données saines.
         */
        @AssertTrue(message = "An explicit threshold is required to open a CAPA")
        public boolean isThresholdSetWhenCapaRequested() {
            return !Boolean.TRUE.equals(openCapa) || threshold != null;
        }
    }

    /** Score d'anomalie d'un échantillon (index 0-based dans la matrice d'entrée). */
    public record Point(
            int index,
            double score,
            boolean isAnomaly,
            Integer topFeature
    ) {}

    /**
     * Résultat : scores par point + verdict global + seuil effectif appliqué.
     *
     * <p>{@code capaId} porte la CAPA ouverte sur cette détection, ou reste nul :
     * ouverture non demandée, aucune anomalie, sujet absent, ou dossier déjà
     * ouvert sur le même sujet. L'écran peut ainsi renvoyer vers l'action
     * corrective au lieu de laisser le constat sans suite.
     *
     * <p>{@code existingCapaId} porte le dossier ouvert ou en cours qui couvre
     * déjà le même sujet, quand c'est lui qui a empêché d'en ouvrir un second.
     */
    public record DetectResponse(
            int n,
            int nFeatures,
            String method,
            double contamination,
            double threshold,
            int anomalyCount,
            boolean hasAnomalies,
            List<Point> points,
            java.util.UUID capaId,
            java.util.UUID existingCapaId
    ) {}

    /**
     * Requête d'explication (§12.3) : matrice + index de l'échantillon dont on veut
     * l'attribution du score d'anomalie par feature (Kernel SHAP côté ai-service).
     */
    public record ExplainRequest(
            @NotEmpty @Size(max = 50000) List<List<Double>> samples,
            @NotNull @Min(0) Integer index
    ) {}

    /** Contribution Shapley signée d'une feature (positive = pousse vers l'anormalité). */
    public record Contribution(
            int feature,
            double value,
            double contribution
    ) {}

    /** Explication : score, valeur de base (E[score] fond), contributions par feature. */
    public record ExplainResponse(
            int index,
            String method,
            double score,
            double baseValue,
            List<Contribution> contributions
    ) {}
}

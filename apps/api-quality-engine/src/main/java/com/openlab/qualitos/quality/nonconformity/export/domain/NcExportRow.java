package com.openlab.qualitos.quality.nonconformity.export.domain;

import java.time.Instant;

/**
 * Un écart, mis en mots pour l'extraction.
 *
 * <p>DÉJÀ RÉSOLU : le produit porte son libellé, la nature le sien, le
 * signalant son nom. Aucun identifiant technique n'arrive jusqu'ici — un
 * classeur remis à un client ou à un auditeur ne montre pas d'UUID, et le
 * domaine n'a aucun moyen d'en traduire un. C'est l'adaptateur qui résout, une
 * fois, avant de construire ces lignes.
 *
 * <p>LES ÉNUMÉRATIONS ARRIVENT EN CODE BRUT — {@code OPEN}, {@code MAJOR},
 * {@code EXTERNAL} — et non traduites : c'est le demandeur qui fournit les mots
 * ({@link NcExportLabels}), parce que lui seul sait dans quelle langue il lit.
 * Ce qui est déjà du texte, en revanche, est déjà résolu : le produit porte son
 * libellé, la nature celui du catalogue du client, le signalant son nom.
 *
 * <p>Pur Java : ni entité, ni annotation de cadre. C'est ce qui permet de
 * tester la sélection de colonnes et le rendu sans base ni contexte Spring.
 */
public record NcExportRow(
        String reference,
        String title,
        String customerName,
        String category,
        String subcategory,
        String severity,
        String status,
        String origin,
        String product,
        String batchNumber,
        String reporterName,
        Instant detectedAt,
        Instant createdAt,
        String description,
        String rootCause,
        Instant resolvedAt,
        Instant closedAt) {
}

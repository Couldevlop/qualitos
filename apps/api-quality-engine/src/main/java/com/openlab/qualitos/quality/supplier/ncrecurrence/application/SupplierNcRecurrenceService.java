package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SimilarSupplierNc;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierNcRecurrenceDeclaration;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierRecurrenceLookup;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierSimilarNcRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Cas d'usage — proposer les écarts fournisseur antérieurs de même classement,
 * puis enregistrer ceux que le lecteur a reconnus.
 *
 * <p>Classe simple, sans annotation de cadre (§18.3 #5).
 */
public class SupplierNcRecurrenceService {

    /**
     * Combien d'écarts antérieurs sont proposés au plus.
     *
     * <p>La liste est faite pour être RELUE avant d'enregistrer l'écart. Vingt
     * lignes ne se relisent pas : elles se font défiler, et le geste perd son
     * sens. La borne protège aussi la base — ce point est appelé à chaque
     * changement de classement dans le formulaire.
     */
    public static final int MAX_PROPOSED = 10;

    private final SupplierSimilarNcRepository similar;
    private final SupplierNcRecurrenceLinkPort links;
    private final SupplierRecurrenceTenantProvider tenants;
    private final SupplierRecurrenceActorProvider actors;
    private final Clock clock;

    public SupplierNcRecurrenceService(SupplierSimilarNcRepository similar,
                                       SupplierNcRecurrenceLinkPort links,
                                       SupplierRecurrenceTenantProvider tenants,
                                       SupplierRecurrenceActorProvider actors,
                                       Clock clock) {
        this.similar = similar;
        this.links = links;
        this.tenants = tenants;
        this.actors = actors;
        this.clock = clock;
    }

    /**
     * Les écarts antérieurs des QUATRE mêmes champs : fournisseur, catégorie,
     * nature, référence de pièce.
     *
     * <p>Un classement incomplet ne ramène RIEN, et ce n'est pas une erreur :
     * l'écran interroge à chaque choix.
     */
    public List<SupplierNcRecurrenceDto.SimilarRow> findSimilar(UUID supplierId, String category,
                                                                String natureCode,
                                                                String partNumber, UUID excluded) {
        SupplierRecurrenceLookup lookup =
                SupplierRecurrenceLookup.ofNullable(supplierId, category, natureCode, partNumber);
        if (lookup == null) {
            return List.of();
        }
        return similar.findSimilar(tenants.requireTenantId(), lookup, excluded, MAX_PROPOSED)
                .stream()
                .map(SupplierNcRecurrenceService::toRow)
                .toList();
    }

    /**
     * Enregistre la récidive déclarée pour un écart qui vient d'être créé.
     *
     * <p>Les identifiants reçus sont CONFRONTÉS à la base, et pour CE
     * fournisseur : ils viennent d'une requête, et un lien vers l'écart d'un
     * autre fournisseur lui ferait porter une récidive qui n'est pas la sienne.
     * Un identifiant inconnu est refusé plutôt qu'ignoré — l'ignorer laisserait
     * croire que la récidive a été enregistrée.
     */
    public void declare(UUID supplierId, UUID ncId,
                        SupplierNcRecurrenceDeclaration declaration) {
        if (ncId == null) {
            throw new IllegalArgumentException("L'ecart qui recommence porte un identifiant");
        }
        if (!declaration.declaresRecurrence()) {
            return;
        }
        if (supplierId == null) {
            throw new IllegalArgumentException("Le fournisseur de l'ecart est exige");
        }
        UUID tenantId = tenants.requireTenantId();
        List<UUID> previous = declaration.previousNcIds();
        if (previous.contains(ncId)) {
            throw new SupplierNcRecurrenceValidationException(
                    "Un ecart ne peut pas etre la reprise de lui-meme");
        }
        List<UUID> connus = links.existing(tenantId, supplierId, previous);
        if (connus.size() != previous.size()) {
            throw new SupplierNcRecurrenceValidationException(
                    "Un ecart anterieur reconnu est introuvable pour ce fournisseur");
        }
        links.link(tenantId, ncId, previous, Instant.now(clock),
                actors.currentUserId(), actors.currentUserName());
    }

    /** De quels écarts antérieurs cet écart a été déclaré la reprise. */
    public List<UUID> previousOf(UUID ncId) {
        return links.previousOf(tenants.requireTenantId(), ncId);
    }

    /** Les écarts qui ont été déclarés des reprises de celui-ci. */
    public List<UUID> recurrencesOf(UUID ncId) {
        return links.recurrencesOf(tenants.requireTenantId(), ncId);
    }

    private static SupplierNcRecurrenceDto.SimilarRow toRow(SimilarSupplierNc nc) {
        return new SupplierNcRecurrenceDto.SimilarRow(nc.id(), nc.reference(), nc.description(),
                nc.severity(), nc.status(), nc.detectedOn());
    }
}

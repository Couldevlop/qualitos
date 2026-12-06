package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.NcRecurrenceDeclaration;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLookup;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNc;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNcRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Cas d'usage — proposer les écarts antérieurs de même classement, puis
 * enregistrer ceux que le lecteur a reconnus.
 *
 * <p>Classe simple, sans annotation de cadre (§18.3 #5) : les règles se testent
 * en JUnit nu, avec des ports simulés.
 */
public class NcRecurrenceService {

    /**
     * Combien d'écarts antérieurs sont proposés au plus.
     *
     * <p>La liste est faite pour être RELUE avant de créer l'écart. Vingt lignes
     * ne se relisent pas : elles se font défiler, et le geste perd son sens. La
     * borne protège aussi la base — ce point est appelé à chaque changement de
     * classement dans le formulaire.
     */
    public static final int MAX_PROPOSED = 10;

    private final SimilarNcRepository similar;
    private final NcRecurrenceLinkPort links;
    private final NcSummaryPort summaries;
    private final RecurrenceTenantProvider tenants;
    private final RecurrenceActorProvider actors;
    private final RecurrenceScopeProvider scopes;
    private final Clock clock;

    public NcRecurrenceService(SimilarNcRepository similar, NcRecurrenceLinkPort links,
                               NcSummaryPort summaries, RecurrenceTenantProvider tenants,
                               RecurrenceActorProvider actors,
                               RecurrenceScopeProvider scopes, Clock clock) {
        this.similar = similar;
        this.links = links;
        this.summaries = summaries;
        this.tenants = tenants;
        this.actors = actors;
        this.scopes = scopes;
        this.clock = clock;
    }

    /**
     * Les écarts antérieurs de même catégorie, même nature et même produit.
     *
     * <p>Un classement incomplet ne ramène RIEN, et ce n'est pas une erreur :
     * l'écran interroge à chaque choix, et la question n'a de réponse qu'une
     * fois les trois critères posés.
     */
    public List<NcRecurrenceDto.SimilarRow> findSimilar(String category, String natureCode,
                                                        UUID productId, UUID excluded) {
        RecurrenceLookup lookup = RecurrenceLookup.ofNullable(category, natureCode, productId);
        if (lookup == null) {
            return List.of();
        }
        return similar.findSimilar(tenants.requireTenantId(), lookup, excluded,
                                   scopes.current(), MAX_PROPOSED)
                .stream()
                .map(NcRecurrenceService::toRow)
                .toList();
    }

    /** Ce que la fenêtre de relecture montre d'un écart antérieur. */
    public NcRecurrenceDto.Summary summary(UUID ncId) {
        return summaries.summary(tenants.requireTenantId(), ncId, scopes.current())
                .orElseThrow(() -> new NcRecurrenceNotFoundException(ncId));
    }

    /**
     * Enregistre la récidive déclarée pour un écart qui vient d'être créé.
     *
     * <p>Les identifiants reçus sont CONFRONTÉS à la base du client avant d'être
     * posés : ils viennent d'une requête, et un lien vers l'écart d'un autre
     * client fausserait sa mesure d'efficacité sans qu'aucun écran ne le montre.
     * Un identifiant inconnu est refusé plutôt qu'ignoré — l'ignorer laisserait
     * croire que la récidive a été enregistrée.
     *
     * <p>« Introuvable » couvre aussi l'écart que le lecteur n'a PAS LE DROIT de
     * voir (ADR 0081), et le message ne distingue pas les deux cas : dire « cet
     * écart existe mais pas pour vous » révélerait ce que la restriction cache.
     */
    public void declare(UUID ncId, NcRecurrenceDeclaration declaration) {
        if (ncId == null) {
            throw new IllegalArgumentException("L'ecart qui recommence porte un identifiant");
        }
        if (!declaration.declaresRecurrence()) {
            return;
        }
        UUID tenantId = tenants.requireTenantId();
        List<UUID> previous = declaration.previousNcIds();
        if (previous.contains(ncId)) {
            throw new NcRecurrenceValidationException("Un ecart ne peut pas etre la reprise de lui-meme");
        }
        List<UUID> connus = links.existing(tenantId, previous, scopes.current());
        if (connus.size() != previous.size()) {
            throw new NcRecurrenceValidationException(
                    "Un ecart anterieur reconnu est introuvable pour ce client");
        }
        links.link(tenantId, ncId, previous, Instant.now(clock),
                actors.currentUserId(), actors.currentUserName());
    }

    /** De quels écarts antérieurs cet écart a été déclaré la reprise. */
    public List<UUID> previousOf(UUID ncId) {
        return links.previousOf(tenants.requireTenantId(), ncId);
    }

    private static NcRecurrenceDto.SimilarRow toRow(SimilarNc nc) {
        return new NcRecurrenceDto.SimilarRow(nc.id(), nc.reference(), nc.title(),
                nc.severity(), nc.detectedAt());
    }
}

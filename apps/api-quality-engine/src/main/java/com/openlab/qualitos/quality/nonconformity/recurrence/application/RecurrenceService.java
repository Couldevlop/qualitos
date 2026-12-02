package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceDeclaration;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLink;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLinkRepository;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarityCriteria;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Orchestre la declaration de recidive : proposer les ecarts passes a la
 * relecture, puis enregistrer ce que le declarant a coche.
 *
 * <p>Classe simple, sans annotation de cadre (CLAUDE.md §18.3) : elle se branche
 * dans {@code infrastructure}, et {@code @Transactional} se pose au controleur.
 * L'horloge entre par le constructeur, ce qui rend la datation des liens
 * verifiable sans attendre une seconde.
 */
public class RecurrenceService {

    /**
     * Plafond de lecture de la liste proposee.
     *
     * <p>Au-dela, la liste cesse d'etre relisible -- et la specification demande
     * justement qu'elle SOIT relue. Un declarant qui verrait cinquante ecarts
     * cocherait au hasard : le plafond protege donc l'intention autant que le
     * chemin chaud.
     */
    public static final int MAX_SIMILAR = 50;

    private final SimilarNcPort similarNcs;
    private final RecurrenceLinkRepository links;
    private final NcManufacturingPort manufacturing;
    private final TenantProvider tenants;
    private final ActorProvider actors;
    private final Clock clock;

    public RecurrenceService(SimilarNcPort similarNcs, RecurrenceLinkRepository links,
                             NcManufacturingPort manufacturing, TenantProvider tenants,
                             ActorProvider actors, Clock clock) {
        this.similarNcs = Objects.requireNonNull(similarNcs, "similarNcs");
        this.links = Objects.requireNonNull(links, "links");
        this.manufacturing = Objects.requireNonNull(manufacturing, "manufacturing");
        this.tenants = Objects.requireNonNull(tenants, "tenants");
        this.actors = Objects.requireNonNull(actors, "actors");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Les ecarts passes qui partagent les trois criteres, a soumettre a
     * relecture. Vide tant que l'un des trois manque : un formulaire en cours de
     * saisie n'est pas une erreur.
     */
    public List<SimilarNcPort.SimilarNc> findSimilar(String category, String subcategoryCode,
                                                     UUID productId, UUID excludeNcId) {
        return SimilarityCriteria.from(category, subcategoryCode, productId)
                .map(criteria -> similarNcs.findSimilar(
                        tenants.requireTenantId(), criteria, excludeNcId, MAX_SIMILAR))
                .orElseGet(List::of);
    }

    /**
     * Enregistre la declaration : la date de fabrication et le lot ou l'OF sur
     * la fiche, puis un lien par ecart coche.
     *
     * <p>L'ordre compte. La date s'ecrit AVANT les liens, parce que c'est elle
     * qui les rend exploitables : si la seconde ecriture echouait, on aurait une
     * fiche datee sans lien -- lisible, et rattrapable en cochant a nouveau --
     * plutot que des liens sans date, que rien ne permettrait de situer.
     *
     * <p>Rien n'est ecrit quand la declaration est vide, ce qui est le cas
     * ordinaire : la plupart des ecarts ne repetent rien.
     */
    public void declare(UUID ncId, RecurrenceDeclaration declaration) {
        Objects.requireNonNull(ncId, "ncId");
        Objects.requireNonNull(declaration, "declaration");

        UUID tenantId = tenants.requireTenantId();
        Instant now = clock.instant();
        UUID actor = actors.requireAccountId();

        // LES LIENS SE CONSTRUISENT D'ABORD, avant toute ecriture : c'est la
        // construction qui refuse qu'un ecart soit sa propre recidive. Le faire
        // apres aurait laisse la date s'ecrire pour une declaration qu'on
        // s'apprete a rejeter.
        List<RecurrenceLink> aPoser = new ArrayList<>();
        for (UUID previous : declaration.previousNcIds()) {
            aPoser.add(RecurrenceLink.declare(ncId, previous, actor, now));
        }

        if (declaration.manufacturedOn() != null || declaration.productionReference() != null) {
            manufacturing.applyManufacturing(tenantId, ncId,
                    declaration.manufacturedOn(), declaration.productionReference());
        }
        if (!aPoser.isEmpty()) {
            links.saveNew(tenantId, aPoser);
        }
    }

    /** Les ecarts que celui-ci repete, pour sa fiche. */
    public List<RecurrenceLink> declaredBy(UUID ncId) {
        return links.findDeclaredBy(tenants.requireTenantId(), ncId);
    }

    /** Les ecarts qui repetent celui-ci -- la lecture de l'onglet de mesure. */
    public List<RecurrenceLink> recurrencesOf(UUID previousNcId) {
        return links.findRecurrencesOf(tenants.requireTenantId(), previousNcId);
    }
}

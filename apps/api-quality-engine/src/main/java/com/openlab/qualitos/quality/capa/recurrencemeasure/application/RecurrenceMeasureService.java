package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import com.openlab.qualitos.quality.capa.recurrencemeasure.domain.RecurrenceEvidence;
import com.openlab.qualitos.quality.capa.recurrencemeasure.domain.RecurrenceTiming;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * LA MESURE PAR RÉCIDIVE : ce que les récidives déclarées disent des CAPA qu'on
 * a déclarées efficaces.
 *
 * <p>Classe simple, sans annotation de cadre (§18.3). Les ports entrent par le
 * constructeur ; le client et l'horloge aussi.
 */
public class RecurrenceMeasureService {

    private final VerifiedCapaPort capas;
    private final CapaRecurrenceLinkPort links;
    private final EffectivenessAnswerPort answers;
    private final RecurrenceTenantProvider tenants;
    private final MeasureScopeProvider scopes;

    public RecurrenceMeasureService(VerifiedCapaPort capas, CapaRecurrenceLinkPort links,
                                    EffectivenessAnswerPort answers,
                                    RecurrenceTenantProvider tenants,
                                    MeasureScopeProvider scopes) {
        this.capas = capas;
        this.links = links;
        this.answers = answers;
        this.tenants = tenants;
        this.scopes = scopes;
    }

    public RecurrenceMeasureDto.Summary measure() {
        UUID tenantId = tenants.currentTenantId();
        ReaderScope scope = scopes.current();
        List<VerifiedCapaPort.VerifiedCapa> dossiers =
                capas.findAnsweredEffective(tenantId, scope);
        Map<UUID, List<CapaRecurrenceLinkPort.RecurrentNc>> parEcart = recidivesParEcart(
                tenantId, dossiers, scope);

        List<RecurrenceMeasureDto.Row> lignes = new ArrayList<>(dossiers.size());
        int apresCloture = 0;
        for (VerifiedCapaPort.VerifiedCapa capa : dossiers) {
            RecurrenceMeasureDto.Row ligne = ligne(capa, recidivesDe(parEcart, capa));
            lignes.add(ligne);
            if (ligne.recurrenceAfterClosure()) {
                apresCloture++;
            }
        }
        return new RecurrenceMeasureDto.Summary(lignes.size(), apresCloture, lignes);
    }

    /**
     * Confirme — ou refuse — l'efficacité, au vu des récidives.
     *
     * <p>LES PREUVES SONT RECALCULÉES ICI, et la réponse de l'appelant n'est
     * jamais crue sur ce point : l'écran grise une case, mais l'API reste
     * ouverte, et un appel direct poserait sinon le verdict que l'écran
     * interdisait.
     */
    public void confirm(UUID capaId, boolean effective, String observed) {
        UUID tenantId = tenants.currentTenantId();
        ReaderScope scope = scopes.current();
        // HORS PORTEE VAUT INTROUVABLE, et non « interdit » : un refus
        // distinct revelerait l'existence du dossier a qui n'a pas le droit de
        // le voir (ADR 0081).
        VerifiedCapaPort.VerifiedCapa capa = capas.findAnsweredEffective(tenantId, scope).stream()
                .filter(c -> c.id().equals(capaId))
                .findFirst()
                .orElseThrow(() -> new RecurrenceMeasureNotFoundException(
                        "Ce dossier n'est pas dans le perimetre de la mesure par recidive"));

        RecurrenceEvidence preuves = preuves(capa,
                recidivesDe(recidivesParEcart(tenantId, List.of(capa), scope), capa));
        if (!enregistrable(capa.status())) {
            // LE DIRE, PLUTOT QUE DE LAISSER LA FENETRE DES EVALUATIONS REFUSER :
            // son refus traverserait cette route sans y etre traduit, et le
            // lecteur recevrait une erreur de serveur pour une regle de metier.
            throw new RecurrenceMeasureValidationException(
                    "Le verdict d'efficacite ne s'enregistre que sur un dossier resolu ou clos ;"
                            + " celui-ci est encore en cours");
        }
        if (!preuves.allows(effective)) {
            throw new RecurrenceMeasureValidationException(preuves.refusal(effective));
        }
        answers.answer(capaId, effective, observed);
    }

    /**
     * Les récidives d'un dossier, DONT CELUI QUI N'A PAS D'ÉCART D'ORIGINE.
     *
     * <p>Un dossier né d'un audit ou d'un risque n'en a pas, et chercher la clé
     * {@code null} dans une table immuable lève une exception : toute la page
     * tombait pour un seul dossier de ce genre -- et il y en a dans tout
     * registre un peu vivant.
     */
    private List<CapaRecurrenceLinkPort.RecurrentNc> recidivesDe(
            Map<UUID, List<CapaRecurrenceLinkPort.RecurrentNc>> parEcart,
            VerifiedCapaPort.VerifiedCapa capa) {
        if (capa.sourceNcId() == null) {
            return List.of();
        }
        return parEcart.getOrDefault(capa.sourceNcId(), List.of());
    }

    private Map<UUID, List<CapaRecurrenceLinkPort.RecurrentNc>> recidivesParEcart(
            UUID tenantId, List<VerifiedCapaPort.VerifiedCapa> dossiers, ReaderScope scope) {
        List<UUID> ecarts = dossiers.stream()
                .map(VerifiedCapaPort.VerifiedCapa::sourceNcId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (ecarts.isEmpty()) {
            return Map.of();
        }
        return links.recurrencesOf(tenantId, ecarts, scope).stream()
                .collect(Collectors.groupingBy(CapaRecurrenceLinkPort.RecurrentNc::sourceNcId));
    }

    private RecurrenceEvidence preuves(VerifiedCapaPort.VerifiedCapa capa,
                                       List<CapaRecurrenceLinkPort.RecurrentNc> recidives) {
        return RecurrenceEvidence.of(capa.closedAt(), recidives.stream()
                .map(CapaRecurrenceLinkPort.RecurrentNc::manufacturedOn)
                .filter(java.util.Objects::nonNull)
                .toList());
    }

    private RecurrenceMeasureDto.Row ligne(VerifiedCapaPort.VerifiedCapa capa,
                                           List<CapaRecurrenceLinkPort.RecurrentNc> recidives) {
        RecurrenceEvidence preuves = preuves(capa, recidives);
        boolean enregistrable = enregistrable(capa.status());
        List<RecurrenceMeasureDto.RecurrentRow> lignes = recidives.stream()
                .map(r -> new RecurrenceMeasureDto.RecurrentRow(r.ncId(), r.reference(),
                        r.title(), r.manufacturedOn(), situer(capa.closedAt(), r.manufacturedOn())))
                .toList();
        Optional<Boolean> impose = preuves.imposedAnswer();
        return new RecurrenceMeasureDto.Row(capa.id(), capa.title(),
                capa.status(), capa.closedAt(),
                capa.sourceNcId(), capa.sourceNcReference(), capa.sourceNcTitle(),
                lignes,
                // LES RECIDIVES RECUES DU MEME TYPE : les ecarts reconnus, et
                // l'ecart courant avec eux -- c'est le compte que la
                // specification demande, et il vaut un quand le probleme n'est
                // revenu qu'une fois.
                lignes.isEmpty() ? 0 : lignes.size() + 1,
                preuves.timings(),
                preuves.hasRecurrenceBeforeClosure(), preuves.hasRecurrenceAfterClosure(),
                enregistrable,
                enregistrable && impose.map(i -> i).orElse(true),
                enregistrable && impose.map(i -> !i).orElse(true));
    }

    /**
     * Le statut permet-il d'enregistrer le verdict d'efficacité ?
     *
     * <p>La fenêtre des évaluations ne l'accepte que sur un dossier RÉSOLU ou
     * CLOS. On lit le statut par son nom plutôt que par l'énumération du module
     * CAPA : le domaine et l'application de ce module ne doivent rien emprunter
     * au voisin, et c'est le port qui a déjà choisi de rendre un nom.
     */
    private boolean enregistrable(String status) {
        return "RESOLVED".equals(status) || "CLOSED".equals(status);
    }

    private RecurrenceTiming situer(Instant closedAt, LocalDate fabriqueLe) {
        if (closedAt == null || fabriqueLe == null) {
            return null;
        }
        return fabriqueLe.isAfter(closedAt.atZone(ZoneOffset.UTC).toLocalDate())
                ? RecurrenceTiming.AFTER_CLOSURE
                : RecurrenceTiming.BEFORE_CLOSURE;
    }
}

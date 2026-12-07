package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.capa.CapaCase;
import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.capa.CapaSourceType;
import com.openlab.qualitos.quality.nonconformity.NonConformity;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceDto;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcSummaryPort;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import jakarta.persistence.EntityManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * De quoi relire un écart sans quitter la fenêtre de saisie : son constat, la
 * cause racine retenue, et les actions qui en sont nées.
 *
 * <p>La PORTÉE du lecteur (ADR 0081) s'applique : un écran de relecture est un
 * chemin détourné vers les données de la fiche, et la restriction s'y applique
 * comme sur la fiche elle-même.
 *
 * <p>Les dossiers CAPA se retrouvent par la RÉFÉRENCE de l'écart, qui est ce
 * que {@code sourceRef} porte — même chemin que le rapport 8D, et pour la même
 * raison : c'est le lien que le reste de l'application tient à jour.
 */
public class NcSummaryJpaAdapter implements NcSummaryPort {

    private final EntityManager em;
    private final CapaCaseRepository capas;

    public NcSummaryJpaAdapter(EntityManager em, CapaCaseRepository capas) {
        this.em = em;
        this.capas = capas;
    }

    @Override
    public Optional<NcRecurrenceDto.Summary> summary(UUID tenantId, UUID ncId, ReaderScope scope) {
        if (ncId == null) {
            return Optional.empty();
        }
        List<NonConformity> trouves = em.createQuery(
                        "select n from NonConformity n where n.tenantId = :tenant and n.id = :id",
                        NonConformity.class)
                .setParameter("tenant", tenantId)
                .setParameter("id", ncId)
                .setMaxResults(1)
                .getResultList();
        if (trouves.isEmpty()) {
            return Optional.empty();
        }
        NonConformity nc = trouves.get(0);
        // La portee du lecteur vaut ici comme sur la fiche : cette fenetre de
        // relecture montre le constat, la cause racine et les actions -- la
        // substance de l'ecart. Un ecart hors de portee est rendu VIDE, donc 404
        // pour l'appelant : « introuvable » ne lui apprend rien qu'il ignorait.
        if (!scope.sees(nc.getReporterId())) {
            return Optional.empty();
        }
        return Optional.of(new NcRecurrenceDto.Summary(
                nc.getId(), nc.getReference(), nc.getTitle(), nc.getDescription(),
                nc.getSeverity() == null ? null : nc.getSeverity().name(),
                nc.getStatus() == null ? null : nc.getStatus().name(),
                nc.getDetectedAt(), nc.getRootCause(), capasDe(tenantId, nc)));
    }

    private List<NcRecurrenceDto.CapaLine> capasDe(UUID tenantId, NonConformity nc) {
        if (nc.getReference() == null || nc.getReference().isBlank()) {
            return List.of();
        }
        Map<UUID, CapaCase> dossiers = new LinkedHashMap<>();
        for (CapaSourceType origine : List.of(CapaSourceType.NON_CONFORMITY,
                                              CapaSourceType.EXTERNAL_NON_CONFORMITY)) {
            for (CapaCase c : capas.findByTenantIdAndSourceTypeAndSourceRefOrderByCreatedAtAsc(
                    tenantId, origine, nc.getReference().strip())) {
                dossiers.putIfAbsent(c.getId(), c);
            }
        }
        List<NcRecurrenceDto.CapaLine> lignes = new ArrayList<>();
        for (CapaCase c : dossiers.values()) {
            lignes.add(new NcRecurrenceDto.CapaLine(c.getId(), c.getSourceRef(), c.getTitle(),
                    c.getStatus() == null ? null : c.getStatus().name()));
        }
        return lignes;
    }
}

package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.CapaCase;
import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.VerifiedCapaPort;
import com.openlab.qualitos.quality.nonconformity.NonConformity;
import com.openlab.qualitos.quality.nonconformity.NonConformityRepository;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Les dossiers dont l'efficacité a été répondue « oui », TOUS STATUTS.
 *
 * <p>L'écart d'origine est relu à chaque fois plutôt que recopié sur la CAPA :
 * le rattachement d'un dossier à un écart peut être corrigé après coup, et doit
 * alors corriger la lecture — c'est le choix déjà fait par l'adaptateur des
 * dossiers clos, et deux règles opposées sur la même question se verraient.
 */
@Component
public class VerifiedCapaAdapter implements VerifiedCapaPort {

    private final CapaCaseRepository capaCases;
    private final NonConformityRepository nonConformities;

    public VerifiedCapaAdapter(CapaCaseRepository capaCases,
                               NonConformityRepository nonConformities) {
        this.capaCases = capaCases;
        this.nonConformities = nonConformities;
    }

    @Override
    public List<VerifiedCapa> findAnsweredEffective(UUID tenantId, ReaderScope scope) {
        List<VerifiedCapa> retenus = new ArrayList<>();
        for (CapaCase capa : capaCases
                .findByTenantIdAndEffectivenessVerifiedTrueOrderByClosedAtDesc(tenantId)) {
            NonConformity source = nonConformities
                    .findFirstByTenantIdAndCapaCaseIdOrderByDetectedAtAsc(tenantId, capa.getId())
                    .orElse(null);
            // UN LECTEUR RESTREINT NE VOIT QUE SES ECARTS, et donc que les
            // dossiers nes de ses ecarts. Un dossier sans ecart d'origine -- ne
            // d'un audit ou d'un risque -- n'est pas le sien non plus : le lui
            // montrer nommerait une action qu'il n'a aucun titre a connaitre.
            if (scope.restricted()
                    && (source == null || !scope.sees(source.getReporterId()))) {
                continue;
            }
            retenus.add(toPort(capa, source));
        }
        return retenus;
    }

    private VerifiedCapa toPort(CapaCase capa, NonConformity source) {
        return new VerifiedCapa(capa.getId(), capa.getTitle(),
                capa.getStatus() == null ? null : capa.getStatus().name(),
                capa.getClosedAt(),
                source == null ? null : source.getId(),
                source == null ? null : source.getReference(),
                source == null ? null : source.getTitle());
    }
}

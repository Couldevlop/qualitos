package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.CapaCase;
import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.capa.CapaSourceType;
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
 * <p>L'ÉCART D'ORIGINE SE RETROUVE PAR LA RÉFÉRENCE QUE LA CAPA PORTE, et non
 * par la colonne {@code capa_case_id} de l'écart. Les deux ne disent pas la
 * même chose : cette colonne ne se pose qu'à l'escalade d'un écart, qui REFUSE
 * un second dossier, alors qu'un écart se résout par plusieurs CAPA — une
 * action par dossier. Toutes celles ouvertes par la porte ordinaire n'auraient
 * eu aucun écart en face : elles seraient parues « nées d'un audit », sans
 * récidive et sans contrainte, et la mesure aurait été vide sans rien signaler.
 *
 * <p>C'est la lecture que fait déjà la relecture de récidive : une seule
 * définition de « l'écart derrière ce dossier », sinon deux écrans répondent
 * différemment à la même question.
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
            NonConformity source = ecartDe(tenantId, capa);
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

    /**
     * L'écart nommé par la source du dossier, s'il en porte une.
     *
     * <p>Un dossier né d'un audit, d'un risque ou d'une alerte n'en a pas : sa
     * source n'est pas une non-conformité, et il n'y a rien à retrouver.
     */
    private NonConformity ecartDe(UUID tenantId, CapaCase capa) {
        if (capa.getSourceRef() == null || capa.getSourceRef().isBlank()
                || (capa.getSourceType() != CapaSourceType.NON_CONFORMITY
                    && capa.getSourceType() != CapaSourceType.EXTERNAL_NON_CONFORMITY)) {
            return null;
        }
        return nonConformities
                .findByTenantIdAndReference(tenantId, capa.getSourceRef().strip())
                .orElse(null);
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

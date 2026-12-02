package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.NonConformity;
import com.openlab.qualitos.quality.nonconformity.NonConformityRepository;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcManufacturingPort;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ProductionReference;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Ecrit sur la fiche de l'ecart ce que la declaration de recidive a fait
 * saisir : la date de fabrication, et le lot ou l'OF.
 *
 * <p><b>Un ecart introuvable n'est pas rattrape ici</b> : l'appelant vient de
 * le creer ou de le lire. Se taire laisserait une declaration sans date, donc
 * une recidive qu'on ne pourrait plus situer -- exactement ce que ce lot
 * corrige.
 */
@Component
public class NcManufacturingAdapter implements NcManufacturingPort {

    private final NonConformityRepository nonConformities;

    public NcManufacturingAdapter(NonConformityRepository nonConformities) {
        this.nonConformities = nonConformities;
    }

    @Override
    public void applyManufacturing(UUID tenantId, UUID ncId, LocalDate manufacturedOn,
                                   ProductionReference reference) {
        NonConformity nc = nonConformities.findById(ncId)
                .filter(trouve -> tenantId.equals(trouve.getTenantId()))
                .orElseThrow(() -> new IllegalStateException(
                        "Ecart introuvable pour y porter la date de fabrication : " + ncId));

        nc.setManufacturedOn(manufacturedOn);

        // LE LOT ET L'OF NE S'EFFACENT PAS L'UN L'AUTRE, et aucun ne s'efface
        // quand la declaration n'en porte pas : le numero de lot se saisit aussi
        // ailleurs sur la fiche, depuis V171. Une declaration de recidive sans
        // reference ne doit pas defaire ce qu'un autre ecran a renseigne.
        if (reference != null) {
            if (reference.batchNumber() != null) {
                nc.setBatchNumber(reference.batchNumber());
            } else {
                nc.setWorkOrder(reference.workOrder());
            }
        }
        nonConformities.save(nc);
    }
}

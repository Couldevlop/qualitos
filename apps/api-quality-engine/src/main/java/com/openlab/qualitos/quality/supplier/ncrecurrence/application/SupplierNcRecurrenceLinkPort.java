package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Port sortant — les liens de récidive déclarés entre écarts fournisseur. */
public interface SupplierNcRecurrenceLinkPort {

    void link(UUID tenantId, UUID ncId, List<UUID> previousNcIds,
              Instant declaredAt, UUID declaredById, String declaredByName);

    /** De quels écarts antérieurs cet écart a été déclaré la reprise. */
    List<UUID> previousOf(UUID tenantId, UUID ncId);

    /** Les écarts qui ont été déclarés des reprises de celui-ci. */
    List<UUID> recurrencesOf(UUID tenantId, UUID previousNcId);

    /**
     * Les écarts de CE fournisseur, chez ce client, qui existent vraiment parmi
     * ceux-ci.
     *
     * <p>Le fournisseur est dans la question, et pas seulement le client : un
     * lien vers l'écart d'un AUTRE fournisseur ferait porter à celui-ci une
     * récidive qui n'est pas la sienne, et dégraderait sa note sans qu'aucun
     * écran ne le montre.
     */
    List<UUID> existing(UUID tenantId, UUID supplierId, List<UUID> ncIds);
}

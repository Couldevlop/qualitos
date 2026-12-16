package com.openlab.qualitos.iot.offboarding.application;

import com.openlab.qualitos.iot.offboarding.domain.PurgeResult;

import java.io.OutputStream;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Fin de contrat d'un client, côté hub IoT : exporter ses données, puis les
 * effacer (ADR 0163). L'appelant est la console de l'éditeur, qui désigne le
 * client ; la vérification du rôle est faite en amont, au contrôleur.
 */
public class IotOffboardingService {

    private final IotTenantDataPort data;

    public IotOffboardingService(IotTenantDataPort data) {
        this.data = Objects.requireNonNull(data, "data");
    }

    public void export(UUID tenantId, OutputStream out) {
        data.writeExport(Objects.requireNonNull(tenantId, "tenantId"), Objects.requireNonNull(out, "out"));
    }

    /**
     * Efface les lignes du client, puis recalcule l'agrégat horaire.
     *
     * <p>L'ordre compte : le recalcul relit les mesures restantes, il doit donc
     * venir après la validation de l'effacement. Rejouer la purge est sans
     * effet de bord : elle rend des comptes nuls.
     */
    public PurgeResult purge(UUID tenantId) {
        Map<String, Long> deleted = data.erase(Objects.requireNonNull(tenantId, "tenantId"));
        boolean refreshed = data.refreshAggregates();
        return new PurgeResult(deleted, refreshed);
    }
}

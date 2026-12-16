package com.openlab.qualitos.iot.offboarding.application;

import java.io.OutputStream;
import java.util.Map;
import java.util.UUID;

/**
 * Les données d'un client dans la base du hub IoT, vues par la fin de contrat.
 * Déclaré ici, réalisé en infrastructure sur JDBC.
 */
public interface IotTenantDataPort {

    /**
     * Écrit, au fil de l'eau, une archive ZIP des lignes du client : une entrée
     * JSON par table (voir {@code ExportLayout}). Le flux n'est pas fermé.
     */
    void writeExport(UUID tenantId, OutputStream out);

    /** Efface les lignes du client en une transaction ; rend le compte par table. */
    Map<String, Long> erase(UUID tenantId);

    /**
     * Recalcule l'agrégat horaire matérialisé, hors transaction. Rend faux quand
     * la base n'en a pas (PostgreSQL sans TimescaleDB).
     */
    boolean refreshAggregates();
}

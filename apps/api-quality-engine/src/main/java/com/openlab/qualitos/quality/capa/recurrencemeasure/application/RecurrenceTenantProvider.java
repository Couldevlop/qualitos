package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

/** Le client courant, qui entre par un port et non par un appel statique (§18.3 #2). */
public interface RecurrenceTenantProvider {
    java.util.UUID currentTenantId();
}
